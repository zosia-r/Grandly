import io
import wave
from datetime import datetime, timedelta, timezone
from pathlib import Path
from uuid import UUID, uuid4

import pytest
from sqlalchemy import func, select, update

from app.core.config import settings
from app.models import (
    Senior,
    VoiceBaseline,
    VoiceConsent,
    VoiceFeatures,
    VoiceRecording,
    VoiceScore,
    VoiceSession,
    VoiceTaskVariant,
)
from app.models.voice import VoiceSessionStatus, VoiceTask
from app.services import voice_service
from app.services.voice_storage import StorageUnavailable
from app.worker.jobs import close_abandoned_voice_sessions

URL = "/api/v1/voice/"
CONSENT_URL = f"{URL}consent"
SESSIONS_URL = f"{URL}sessions"


def utc(*args) -> datetime:
    return datetime(*args, tzinfo=timezone.utc)


@pytest.fixture(autouse=True)
def storage(monkeypatch, tmp_path) -> Path:
    """Recordings go to a temporary folder of the test."""
    monkeypatch.setattr(settings, "VOICE_STORAGE_DIR", tmp_path)
    return tmp_path


def wav(seconds: float = 2.0, rate: int = 16_000, channels: int = 1, width: int = 2) -> bytes:
    """A silent WAV file; 16 kHz, mono, 16-bit unless told otherwise."""
    out = io.BytesIO()
    with wave.open(out, "wb") as recording:
        recording.setnchannels(channels)
        recording.setsampwidth(width)
        recording.setframerate(rate)
        recording.writeframes(b"\x00" * int(seconds * rate) * channels * width)
    return out.getvalue()


@pytest.fixture
async def senior(make_senior, sign_in_senior) -> dict:
    """A senior whose phone sends the test's requests."""
    senior = await make_senior()
    sign_in_senior(senior["id"])
    return senior


def variant_params(task: VoiceTask) -> dict:
    """Valid params of a task, with the fields only the voice-worker reads."""
    return {
        VoiceTask.SFT: {
            "category_code": "ANIMALS",
            "category": "zwierzęta",
            "time_limit_s": 60,
            "relative_yield": 1.0,
            "lexicon": ["kot", "pies"],
        },
        VoiceTask.PFT: {"letter": "k", "time_limit_s": 60, "relative_yield": 1.0},
        VoiceTask.CTD: {
            "image_key": "ctd_cookie_theft",
            "min_s": 15,
            "max_s": 180,
            "info_units": {"chłopiec": ["chłopiec", "syn"]},
            "reference": "Chłopiec stoi na taborecie.",
        },
    }[task]


@pytest.fixture
async def variants(db) -> dict[str, VoiceTaskVariant]:
    """Variants by code: SFT in 3 positions, PFT in 2, CTD in 1."""
    rows = [
        (VoiceTask.SFT, 1, "SFT_ANIMALS"),
        (VoiceTask.SFT, 2, "SFT_FRUIT"),
        (VoiceTask.SFT, 3, "SFT_TOOLS"),
        (VoiceTask.PFT, 1, "PFT_K"),
        (VoiceTask.PFT, 2, "PFT_M"),
        (VoiceTask.CTD, 1, "CTD_KITCHEN"),
    ]
    created = {
        code: VoiceTaskVariant(
            task=task, position=position, code=code, instruction_text=code, params=variant_params(task)
        )
        for task, position, code in rows
    }
    db.add_all(created.values())
    await db.commit()
    return created


@pytest.fixture
async def consent(db, senior) -> None:
    db.add(
        VoiceConsent(
            senior_id=UUID(senior["id"]),
            consent_text_version="1",
            expires_at=datetime.now(timezone.utc) + timedelta(days=30),
        )
    )
    await db.commit()


async def upload(db, recording_id: str, at: datetime | None = None) -> None:
    """Mark the recording as uploaded (the upload endpoint comes later)."""
    await db.execute(
        update(VoiceRecording)
        .where(VoiceRecording.id == UUID(recording_id))
        .values(uploaded_at=at or datetime.now(timezone.utc))
    )
    await db.commit()


def codes(session: dict) -> list[str]:
    return [recording["variant"]["code"] for recording in session["recordings"]]


async def finish_session(client, db, uploaded_tasks: set[str]) -> dict:
    """Start a session, upload the recordings of the given tasks and complete it."""
    session = (await client.post(SESSIONS_URL)).json()
    for recording in session["recordings"]:
        if recording["variant"]["task"] in uploaded_tasks:
            await upload(db, recording["id"])

    response = await client.post(f"{SESSIONS_URL}/{session['id']}/complete")
    assert response.status_code == 200, response.text
    return session


# ============================================================
# CONSENT
# ============================================================

async def test_consent_status_without_consent(client, senior):
    response = await client.get(CONSENT_URL)

    assert response.status_code == 200
    assert response.json() == {"state": "NONE", "consent": None}


async def test_grant_consent(client, senior):
    response = await client.post(CONSENT_URL, json={"consent_text_version": "2026-11"})

    assert response.status_code == 201
    consent = response.json()
    granted_at = datetime.fromisoformat(consent["granted_at"])
    expires_at = datetime.fromisoformat(consent["expires_at"])
    assert consent["consent_text_version"] == "2026-11"
    assert timedelta(days=181) <= expires_at - granted_at <= timedelta(days=184)

    status = (await client.get(CONSENT_URL)).json()
    assert (status["state"], status["consent"]["id"]) == ("ACTIVE", consent["id"])


async def test_grant_consent_again_returns_the_valid_one(client, db, senior):
    first = (await client.post(CONSENT_URL, json={"consent_text_version": "1"})).json()

    response = await client.post(CONSENT_URL, json={"consent_text_version": "1"})

    assert response.status_code == 200
    assert response.json()["id"] == first["id"]
    assert len((await db.scalars(select(VoiceConsent))).all()) == 1


@pytest.mark.parametrize(
    ("values", "state"),
    [
        ({"expires_at": utc(2026, 1, 1)}, "EXPIRED"),
        ({"expires_at": utc(2099, 1, 1), "withdrawn_at": utc(2026, 1, 1)}, "WITHDRAWN"),
    ],
)
async def test_consent_no_longer_valid(client, db, senior, values, state):
    db.add(VoiceConsent(senior_id=UUID(senior["id"]), consent_text_version="1", **values))
    await db.commit()

    status = await client.get(CONSENT_URL)
    granted = await client.post(CONSENT_URL, json={"consent_text_version": "2"})

    assert status.json()["state"] == state
    # Asked again: a new consent
    assert granted.status_code == 201
    assert (await client.get(CONSENT_URL)).json()["state"] == "ACTIVE"


async def test_grant_consent_without_version_returns_422(client, senior):
    response = await client.post(CONSENT_URL, json={})

    assert response.status_code == 422


async def test_consent_from_caregiver_returns_403(client, sign_in, make_caregiver):
    user = sign_in()
    await make_caregiver(firebase_uid=user.uid)

    response = await client.get(CONSENT_URL)

    assert response.status_code == 403


# ============================================================
# STARTING A SESSION
# ============================================================

async def test_start_session_with_a_recording_per_task(client, senior, consent, variants):
    response = await client.post(SESSIONS_URL)

    assert response.status_code == 201
    session = response.json()
    assert session["status"] == "CREATED"
    assert codes(session) == ["SFT_ANIMALS", "PFT_K", "CTD_KITCHEN"]
    assert all(recording["uploaded_at"] is None for recording in session["recordings"])


async def test_session_gives_the_phone_only_its_params(client, senior, consent, variants):
    session = (await client.post(SESSIONS_URL)).json()

    params = {recording["variant"]["task"]: recording["variant"]["params"] for recording in session["recordings"]}
    # No lexicon, information units or relative_yield: those are for the voice-worker
    assert params == {
        "SFT": {"category": "zwierzęta", "time_limit_s": 60},
        "PFT": {"letter": "k", "time_limit_s": 60},
        "CTD": {"image_key": "ctd_cookie_theft", "min_s": 15, "max_s": 180},
    }


async def test_start_session_without_consent_returns_409(client, senior, variants):
    response = await client.post(SESSIONS_URL)

    assert response.status_code == 409


async def test_start_session_with_expired_consent_returns_409(client, db, senior, variants):
    db.add(VoiceConsent(senior_id=UUID(senior["id"]), consent_text_version="1", expires_at=utc(2026, 1, 1)))
    await db.commit()

    response = await client.post(SESSIONS_URL)

    assert response.status_code == 409


async def test_start_session_again_returns_the_open_one(client, db, senior, consent, variants):
    first = (await client.post(SESSIONS_URL)).json()

    response = await client.post(SESSIONS_URL)

    assert response.status_code == 200
    assert response.json() == first
    assert len((await db.scalars(select(VoiceSession))).all()) == 1


async def test_start_session_without_variants_returns_409(client, senior, consent):
    response = await client.post(SESSIONS_URL)

    assert response.status_code == 409


async def test_start_session_leaves_out_tasks_without_active_variants(client, db, senior, consent, variants):
    variants["CTD_KITCHEN"].active = False
    await db.commit()

    session = (await client.post(SESSIONS_URL)).json()

    assert codes(session) == ["SFT_ANIMALS", "PFT_K"]


# ============================================================
# ROTATION OF VARIANTS
# ============================================================

async def test_next_session_takes_the_next_variants(client, db, senior, consent, variants):
    await finish_session(client, db, {"SFT", "PFT", "CTD"})

    session = (await client.post(SESSIONS_URL)).json()

    # CTD has only one variant, so it repeats
    assert codes(session) == ["SFT_FRUIT", "PFT_M", "CTD_KITCHEN"]


async def test_rotation_starts_again_after_the_last_variant(client, db, senior, consent, variants):
    for _ in range(2):
        await finish_session(client, db, {"SFT", "PFT", "CTD"})

    session = (await client.post(SESSIONS_URL)).json()

    assert codes(session) == ["SFT_TOOLS", "PFT_K", "CTD_KITCHEN"]


async def test_skipped_task_keeps_its_variant(client, db, senior, consent, variants):
    await finish_session(client, db, {"SFT"})

    session = (await client.post(SESSIONS_URL)).json()

    assert codes(session) == ["SFT_FRUIT", "PFT_K", "CTD_KITCHEN"]


async def test_expired_session_does_not_move_rotation(client, db, senior, consent, variants):
    await client.post(SESSIONS_URL)
    await close_abandoned_voice_sessions(db, datetime.now(timezone.utc) + timedelta(days=2))

    response = await client.post(SESSIONS_URL)

    assert response.status_code == 201
    assert codes(response.json()) == ["SFT_ANIMALS", "PFT_K", "CTD_KITCHEN"]


async def test_rotation_skips_inactive_variants(client, db, senior, consent, variants):
    await finish_session(client, db, {"SFT"})
    variants["SFT_FRUIT"].active = False
    await db.commit()

    session = (await client.post(SESSIONS_URL)).json()

    assert codes(session)[0] == "SFT_TOOLS"


async def test_rotation_is_per_senior(client, db, senior, consent, variants, make_senior, sign_in_senior):
    await finish_session(client, db, {"SFT", "PFT", "CTD"})
    other = await make_senior()
    db.add(VoiceConsent(senior_id=UUID(other["id"]), consent_text_version="1", expires_at=utc(2099, 1, 1)))
    await db.commit()
    sign_in_senior(other["id"])

    session = (await client.post(SESSIONS_URL)).json()

    assert codes(session) == ["SFT_ANIMALS", "PFT_K", "CTD_KITCHEN"]


# ============================================================
# CURRENT SESSION
# ============================================================

async def test_current_session(client, senior, consent, variants):
    started = (await client.post(SESSIONS_URL)).json()

    response = await client.get(f"{SESSIONS_URL}/current")

    assert response.status_code == 200
    assert response.json() == started


async def test_current_session_none_returns_404(client, db, senior, consent, variants):
    no_session = await client.get(f"{SESSIONS_URL}/current")
    await finish_session(client, db, {"SFT"})
    after_completing = await client.get(f"{SESSIONS_URL}/current")

    assert (no_session.status_code, after_completing.status_code) == (404, 404)


# ============================================================
# COMPLETING A SESSION
# ============================================================

async def test_complete_session(client, db, senior, consent, variants):
    session = (await client.post(SESSIONS_URL)).json()
    await upload(db, session["recordings"][0]["id"])

    response = await client.post(f"{SESSIONS_URL}/{session['id']}/complete")

    assert response.status_code == 200
    completed = response.json()
    assert completed["status"] == "QUEUED"
    assert completed["completed_at"] is not None
    assert completed["recordings"][0]["uploaded_at"] is not None


async def test_complete_session_again_returns_it(client, db, senior, consent, variants):
    session = await finish_session(client, db, {"SFT"})

    response = await client.post(f"{SESSIONS_URL}/{session['id']}/complete")

    assert response.status_code == 200
    assert response.json()["status"] == "QUEUED"


async def test_complete_session_without_uploads_returns_409(client, senior, consent, variants):
    session = (await client.post(SESSIONS_URL)).json()

    response = await client.post(f"{SESSIONS_URL}/{session['id']}/complete")

    assert response.status_code == 409


async def test_complete_expired_session_returns_409(client, db, senior, consent, variants):
    session = (await client.post(SESSIONS_URL)).json()
    await close_abandoned_voice_sessions(db, datetime.now(timezone.utc) + timedelta(days=2))

    response = await client.post(f"{SESSIONS_URL}/{session['id']}/complete")

    assert response.status_code == 409


async def test_complete_other_seniors_session_returns_404(
    client, db, senior, consent, variants, make_senior, sign_in_senior
):
    session = (await client.post(SESSIONS_URL)).json()
    await upload(db, session["recordings"][0]["id"])
    sign_in_senior((await make_senior())["id"])

    response = await client.post(f"{SESSIONS_URL}/{session['id']}/complete")

    assert response.status_code == 404


async def test_complete_missing_session_returns_404(client, senior):
    response = await client.post(f"{SESSIONS_URL}/{uuid4()}/complete")

    assert response.status_code == 404


async def test_start_new_session_after_completing(client, db, senior, consent, variants):
    first = await finish_session(client, db, {"SFT"})

    response = await client.post(SESSIONS_URL)

    assert response.status_code == 201
    assert response.json()["id"] != first["id"]


# ============================================================
# ABANDONED SESSIONS (WORKER)
# ============================================================

async def test_abandoned_sessions_closed_after_a_day(client, db, senior, consent, variants, make_senior, sign_in_senior):
    with_upload = (await client.post(SESSIONS_URL)).json()
    await upload(db, with_upload["recordings"][0]["id"])
    other = await make_senior()
    db.add(VoiceConsent(senior_id=UUID(other["id"]), consent_text_version="1", expires_at=utc(2099, 1, 1)))
    await db.commit()
    sign_in_senior(other["id"])
    without_upload = (await client.post(SESSIONS_URL)).json()
    started_at = datetime.fromisoformat(with_upload["created_at"])

    before = await close_abandoned_voice_sessions(db, started_at + timedelta(hours=23))
    after = await close_abandoned_voice_sessions(db, started_at + timedelta(hours=25))
    again = await close_abandoned_voice_sessions(db, started_at + timedelta(hours=26))

    assert (before, after, again) == (0, 2, 0)
    db.expire_all()
    statuses = {
        str(session.id): (session.status, session.completed_at)
        for session in await db.scalars(select(VoiceSession))
    }
    assert statuses == {
        with_upload["id"]: (VoiceSessionStatus.QUEUED, started_at + timedelta(hours=25)),
        without_upload["id"]: (VoiceSessionStatus.EXPIRED, started_at + timedelta(hours=25)),
    }


# ============================================================
# UPLOADING RECORDINGS
# ============================================================

def recording_url(session: dict, index: int = 0) -> str:
    return f"{SESSIONS_URL}/{session['id']}/recordings/{session['recordings'][index]['id']}"


async def put_recording(client, url: str, content: bytes, **form):
    return await client.put(url, files={"file": ("task.wav", content, "audio/wav")}, data=form)


def stored_files(storage: Path) -> list[Path]:
    return [path for path in storage.rglob("*") if path.is_file()]


async def test_upload_recording(client, db, storage, senior, consent, variants):
    session = (await client.post(SESSIONS_URL)).json()

    response = await put_recording(client, recording_url(session), wav(seconds=2.5))

    assert response.status_code == 200
    recording = response.json()
    assert recording["duration_s"] == 2.5
    assert recording["quality_status"] == "OK"
    assert recording["uploaded_at"] is not None
    # Stored under the senior, named after the recording
    stored = storage / senior["id"] / f"{recording['id']}.wav"
    assert stored_files(storage) == [stored]
    assert stored.read_bytes() == wav(seconds=2.5)

    current = (await client.get(f"{SESSIONS_URL}/current")).json()
    assert current["status"] == "UPLOADING"
    path = await db.scalar(select(VoiceRecording.storage_path).where(VoiceRecording.id == UUID(recording["id"])))
    assert path == f"{senior['id']}/{recording['id']}.wav"


async def test_upload_recording_with_the_phones_quality_check(client, senior, consent, variants):
    session = (await client.post(SESSIONS_URL)).json()

    response = await put_recording(
        client, recording_url(session), wav(), quality_status="BAD", quality_reason="za cicho"
    )

    assert response.status_code == 200
    assert response.json()["quality_status"] == "BAD"


async def test_upload_recording_again_replaces_it(client, storage, senior, consent, variants):
    session = (await client.post(SESSIONS_URL)).json()
    await put_recording(client, recording_url(session), wav(seconds=2))

    response = await put_recording(client, recording_url(session), wav(seconds=3))

    assert response.status_code == 200
    assert response.json()["duration_s"] == 3
    assert [path.read_bytes() for path in stored_files(storage)] == [wav(seconds=3)]


async def test_upload_recording_returns_503_when_the_storage_is_down(
    client, db, monkeypatch, senior, consent, variants
):
    async def storage_down(upload, path):
        raise StorageUnavailable

    monkeypatch.setattr(voice_service, "save_recording", storage_down)
    session = (await client.post(SESSIONS_URL)).json()

    response = await put_recording(client, recording_url(session), wav())

    assert response.status_code == 503
    # Nothing is recorded, so the phone can try again
    assert (await client.get(f"{SESSIONS_URL}/current")).json()["status"] == "CREATED"
    assert await db.scalar(select(func.count()).select_from(VoiceRecording).where(VoiceRecording.uploaded_at.is_not(None))) == 0


@pytest.mark.parametrize(
    "content",
    [
        b"not a recording",
        wav(rate=44_100),
        wav(channels=2),
        wav(width=1),
        wav(seconds=0),
        wav(seconds=201),
        b"\x00" * (8 * 1024 * 1024 + 1),
    ],
    ids=["not-wav", "44khz", "stereo", "8bit", "empty", "too-long", "too-big"],
)
async def test_upload_recording_in_another_format_returns_422(client, storage, senior, consent, variants, content):
    session = (await client.post(SESSIONS_URL)).json()

    response = await put_recording(client, recording_url(session), content)

    assert response.status_code == 422
    # Nothing stored, not even a part of the file
    assert stored_files(storage) == []
    current = (await client.get(f"{SESSIONS_URL}/current")).json()
    assert current["status"] == "CREATED"
    assert current["recordings"][0]["uploaded_at"] is None


async def test_upload_recording_to_closed_session_returns_409(client, db, senior, consent, variants):
    session = await finish_session(client, db, {"SFT"})

    response = await put_recording(client, recording_url(session, 1), wav())

    assert response.status_code == 409


async def test_upload_recording_of_other_senior_returns_404(
    client, senior, consent, variants, make_senior, sign_in_senior
):
    session = (await client.post(SESSIONS_URL)).json()
    sign_in_senior((await make_senior())["id"])

    response = await put_recording(client, recording_url(session), wav())

    assert response.status_code == 404


async def test_upload_recording_of_another_session_returns_404(client, db, senior, consent, variants):
    first = await finish_session(client, db, {"SFT"})
    second = (await client.post(SESSIONS_URL)).json()

    response = await put_recording(
        client, f"{SESSIONS_URL}/{second['id']}/recordings/{first['recordings'][0]['id']}", wav()
    )

    assert response.status_code == 404


async def test_complete_session_after_upload(client, senior, consent, variants):
    session = (await client.post(SESSIONS_URL)).json()
    await put_recording(client, recording_url(session, 2), wav())

    response = await client.post(f"{SESSIONS_URL}/{session['id']}/complete")

    assert response.status_code == 200
    assert response.json()["status"] == "QUEUED"


# ============================================================
# WITHDRAWING THE CONSENT
# ============================================================

async def rows(db, model, senior_id: str | None = None) -> int:
    """Rows of the model, of one senior when given."""
    db.expire_all()
    query = select(func.count()).select_from(model)
    if senior_id is not None:
        query = query.where(model.senior_id == UUID(senior_id))
    return await db.scalar(query)


async def test_withdraw_consent_deletes_the_collected_data(
    client, db, storage, senior, consent, variants, make_senior, fill_senior_data
):
    session = (await client.post(SESSIONS_URL)).json()
    await put_recording(client, recording_url(session), wav())
    db.add(VoiceBaseline(senior_id=UUID(senior["id"]), metric="SFT.correct_words", pipeline_version="1"))
    await db.commit()
    # Another senior's data stays
    other = await make_senior()
    await fill_senior_data(other["id"])
    (storage / other["id"]).mkdir()
    (storage / other["id"] / "kept.wav").write_bytes(wav())

    response = await client.delete(CONSENT_URL)

    assert response.status_code == 204
    assert (await client.get(CONSENT_URL)).json()["state"] == "WITHDRAWN"
    assert (await rows(db, VoiceSession, senior["id"]), await rows(db, VoiceBaseline, senior["id"])) == (0, 0)
    assert not (storage / senior["id"]).exists()
    # The consent stays as history
    assert await rows(db, VoiceConsent, senior["id"]) == 1

    assert (await rows(db, VoiceSession, other["id"]), await rows(db, VoiceBaseline, other["id"])) == (1, 1)
    # Only the other senior's results are left
    assert (await rows(db, VoiceFeatures), await rows(db, VoiceScore)) == (1, 1)
    assert (storage / other["id"] / "kept.wav").exists()


async def test_withdraw_consent_without_consent_returns_204(client, senior):
    response = await client.delete(CONSENT_URL)

    assert response.status_code == 204
    assert (await client.get(CONSENT_URL)).json()["state"] == "NONE"


async def test_new_consent_after_withdrawal_starts_from_scratch(client, db, senior, consent, variants):
    await finish_session(client, db, {"SFT", "PFT", "CTD"})
    await client.delete(CONSENT_URL)

    granted = await client.post(CONSENT_URL, json={"consent_text_version": "1"})
    session = (await client.post(SESSIONS_URL)).json()

    assert granted.status_code == 201
    # The history is gone, so the rotation starts again
    assert codes(session) == ["SFT_ANIMALS", "PFT_K", "CTD_KITCHEN"]


# ============================================================
# DELETING THE SENIOR
# ============================================================

async def test_deleting_senior_deletes_recordings(client, db, storage, senior, consent, variants, as_caregiver):
    session = (await client.post(SESSIONS_URL)).json()
    await put_recording(client, recording_url(session), wav())
    caregiver_id = await db.scalar(select(Senior.caregiver_id).where(Senior.id == UUID(senior["id"])))

    async with as_caregiver(str(caregiver_id)):
        response = await client.delete(f"/api/v1/seniors/{senior['id']}")

    assert response.status_code == 204
    assert not (storage / senior["id"]).exists()
