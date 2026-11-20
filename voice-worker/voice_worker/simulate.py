"""Development only: the whole flow of a voice session on the local stack, with recordings from a directory
in place of the phone.

1. the phone's part, through the backend's own functions (app.services.voice_service) - only HTTP and the
   Firebase token are skipped: the consent, the session with the next variant of each task (the real
   rotation), the upload (the WAV check and the storage of VOICE_STORAGE_BACKEND), closing the session -> QUEUED
2. the voice-worker - running in its own container - claims and processes it
3. this script waits and shows what the worker left in the database and the storage

Two terminals, from the repository root:

    docker compose --profile voice up voice-worker
    docker compose run --rm -v ./voice-worker/samples:/samples voice-worker python -m voice_worker.simulate /samples

The directory holds SFT.wav, PFT.wav and/or CTD.wav (16 kHz, mono, 16-bit); a missing task is skipped, as
when the senior skips it. The session belongs to a simulated senior (created on the first run, its caregiver
is voice-simulation@example.invalid), or to the senior given with --senior. --sex NONE: a senior without the
sex set (features, no score).
"""

import argparse
import asyncio
import time
from pathlib import Path
from uuid import UUID

from fastapi import UploadFile
from sqlalchemy import select

import app.models  # noqa: F401  (registers all models, so their relationships resolve)
from app.core.config import settings
from app.db.session import AsyncSessionLocal, engine
from app.models.caregiver import Caregiver
from app.models.senior import Senior, Sex
from app.models.voice import (
    VoiceFeatures,
    VoiceQualityStatus,
    VoiceRecording,
    VoiceScore,
    VoiceSession,
    VoiceSessionStatus,
    VoiceTaskVariant,
)
from app.schemas.voice import VoiceConsentCreate
from app.services import voice_service

SIMULATION_UID = "voice-simulation"
FINAL_STATUSES = (VoiceSessionStatus.DONE, VoiceSessionStatus.FAILED)
WAIT_POLL_SECONDS = 10


async def simulated_senior(db, sex: Sex | None) -> Senior:
    """The simulated senior with the sex asked for, created on the first run."""
    caregiver = await db.scalar(select(Caregiver).where(Caregiver.firebase_uid == SIMULATION_UID))
    if caregiver is None:
        caregiver = Caregiver(
            first_name="Symulacja",
            last_name="Opiekun",
            email=f"{SIMULATION_UID}@example.invalid",
            firebase_uid=SIMULATION_UID,
        )
        db.add(caregiver)
        await db.flush()

    senior = await db.scalar(select(Senior).where(Senior.caregiver_id == caregiver.id).limit(1))
    if senior is None:
        senior = Senior(caregiver_id=caregiver.id, first_name="Symulacja", last_name="Głosowa")
        db.add(senior)
    senior.sex = sex
    await db.commit()
    return senior


async def phone(samples: Path, senior_id: UUID | None, sex: Sex | None) -> tuple[UUID, dict[str, str]]:
    """The phone's part; returns the session id and the storage path of every uploaded recording."""
    async with AsyncSessionLocal() as db:
        if senior_id is None:
            senior = await simulated_senior(db, sex)
        else:
            senior = await db.get(Senior, senior_id)
            if senior is None:
                raise SystemExit(f"No senior {senior_id}")
        print(f"Senior {senior.id}, sex {senior.sex.value if senior.sex else 'not set (no score)'}")

        await voice_service.grant_consent(db, senior, VoiceConsentCreate(consent_text_version="simulation"))
        # The open session of an earlier, interrupted run is continued, as the phone does
        session, _ = await voice_service.start_session(db, senior)

        uploaded = {}
        for recording in session.recordings:
            task = recording.variant.task.value
            source = samples / f"{task}.wav"
            if not source.exists():
                print(f"{task}: skipped (no {source.name})")
                continue

            with open(source, "rb") as file:
                await voice_service.upload_recording(
                    db,
                    senior,
                    session.id,
                    recording.id,
                    UploadFile(file, filename=source.name),
                    VoiceQualityStatus.OK,
                    None,
                )
            uploaded[task] = await db.scalar(
                select(VoiceRecording.storage_path).where(VoiceRecording.id == recording.id)
            )
            print(f"{task}: uploaded {source.name}, variant {recording.variant.code}")

        if not uploaded:
            raise SystemExit(f"No SFT.wav, PFT.wav or CTD.wav in {samples}")

        closed = await voice_service.complete_session(db, senior, session.id)
        print(f"Session {session.id}: {closed.status.value} ({settings.VOICE_STORAGE_BACKEND} storage)\n")

    await engine.dispose()
    return session.id, uploaded


async def wait_for_worker(session_id: UUID, timeout_s: int) -> VoiceSession:
    started = time.monotonic()
    last = None
    while True:
        async with AsyncSessionLocal() as db:
            session = await db.get(VoiceSession, session_id)
        if session is None:
            raise SystemExit("The session was deleted (consent withdrawn?)")

        state = (session.status, session.attempts)
        if state != last:
            error = f", last error: {session.last_error}" if session.last_error else ""
            print(f"{time.monotonic() - started:5.0f} s  {session.status.value}, attempt {session.attempts}{error}")
            last = state

        if session.status in FINAL_STATUSES:
            return session
        if time.monotonic() - started > timeout_s:
            raise SystemExit(f"Not processed within {timeout_s} s - is the voice-worker running?")
        await asyncio.sleep(WAIT_POLL_SECONDS)


async def report(session: VoiceSession, uploaded: dict[str, str]) -> None:
    """What the worker left: the features, the score, the recordings deleted."""
    async with AsyncSessionLocal() as db:
        rows = (
            await db.execute(
                select(VoiceRecording, VoiceTaskVariant.task, VoiceFeatures)
                .join(VoiceTaskVariant, VoiceTaskVariant.id == VoiceRecording.variant_id)
                .outerjoin(VoiceFeatures, VoiceFeatures.recording_id == VoiceRecording.id)
                .where(VoiceRecording.session_id == session.id)
            )
        ).all()
        score = await db.scalar(select(VoiceScore).where(VoiceScore.session_id == session.id))

        print()
        for recording, voice_task, features in rows:
            task = voice_task.value
            if task not in uploaded:
                continue
            if features is None:
                print(f"{task}: no features")
            else:
                n_null = sum(value is None for value in features.features.values())
                audio = features.audio or {}
                print(
                    f"{task}: {len(features.features)} features ({n_null} null), pipeline {features.pipeline_version}, "
                    f"quality {recording.quality_status.value}"
                    f"{f' ({recording.quality_reason})' if recording.quality_reason else ''}, "
                    f"speech {audio.get('speech_s', float('nan')):.1f} s of {audio.get('duration_s', float('nan')):.1f} s"
                )
            deleted = recording.storage_path is None and recording.files_deleted_at is not None
            on_disk = (
                (settings.VOICE_STORAGE_DIR / uploaded[task]).exists()
                if settings.VOICE_STORAGE_BACKEND == "local"
                else None
            )
            print(
                f"     recording deleted: {'yes' if deleted else 'NO'}"
                + ("" if on_disk is None else f", file still on disk: {'YES' if on_disk else 'no'}")
            )

        if score is None:
            print("score: none")
        else:
            per_task = ", ".join(f"{task} {p:.3f}" for task, p in score.task_probabilities.items())
            print(f"score: probability {score.probability:.3f} (model {score.model_version}); per task {per_task}")

    await engine.dispose()


async def main(samples: Path, senior_id: UUID | None, sex: Sex | None, timeout_s: int) -> None:
    session_id, uploaded = await phone(samples, senior_id, sex)
    session = await wait_for_worker(session_id, timeout_s)
    await report(session, uploaded)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("samples", type=Path, help="directory with SFT.wav, PFT.wav, CTD.wav")
    parser.add_argument("--senior", type=UUID, help="an existing senior instead of the simulated one")
    parser.add_argument("--sex", choices=["FEMALE", "MALE", "NONE"], default="FEMALE",
                        help="sex of the simulated senior; NONE = not set")
    parser.add_argument("--timeout", type=int, default=45 * 60, help="how long to wait for the worker, in s")
    args = parser.parse_args()
    sex = None if args.sex == "NONE" else Sex(args.sex)
    asyncio.run(main(args.samples, args.senior, sex, args.timeout))
