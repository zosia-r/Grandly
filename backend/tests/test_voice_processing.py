"""The voice-worker's queue (app.services.voice_processing); the processing itself is voice-worker/."""

import os
from datetime import datetime, timedelta, timezone
from pathlib import Path
from uuid import UUID, uuid4

import pytest
from sqlalchemy import inspect, select, text
from sqlalchemy.ext.asyncio import async_sessionmaker

from app.core.config import settings
from app.models import Senior, VoiceFeatures, VoiceRecording, VoiceScore, VoiceSession, VoiceTaskVariant
from app.models.senior import Sex
from app.models.voice import VoiceQualityStatus, VoiceSessionStatus, VoiceTask
from app.services.voice_processing import (
    ORPHAN_AFTER,
    STALE_AFTER,
    RecordingResult,
    SessionScore,
    claim_next_session,
    delete_orphaned_files,
    delete_processed_recordings,
    fail_session,
    release_session,
    requeue_stale_sessions,
    save_results,
)
from app.services.voice_storage import recording_path

NOW = datetime(2027, 1, 10, 12, 0, tzinfo=timezone.utc)


@pytest.fixture(autouse=True)
def storage(monkeypatch, tmp_path) -> Path:
    """Recordings go to a temporary folder of the test."""
    monkeypatch.setattr(settings, "VOICE_STORAGE_DIR", tmp_path)
    return tmp_path


@pytest.fixture
async def variants(db) -> dict[VoiceTask, VoiceTaskVariant]:
    params = {
        VoiceTask.SFT: {"category_code": "ANIMALS", "category": "zwierzęta", "lexicon": ["kot"]},
        VoiceTask.PFT: {"letter": "k"},
        VoiceTask.CTD: {"image_key": "ctd_kitchen", "reference": "Chłopiec stoi na taborecie."},
    }
    created = {
        task: VoiceTaskVariant(task=task, position=1, code=f"{task.value}_1", instruction_text="-", params=params[task])
        for task in VoiceTask
    }
    db.add_all(created.values())
    await db.commit()
    return created


@pytest.fixture
def add_senior(db, make_caregiver):
    async def _add(sex: Sex = Sex.FEMALE) -> Senior:
        caregiver = await make_caregiver()
        senior = Senior(caregiver_id=UUID(caregiver["id"]), first_name="Jan", last_name="Kowalski", sex=sex)
        db.add(senior)
        await db.commit()
        return senior

    return _add


@pytest.fixture
def add_session(db, storage, variants, add_senior):
    """A session with an uploaded recording (and its file) for each task given; QUEUED by default."""

    async def _add(
        senior: Senior | None = None,
        tasks: tuple[VoiceTask, ...] = (VoiceTask.CTD, VoiceTask.SFT),
        not_uploaded: tuple[VoiceTask, ...] = (),
        **values,
    ) -> VoiceSession:
        senior = senior or await add_senior()
        session = VoiceSession(
            senior_id=senior.id,
            **{"status": VoiceSessionStatus.QUEUED, "completed_at": NOW - timedelta(hours=1), **values},
        )
        db.add(session)
        await db.flush()

        for task in tasks + not_uploaded:
            recording = VoiceRecording(session_id=session.id, variant_id=variants[task].id)
            db.add(recording)
            await db.flush()
            if task in tasks:
                path = recording_path(senior.id, recording.id)
                (storage / path).parent.mkdir(parents=True, exist_ok=True)
                (storage / path).write_bytes(b"RIFF")
                recording.storage_path = path
                recording.uploaded_at = NOW - timedelta(hours=2)
                recording.quality_status = VoiceQualityStatus.OK

        await db.commit()
        return session

    return _add


def result(recording_id: UUID, quality: VoiceQualityStatus = VoiceQualityStatus.OK) -> RecordingResult:
    return RecordingResult(
        recording_id=recording_id,
        features={"t1_n_words": 16, "a2_speech_s": 31.2, "t1_mean_consecutive_similarity": None},
        audio={"duration_s": 60.0, "snr_std_db": 22.4},
        quality_status=quality,
        quality_reason="speech 3.0 s < 5 s" if quality == VoiceQualityStatus.BAD else None,
    )


SCORE = SessionScore(model_version="1.1.0", probability=0.42, task_probabilities={"SFT": 0.4, "CTD": 0.45})


async def reload(db, session: VoiceSession) -> VoiceSession:
    """The session as it is in the database now (the functions under test changed it)."""
    # The id from the identity key: reading session.id would load the expired object
    session_id = inspect(session).identity[0]
    db.expire_all()
    return await db.get(VoiceSession, session_id)


# ============================================================
# CLAIMING
# ============================================================


async def test_claims_the_oldest_queued_session(db, add_session, add_senior, variants):
    senior = await add_senior(sex=Sex.MALE)
    newer = await add_session(completed_at=NOW - timedelta(minutes=5))
    older = await add_session(senior=senior, not_uploaded=(VoiceTask.PFT,), completed_at=NOW - timedelta(hours=3))
    await add_session(status=VoiceSessionStatus.UPLOADING, completed_at=None)
    await add_session(status=VoiceSessionStatus.DONE, completed_at=NOW - timedelta(days=1))

    claimed = await claim_next_session(db, NOW)

    assert claimed.id == older.id
    assert claimed.attempt == 1
    assert claimed.sex == "MALE"
    # Only the uploaded recordings, in task order, with the variant's params
    assert [r.task for r in claimed.recordings] == ["SFT", "CTD"]
    assert claimed.recordings[0].params == variants[VoiceTask.SFT].params
    assert claimed.recordings[0].variant_id == variants[VoiceTask.SFT].id
    assert claimed.recordings[0].storage_path.startswith(f"{senior.id}/")

    session = await reload(db, older)
    assert session.status == VoiceSessionStatus.PROCESSING
    assert session.attempts == 1
    assert session.processing_started_at == NOW
    assert (await reload(db, newer)).status == VoiceSessionStatus.QUEUED


async def test_claim_returns_none_when_nothing_is_queued(db, add_session):
    await add_session(status=VoiceSessionStatus.PROCESSING)
    await add_session(status=VoiceSessionStatus.FAILED)

    assert await claim_next_session(db, NOW) is None


async def test_claim_skips_a_session_another_worker_holds(db, engine, add_session):
    first = await add_session(completed_at=NOW - timedelta(hours=2))
    second = await add_session(completed_at=NOW - timedelta(hours=1))

    other_worker = async_sessionmaker(engine, expire_on_commit=False)
    async with other_worker() as other:
        # Another worker is in the middle of claiming the first one
        await other.execute(
            text("SELECT id FROM voice.sessions WHERE id = :id FOR UPDATE"), {"id": first.id}
        )

        claimed = await claim_next_session(db, NOW)

    assert claimed.id == second.id


# ============================================================
# RESULTS
# ============================================================


async def test_saves_features_score_and_marks_done(db, add_session):
    session = await add_session()
    claimed = await claim_next_session(db, NOW)
    sft, ctd = claimed.recordings

    saved = await save_results(
        db, claimed, "pl-1.0.0-int16", [result(sft.id), result(ctd.id, VoiceQualityStatus.BAD)], SCORE
    )

    assert saved is True
    session = await reload(db, session)
    assert session.status == VoiceSessionStatus.DONE
    assert session.last_error is None

    features = {f.recording_id: f for f in await db.scalars(select(VoiceFeatures))}
    assert set(features) == {sft.id, ctd.id}
    assert features[sft.id].pipeline_version == "pl-1.0.0-int16"
    assert features[sft.id].features["t1_n_words"] == 16
    assert features[sft.id].features["t1_mean_consecutive_similarity"] is None
    assert features[sft.id].audio == {"duration_s": 60.0, "snr_std_db": 22.4}

    score = await db.scalar(select(VoiceScore))
    assert (score.session_id, score.model_version, score.probability) == (session.id, "1.1.0", 0.42)
    assert score.task_probabilities == {"SFT": 0.4, "CTD": 0.45}

    recordings = {r.id: r for r in await db.scalars(select(VoiceRecording))}
    assert recordings[sft.id].quality_status == VoiceQualityStatus.OK
    assert recordings[ctd.id].quality_status == VoiceQualityStatus.BAD
    assert recordings[ctd.id].quality_reason == "speech 3.0 s < 5 s"


async def test_the_phones_bad_quality_stays(db, add_session):
    await add_session(tasks=(VoiceTask.PFT,))
    claimed = await claim_next_session(db, NOW)
    recording_id = claimed.recordings[0].id
    recording = await db.get(VoiceRecording, recording_id)
    recording.quality_status, recording.quality_reason = VoiceQualityStatus.BAD, "too quiet"
    await db.commit()

    await save_results(db, claimed, "pl-1.0.0-int16", [result(recording_id)], SCORE)

    db.expire_all()
    recording = await db.get(VoiceRecording, recording_id)
    assert (recording.quality_status, recording.quality_reason) == (VoiceQualityStatus.BAD, "too quiet")


async def test_saves_without_a_score(db, add_session):
    session = await add_session(tasks=(VoiceTask.PFT,))
    claimed = await claim_next_session(db, NOW)

    assert await save_results(db, claimed, "v", [result(claimed.recordings[0].id)], None) is True

    assert (await reload(db, session)).status == VoiceSessionStatus.DONE
    assert await db.scalar(select(VoiceFeatures)) is not None
    assert await db.scalar(select(VoiceScore)) is None


async def test_results_of_a_session_taken_back_are_dropped(db, add_session):
    session = await add_session(tasks=(VoiceTask.PFT,))
    claimed = await claim_next_session(db, NOW)
    # Taken back as stale and claimed again by another worker meanwhile
    later = NOW + STALE_AFTER + timedelta(minutes=1)
    await requeue_stale_sessions(db, later)
    await claim_next_session(db, later)

    assert await save_results(db, claimed, "v", [result(claimed.recordings[0].id)], SCORE) is False
    assert await fail_session(db, claimed, "boom") is None

    session = await reload(db, session)
    assert (session.status, session.attempts) == (VoiceSessionStatus.PROCESSING, 2)
    assert await db.scalar(select(VoiceFeatures)) is None


async def test_results_of_a_deleted_session_are_dropped(db, add_session):
    session = await add_session(tasks=(VoiceTask.PFT,))
    claimed = await claim_next_session(db, NOW)
    # Consent withdrawn while the worker was processing
    await db.delete(await db.get(VoiceSession, session.id))
    await db.commit()

    assert await save_results(db, claimed, "v", [result(claimed.recordings[0].id)], SCORE) is False


# ============================================================
# FAILURES
# ============================================================


async def test_failed_attempts_go_back_to_the_queue_until_the_last(db, add_session):
    session = await add_session()

    statuses = []
    for _ in range(3):
        claimed = await claim_next_session(db, NOW)
        statuses.append(await fail_session(db, claimed, "StorageUnavailable: Azure down"))

    assert statuses == [VoiceSessionStatus.QUEUED, VoiceSessionStatus.QUEUED, VoiceSessionStatus.FAILED]
    session = await reload(db, session)
    assert (session.status, session.attempts) == (VoiceSessionStatus.FAILED, 3)
    assert session.last_error == "StorageUnavailable: Azure down"
    assert await claim_next_session(db, NOW) is None


async def test_permanent_failure_fails_at_once(db, add_session):
    session = await add_session()
    claimed = await claim_next_session(db, NOW)

    assert await fail_session(db, claimed, "x" * 5000, permanent=True) == VoiceSessionStatus.FAILED

    session = await reload(db, session)
    assert session.status == VoiceSessionStatus.FAILED
    assert len(session.last_error) == 1000


async def test_stale_sessions_are_taken_back(db, add_session):
    stale = await add_session(
        status=VoiceSessionStatus.PROCESSING, attempts=1, processing_started_at=NOW - STALE_AFTER - timedelta(minutes=1)
    )
    stale_last = await add_session(
        status=VoiceSessionStatus.PROCESSING, attempts=3, processing_started_at=NOW - STALE_AFTER * 2
    )
    # A long session on the VM's 2 vCPU, still running
    running = await add_session(
        status=VoiceSessionStatus.PROCESSING, attempts=1, processing_started_at=NOW - timedelta(minutes=50)
    )

    assert await requeue_stale_sessions(db, NOW) == 2

    assert (await reload(db, stale)).status == VoiceSessionStatus.QUEUED
    assert (await reload(db, stale_last)).status == VoiceSessionStatus.FAILED
    assert (await reload(db, running)).status == VoiceSessionStatus.PROCESSING
    assert (await reload(db, stale)).last_error.startswith("Processing was interrupted")


async def test_a_stopped_worker_gives_the_session_back_without_counting_the_attempt(db, add_session):
    session = await add_session()
    claimed = await claim_next_session(db, NOW)
    await fail_session(db, claimed, "OSError: disk")
    claimed = await claim_next_session(db, NOW)

    assert await release_session(db, claimed) is True

    session = await reload(db, session)
    assert (session.status, session.attempts) == (VoiceSessionStatus.QUEUED, 1)
    assert session.processing_started_at is None
    # The error of the earlier, real failure stays
    assert session.last_error == "OSError: disk"
    # Next time it is attempt 2 again
    assert (await claim_next_session(db, NOW)).attempt == 2


async def test_releasing_a_session_no_longer_claimed_does_nothing(db, add_session):
    session = await add_session(tasks=(VoiceTask.PFT,))
    claimed = await claim_next_session(db, NOW)
    await save_results(db, claimed, "v", [result(claimed.recordings[0].id)], SCORE)

    assert await release_session(db, claimed) is False
    assert (await reload(db, session)).status == VoiceSessionStatus.DONE


# ============================================================
# DELETING THE RECORDINGS
# ============================================================


async def test_recordings_of_finished_sessions_are_deleted(db, storage, add_session):
    sessions = {
        status: await add_session(status=status)
        for status in (
            VoiceSessionStatus.DONE,
            VoiceSessionStatus.FAILED,
            VoiceSessionStatus.QUEUED,
            VoiceSessionStatus.PROCESSING,
        )
    }
    paths = {
        status: [r.storage_path for r in await db.scalars(select(VoiceRecording).where(VoiceRecording.session_id == s.id))]
        for status, s in sessions.items()
    }

    assert await delete_processed_recordings(db, NOW) == 4

    for status in (VoiceSessionStatus.DONE, VoiceSessionStatus.FAILED):
        assert not any((storage / path).exists() for path in paths[status])
        recordings = (
            await db.scalars(select(VoiceRecording).where(VoiceRecording.session_id == sessions[status].id))
        ).all()
        assert all(r.storage_path is None and r.files_deleted_at == NOW for r in recordings)

    for status in (VoiceSessionStatus.QUEUED, VoiceSessionStatus.PROCESSING):
        assert all((storage / path).exists() for path in paths[status])

    # Nothing left to do; a file already gone is no error either
    assert await delete_processed_recordings(db, NOW) == 0


def stored(storage: Path, path: str, age: timedelta) -> Path:
    """A file in the storage, last written `age` ago."""
    file = storage / path
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_bytes(b"RIFF")
    written = (datetime.now(timezone.utc) - age).timestamp()
    os.utime(file, (written, written))
    return file


async def test_orphaned_files_are_deleted(db, storage, add_session, add_senior):
    session = await add_session(tasks=(VoiceTask.PFT, VoiceTask.CTD))
    referenced = [storage / r.storage_path for r in await db.scalars(select(VoiceRecording))]
    for file in referenced:
        old = (datetime.now(timezone.utc) - 2 * ORPHAN_AFTER).timestamp()
        os.utime(file, (old, old))
    # The recording was marked deleted, but its file stayed (a failed delete in Azure)
    marked_deleted = next(r for r in await db.scalars(select(VoiceRecording)) if r.session_id == session.id)
    left_behind = stored(storage, marked_deleted.storage_path, age=2 * ORPHAN_AFTER)
    referenced.remove(left_behind)
    marked_deleted.storage_path = None
    await db.commit()
    gone_senior = recording_path(uuid4(), uuid4())
    orphans = [
        # A senior deleted, or the consent withdrawn, and the files not removed
        stored(storage, gone_senior, age=2 * ORPHAN_AFTER),
        # An upload cut off on the local disk
        stored(storage, gone_senior.replace(".wav", ".wav.part"), age=2 * ORPHAN_AFTER),
        left_behind,
    ]
    kept = [
        # Maybe an upload in progress: its row does not refer to it yet
        stored(storage, recording_path(uuid4(), uuid4()), age=ORPHAN_AFTER / 2),
        # Not a recording file
        stored(storage, "notes.txt", age=2 * ORPHAN_AFTER),
        stored(storage, f"{uuid4()}/other.wav", age=2 * ORPHAN_AFTER),
    ]

    deleted = await delete_orphaned_files(db, datetime.now(timezone.utc))

    assert deleted == len(orphans)
    assert not any(file.exists() for file in orphans)
    assert all(file.exists() for file in referenced + kept)
    # Nothing left
    assert await delete_orphaned_files(db, datetime.now(timezone.utc)) == 0


async def test_without_files_nothing_is_deleted(db, monkeypatch, tmp_path):
    monkeypatch.setattr(settings, "VOICE_STORAGE_DIR", tmp_path / "missing")

    assert await delete_orphaned_files(db, datetime.now(timezone.utc)) == 0


async def test_a_full_session_is_processed_and_its_audio_deleted(db, storage, add_session):
    """Claim -> one failed attempt -> claim again -> results -> recordings deleted."""
    session = await add_session(tasks=(VoiceTask.PFT,))

    claimed = await claim_next_session(db, NOW)
    await fail_session(db, claimed, "OSError: disk")
    claimed = await claim_next_session(db, NOW)
    assert claimed.attempt == 2
    path = claimed.recordings[0].storage_path

    await save_results(db, claimed, "v", [result(claimed.recordings[0].id)], SCORE)
    await delete_processed_recordings(db, NOW)

    assert not (storage / path).exists()
    session = await reload(db, session)
    assert (session.status, session.attempts) == (VoiceSessionStatus.DONE, 2)
