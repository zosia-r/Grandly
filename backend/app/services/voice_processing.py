"""The voice-worker's side of the voice sessions: the queue, the results and deleting the recordings.

Used by voice-worker/, which does the processing itself (speech recognition, features, the model);
kept here, next to the models, so it is tested with the rest of the backend. Every function
commits its own changes.

A QUEUED session is claimed with FOR UPDATE SKIP LOCKED, so two voice-workers never take the same
one, and the claim counts an attempt. The results and the failures are written only while the
session is still the claimed one (PROCESSING, the same attempt): meanwhile it may have been deleted
(consent withdrawn) or taken back as stale.
"""

import re
from dataclasses import dataclass
from datetime import datetime, timedelta
from typing import Any
from uuid import UUID

from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.senior import Senior
from app.models.voice import (
    VoiceFeatures,
    VoiceQualityStatus,
    VoiceRecording,
    VoiceScore,
    VoiceSession,
    VoiceSessionStatus,
    VoiceTask,
    VoiceTaskVariant,
)
from app.services.voice_storage import delete_recording, list_stored_files

# Attempts of a session before it is FAILED; a claim counts as one
MAX_ATTEMPTS = 3

# PROCESSING for longer than this = the voice-worker died in the middle (killed, out of memory, the VM
# restarted); a worker that is stopped gives its session back at once (release_session). Well above the
# longest normal session: ~14 min on the 2 vCPU of the VM
STALE_AFTER = timedelta(hours=2)

MAX_ERROR_LENGTH = 1000

# Sessions whose recordings are no longer needed
FINISHED_STATUSES = (VoiceSessionStatus.DONE, VoiceSessionStatus.FAILED)

# A file nothing refers to is deleted only when it is at least this old: an upload in progress
# stores its file a moment before the recording row refers to it
ORPHAN_AFTER = timedelta(days=1)

# The only files the cleanup may touch: {senior_id}/{recording_id}.wav (voice_storage.recording_path)
# and the .part of an upload that was cut off (the local storage). Anything else is left alone
_UUID = r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
RECORDING_FILE = re.compile(rf"{_UUID}/{_UUID}\.wav(\.part)?")


@dataclass(frozen=True)
class QueuedRecording:
    """An uploaded recording of a claimed session, with its task variant."""

    id: UUID
    task: str
    variant_id: UUID
    params: dict[str, Any]
    storage_path: str


@dataclass(frozen=True)
class ClaimedSession:
    id: UUID
    # attempts after the claim: identifies this claim when the results are written
    attempt: int
    # FEMALE / MALE (the model needs it)
    sex: str
    # SFT, PFT, CTD order; only the uploaded ones
    recordings: list[QueuedRecording]


@dataclass(frozen=True)
class RecordingResult:
    recording_id: UUID
    # JSON-ready (no NaN / inf)
    features: dict[str, Any]
    audio: dict[str, Any]
    quality_status: VoiceQualityStatus
    quality_reason: str | None


@dataclass(frozen=True)
class SessionScore:
    model_version: str
    probability: float
    task_probabilities: dict[str, float]


async def claim_next_session(db: AsyncSession, now: datetime) -> ClaimedSession | None:
    """Take the oldest QUEUED session: PROCESSING, one more attempt. None when the queue is empty."""
    session = await db.scalar(
        select(VoiceSession)
        .where(VoiceSession.status == VoiceSessionStatus.QUEUED)
        .order_by(VoiceSession.completed_at, VoiceSession.id)
        .limit(1)
        .with_for_update(skip_locked=True)
    )
    if session is None:
        return None

    session.status = VoiceSessionStatus.PROCESSING
    session.attempts += 1
    session.processing_started_at = now

    rows = (
        await db.execute(
            select(VoiceRecording, VoiceTaskVariant)
            .join(VoiceTaskVariant, VoiceTaskVariant.id == VoiceRecording.variant_id)
            .where(
                VoiceRecording.session_id == session.id,
                VoiceRecording.uploaded_at.is_not(None),
                VoiceRecording.storage_path.is_not(None),
            )
        )
    ).all()
    task_order = list(VoiceTask)
    recordings = [
        QueuedRecording(
            id=recording.id,
            task=variant.task.value,
            variant_id=variant.id,
            params=variant.params,
            storage_path=recording.storage_path,
        )
        for recording, variant in sorted(rows, key=lambda row: task_order.index(row[1].task))
    ]
    sex = await db.scalar(select(Senior.sex).where(Senior.id == session.senior_id))

    claimed = ClaimedSession(
        id=session.id,
        attempt=session.attempts,
        sex=sex.value,
        recordings=recordings,
    )
    await db.commit()
    return claimed


async def save_results(
    db: AsyncSession,
    claimed: ClaimedSession,
    pipeline_version: str,
    results: list[RecordingResult],
    score: SessionScore | None,
) -> bool:
    """Write the features of every recording and the score (None: no score),
    and mark the session DONE. False, with nothing written, when the session is no longer this claim.

    The worker's quality check can only lower the phone's one: BAD from either stays BAD.
    """
    session = await _still_claimed(db, claimed)
    if session is None:
        return False

    recordings = {
        recording.id: recording
        for recording in await db.scalars(
            select(VoiceRecording).where(VoiceRecording.id.in_([result.recording_id for result in results]))
        )
    }
    for result in results:
        db.add(
            VoiceFeatures(
                recording_id=result.recording_id,
                pipeline_version=pipeline_version,
                features=result.features,
                audio=result.audio,
            )
        )
        recording = recordings[result.recording_id]
        # The phone always sends its result with the upload (OK when it gives none)
        if result.quality_status == VoiceQualityStatus.BAD:
            recording.quality_status = result.quality_status
            recording.quality_reason = result.quality_reason

    if score is not None:
        db.add(
            VoiceScore(
                session_id=session.id,
                model_version=score.model_version,
                probability=score.probability,
                task_probabilities=score.task_probabilities,
            )
        )

    session.status = VoiceSessionStatus.DONE
    session.last_error = None
    await db.commit()
    return True


async def fail_session(
    db: AsyncSession,
    claimed: ClaimedSession,
    error: str,
    permanent: bool = False,
) -> VoiceSessionStatus | None:
    """Record a failed attempt: back to QUEUED, or FAILED after the last attempt or when trying
    again cannot help (`permanent`). Returns the new status; None when the session is no longer this claim.
    """
    session = await _still_claimed(db, claimed)
    if session is None:
        return None

    session.status = (
        VoiceSessionStatus.FAILED
        if permanent or session.attempts >= MAX_ATTEMPTS
        else VoiceSessionStatus.QUEUED
    )
    session.last_error = error[:MAX_ERROR_LENGTH]
    new_status = session.status
    await db.commit()
    return new_status


async def release_session(db: AsyncSession, claimed: ClaimedSession) -> bool:
    """Give a claimed session back to the queue, the attempt not counted: the voice-worker is being
    stopped (docker stop, a deployment), not failing. Returns False when it is no longer this claim.

    The caller must not write anything for this claim afterwards: the next claim gets the same attempt
    number. The voice-worker exits right after.
    """
    session = await _still_claimed(db, claimed)
    if session is None:
        return False

    session.status = VoiceSessionStatus.QUEUED
    session.attempts -= 1
    session.processing_started_at = None
    await db.commit()
    return True


async def requeue_stale_sessions(db: AsyncSession, now: datetime) -> int:
    """Sessions left PROCESSING by a voice-worker that stopped: back to QUEUED, or FAILED after the
    last attempt. Returns how many.
    """
    sessions = (
        await db.scalars(
            select(VoiceSession)
            .where(
                VoiceSession.status == VoiceSessionStatus.PROCESSING,
                VoiceSession.processing_started_at <= now - STALE_AFTER,
            )
            .with_for_update(skip_locked=True)
        )
    ).all()

    for session in sessions:
        session.status = (
            VoiceSessionStatus.FAILED if session.attempts >= MAX_ATTEMPTS else VoiceSessionStatus.QUEUED
        )
        session.last_error = "Processing was interrupted (the voice-worker stopped)"

    await db.commit()
    return len(sessions)


async def delete_processed_recordings(db: AsyncSession, now: datetime) -> int:
    """Delete the audio of the DONE and FAILED sessions and mark it deleted. Returns how many.

    The voice-worker calls it after every session; it also picks up what an earlier call missed.
    """
    recordings = (
        await db.scalars(
            select(VoiceRecording)
            .join(VoiceSession, VoiceSession.id == VoiceRecording.session_id)
            .where(VoiceSession.status.in_(FINISHED_STATUSES), VoiceRecording.storage_path.is_not(None))
            .with_for_update(of=VoiceRecording, skip_locked=True)
        )
    ).all()

    for recording in recordings:
        # Deleting a file that is already gone is no error, so a repeated call is harmless
        await delete_recording(recording.storage_path)
        recording.storage_path = None
        recording.files_deleted_at = now

    await db.commit()
    return len(recordings)


async def delete_orphaned_files(db: AsyncSession, now: datetime) -> int:
    """Delete the recording files no recording refers to, older than ORPHAN_AFTER. Returns how many.

    They are what a failed delete leaves behind: the files of a senior whose consent was withdrawn
    or who was deleted (removed after the commit), of a recording marked deleted whose file was not
    (Azure), of an upload whose database write failed, and the .part of an interrupted upload.
    Raises StorageUnavailable when the storage cannot be listed.
    """
    candidates = [
        file.path
        for file in await list_stored_files()
        if RECORDING_FILE.fullmatch(file.path) and file.modified_at <= now - ORPHAN_AFTER
    ]
    if not candidates:
        return 0

    referenced = set(
        await db.scalars(select(VoiceRecording.storage_path).where(VoiceRecording.storage_path.in_(candidates)))
    )
    orphans = [path for path in candidates if path not in referenced]
    for path in orphans:
        await delete_recording(path)
    return len(orphans)


async def _still_claimed(db: AsyncSession, claimed: ClaimedSession) -> VoiceSession | None:
    return await db.scalar(
        select(VoiceSession)
        .where(
            VoiceSession.id == claimed.id,
            VoiceSession.status == VoiceSessionStatus.PROCESSING,
            VoiceSession.attempts == claimed.attempt,
        )
        .with_for_update()
    )
