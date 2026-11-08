"""Voice exercise: the senior's consent and the weekly sessions (see voice_architecture.md).

Everything here is called from the senior's own phone, the senior comes from the token.
"""

from datetime import datetime, timedelta, timezone
from uuid import UUID
from zoneinfo import ZoneInfo

from dateutil.relativedelta import relativedelta
from fastapi import HTTPException, UploadFile, status
from sqlalchemy import delete, select, update
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.models.category import Category
from app.models.occurrence import Occurrence, OccurrenceStatus
from app.models.reminder import Reminder
from app.models.senior import Senior
from app.models.voice import (
    OPEN_SESSION_STATUSES,
    VoiceBaseline,
    VoiceConsent,
    VoiceQualityStatus,
    VoiceRecording,
    VoiceSession,
    VoiceSessionStatus,
    VoiceTask,
    VoiceTaskVariant,
)
from app.schemas.voice import (
    VoiceConsentCreate,
    VoiceConsentResponse,
    VoiceConsentState,
    VoiceConsentStatus,
    VoiceAvailability,
    VoiceRecordingResponse,
    VoiceSessionResponse,
    VoiceUnavailableReason,
)
from app.services.occurrence_calculation import calculate_occurrences
from app.services.recurrence import validate_rrule
from app.services.reminder_service import deactivate_reminder
from app.services.voice_storage import (
    InvalidRecording,
    delete_recording,
    delete_senior_recordings,
    recording_path,
    save_recording,
)

# After this the app asks for the consent again
CONSENT_VALIDITY = relativedelta(months=6)

# The weekly reminder of the exercise, created with the consent
VOICE_CATEGORY = "VOICE_EXERCISE"
REMINDER_TITLE = "Ćwiczenie głosowe"
REMINDER_DESCRIPTION = "Krótkie ćwiczenie mowy, około 5 minut. Otwórz je w aplikacji."

# Enough to find the weekly reminder's last time, and its next one even when it was moved
# far ahead
WINDOW_LOOKBACK = timedelta(days=8)
WINDOW_LOOKAHEAD = timedelta(days=366)

UNAVAILABLE_DETAILS = {
    VoiceUnavailableReason.NO_CONSENT: "The senior has no valid consent to the voice exercise",
    VoiceUnavailableReason.NOT_YET: "The voice exercise is not available yet",
    VoiceUnavailableReason.DONE: "This week's voice exercise is done",
}

# Sessions that are already closed; completing one again returns it as it is
CLOSED_SESSION_STATUSES = (
    VoiceSessionStatus.QUEUED,
    VoiceSessionStatus.PROCESSING,
    VoiceSessionStatus.DONE,
    VoiceSessionStatus.FAILED,
)


# ============================================================
# CONSENT
# ============================================================

async def get_consent_status(db: AsyncSession, senior: Senior) -> VoiceConsentStatus:
    """The state of the senior's newest consent."""
    consent = await db.scalar(
        select(VoiceConsent)
        .where(VoiceConsent.senior_id == senior.id)
        .order_by(VoiceConsent.granted_at.desc())
        .limit(1)
    )

    if consent is None:
        state = VoiceConsentState.NONE
    elif consent.withdrawn_at is not None:
        state = VoiceConsentState.WITHDRAWN
    elif consent.expires_at <= datetime.now(timezone.utc):
        state = VoiceConsentState.EXPIRED
    else:
        state = VoiceConsentState.ACTIVE

    return VoiceConsentStatus(
        state=state,
        consent=VoiceConsentResponse.model_validate(consent) if consent else None,
    )


async def grant_consent(
    db: AsyncSession,
    senior: Senior,
    data: VoiceConsentCreate,
) -> tuple[VoiceConsent, bool]:
    """Save the senior's consent for 6 months. A valid consent is returned instead of
    adding another one, so tapping again is harmless. Returns it and whether it is new.
    """
    now = datetime.now(timezone.utc)

    existing = await _get_valid_consent(db, senior.id, now)
    if existing is not None:
        return existing, False

    consent = VoiceConsent(
        senior_id=senior.id,
        consent_text_version=data.consent_text_version,
        granted_at=now,
        expires_at=now + CONSENT_VALIDITY,
    )
    db.add(consent)
    await _ensure_weekly_reminder(db, senior, now)

    try:
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        raise

    return consent, True


async def withdraw_consent(db: AsyncSession, senior: Senior) -> None:
    """Withdraw the consent and delete everything the exercise collected: the sessions with
    their recordings, features and scores, the personal norm, and the audio files. The
    weekly reminder stops (its past stays in the calendar like any deleted reminder's). The
    consent rows stay, as the history of what the senior agreed to and when.
    """
    now = datetime.now(timezone.utc)

    try:
        reminder = await _get_weekly_reminder(db, senior.id)
        if reminder is not None:
            await deactivate_reminder(db, reminder)

        await db.execute(
            update(VoiceConsent)
            .where(VoiceConsent.senior_id == senior.id, VoiceConsent.withdrawn_at.is_(None))
            .values(withdrawn_at=now)
        )
        # Recordings, features and scores go with their sessions (cascade)
        await db.execute(delete(VoiceSession).where(VoiceSession.senior_id == senior.id))
        await db.execute(delete(VoiceBaseline).where(VoiceBaseline.senior_id == senior.id))
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        raise

    # After the commit: if this fails, only files without any data are left
    delete_senior_recordings(senior.id)


async def _get_valid_consent(db: AsyncSession, senior_id: UUID, now: datetime) -> VoiceConsent | None:
    return await db.scalar(
        select(VoiceConsent)
        .where(
            VoiceConsent.senior_id == senior_id,
            VoiceConsent.withdrawn_at.is_(None),
            VoiceConsent.expires_at > now,
        )
        .order_by(VoiceConsent.granted_at.desc())
        .limit(1)
    )


# ============================================================
# WEEKLY REMINDER AND AVAILABILITY
# ============================================================

async def get_availability(db: AsyncSession, senior: Senior) -> VoiceAvailability:
    """Whether the senior can do the exercise now: from each time of the weekly reminder
    until the next one, once. A session left open can always be continued.
    """
    now = datetime.now(timezone.utc)

    reminder = await _get_weekly_reminder(db, senior.id)
    if reminder is None or await _get_valid_consent(db, senior.id, now) is None:
        return VoiceAvailability(
            available=False,
            reason=VoiceUnavailableReason.NO_CONSENT,
            current_window_start=None,
            next_window_start=None,
            open_session_id=None,
        )

    window_start, next_start = _window_around(reminder, ZoneInfo(senior.timezone), now)
    open_session = await _get_open_session(db, senior.id)

    if open_session is not None:
        reason = None
    elif window_start is None:
        reason = VoiceUnavailableReason.NOT_YET
    elif await _done_in_window(db, senior.id, window_start):
        reason = VoiceUnavailableReason.DONE
    else:
        reason = None

    return VoiceAvailability(
        available=reason is None,
        reason=reason,
        current_window_start=window_start,
        next_window_start=next_start,
        open_session_id=open_session.id if open_session else None,
    )


async def mark_week_done(db: AsyncSession, senior_id: UUID, timezone_name: str, session: VoiceSession) -> None:
    """Mark the weekly reminder's occurrence the session belongs to as DONE, so the calendar
    shows the exercise as done. Does not commit.
    """
    reminder = await _get_weekly_reminder(db, senior_id)
    if reminder is None:
        return

    window_start, _ = _window_around(reminder, ZoneInfo(timezone_name), session.created_at)
    if window_start is None:
        return

    completed_at = session.completed_at or datetime.now(timezone.utc)
    await db.execute(
        insert(Occurrence)
        .values(
            reminder_id=reminder.id,
            original_scheduled_at=window_start,
            scheduled_at=window_start,
            status=OccurrenceStatus.DONE,
            completed_at=completed_at,
        )
        .on_conflict_do_update(
            index_elements=["reminder_id", "original_scheduled_at"],
            set_={"status": OccurrenceStatus.DONE, "completed_at": completed_at},
        )
    )


async def _ensure_weekly_reminder(db: AsyncSession, senior: Senior, now: datetime) -> None:
    """Add the weekly reminder, at the weekday and time the senior agreed (so the first
    exercise is available right away), unless it is there already, e.g. after a consent
    expired and was given again. Does not commit.
    """
    if await _get_weekly_reminder(db, senior.id) is not None:
        return

    starts_at_local = now.astimezone(ZoneInfo(senior.timezone)).replace(tzinfo=None, second=0, microsecond=0)
    db.add(
        Reminder(
            senior_id=senior.id,
            category_id=await db.scalar(select(Category.id).where(Category.code == VOICE_CATEGORY)),
            title=REMINDER_TITLE,
            description=REMINDER_DESCRIPTION,
            starts_at_local=starts_at_local,
            rrule=validate_rrule("FREQ=WEEKLY", starts_at_local),
        )
    )


async def _get_weekly_reminder(db: AsyncSession, senior_id: UUID) -> Reminder | None:
    """The newest version of the senior's weekly voice exercise reminder, if active."""
    return await db.scalar(
        select(Reminder)
        .join(Category, Category.id == Reminder.category_id)
        .where(
            Reminder.senior_id == senior_id,
            Category.code == VOICE_CATEGORY,
            Reminder.is_active.is_(True),
            Reminder.replaced_by_id.is_(None),
        )
        .limit(1)
    )


def _window_around(reminder: Reminder, tz: ZoneInfo, at: datetime) -> tuple[datetime | None, datetime | None]:
    """The reminder's last time at or before `at` (the window it is in) and its next time
    after it. The last one is None before the reminder's first time.
    """
    after = at + timedelta(seconds=1)
    previous = calculate_occurrences(reminder.starts_at_local, reminder.rrule, tz, at - WINDOW_LOOKBACK, after)
    upcoming = calculate_occurrences(reminder.starts_at_local, reminder.rrule, tz, after, at + WINDOW_LOOKAHEAD)
    return (max(previous) if previous else None, min(upcoming) if upcoming else None)


async def _done_in_window(db: AsyncSession, senior_id: UUID, window_start: datetime) -> bool:
    """Whether a session started in this window was closed; an expired one (nothing uploaded)
    does not count.
    """
    done = await db.scalar(
        select(VoiceSession.id)
        .where(
            VoiceSession.senior_id == senior_id,
            VoiceSession.created_at >= window_start,
            VoiceSession.status.in_(CLOSED_SESSION_STATUSES),
        )
        .limit(1)
    )
    return done is not None


# ============================================================
# SESSIONS
# ============================================================

async def start_session(db: AsyncSession, senior: Senior) -> tuple[VoiceSessionResponse, bool]:
    """Start a session with a recording for each task, in the next variant of its rotation.

    The senior's open session is returned instead of a new one, e.g. after the app was
    restarted. 409 without a valid consent, before the weekly reminder's time, or when
    this week's exercise is done (see get_availability). Returns the session and whether
    it is new.
    """
    existing = await _get_open_session(db, senior.id)
    if existing is not None:
        return to_session_response(existing), False

    availability = await get_availability(db, senior)
    if not availability.available:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail=UNAVAILABLE_DETAILS[availability.reason],
        )

    variants = await _next_variants(db, senior.id)
    if not variants:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="No voice task variants are set up",
        )

    session = VoiceSession(senior_id=senior.id)
    session.recordings = [VoiceRecording(variant=variant) for variant in variants]
    db.add(session)

    try:
        await db.commit()
    except IntegrityError:
        # The phone started a session at the same moment (one open session per senior)
        await db.rollback()
        existing = await _get_open_session(db, senior.id)
        if existing is None:
            raise
        return to_session_response(existing), False
    except SQLAlchemyError:
        await db.rollback()
        raise

    return to_session_response(await _get_session(db, senior.id, session.id)), True


async def get_open_session(db: AsyncSession, senior: Senior) -> VoiceSessionResponse:
    """The session the senior has not closed yet; 404 when there is none."""
    session = await _get_open_session(db, senior.id)
    if session is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="No open voice session",
        )

    return to_session_response(session)


async def upload_recording(
    db: AsyncSession,
    senior: Senior,
    session_id: UUID,
    recording_id: UUID,
    file: UploadFile,
    quality_status: VoiceQualityStatus,
    quality_reason: str | None,
) -> VoiceRecordingResponse:
    """Store the audio of one task of the senior's open session. Uploading again replaces
    it, so the phone can safely retry. 409 once the session is closed: the phone can then
    delete its copy. 422 for a file that is not a recording in the required format.
    """
    session = await _get_session(db, senior.id, session_id)
    recording = next((r for r in session.recordings if r.id == recording_id), None) if session else None
    if recording is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Voice recording not found",
        )

    if session.status not in OPEN_SESSION_STATUSES:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="The session is closed, the recording is no longer needed",
        )

    path = recording_path(senior.id, recording.id)
    try:
        duration = await save_recording(file, path)
    except InvalidRecording as error:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail=str(error),
        ) from None

    recording.storage_path = path
    recording.duration_s = round(duration, 2)
    recording.quality_status = quality_status
    recording.quality_reason = quality_reason
    recording.uploaded_at = datetime.now(timezone.utc)
    session.status = VoiceSessionStatus.UPLOADING

    try:
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        delete_recording(path)
        raise

    return VoiceRecordingResponse.model_validate(recording)


async def complete_session(db: AsyncSession, senior: Senior, session_id: UUID) -> VoiceSessionResponse:
    """Close the session and queue it for the voice-worker; possible with 1-2 of the 3
    recordings. A session closed before is returned as it is, so the phone can retry.
    """
    session = await _get_session(db, senior.id, session_id)
    if session is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Voice session not found",
        )

    if session.status in CLOSED_SESSION_STATUSES:
        return to_session_response(session)

    if session.status == VoiceSessionStatus.EXPIRED:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="The session expired",
        )

    if not any(recording.uploaded_at is not None for recording in session.recordings):
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Upload at least one recording before completing the session",
        )

    session.status = VoiceSessionStatus.QUEUED
    session.completed_at = datetime.now(timezone.utc)
    await mark_week_done(db, senior.id, senior.timezone, session)

    try:
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        raise

    return to_session_response(session)


async def _next_variants(db: AsyncSession, senior_id: UUID) -> list[VoiceTaskVariant]:
    """For each task, the active variant after the one of the senior's last uploaded
    recording of that task, starting again from the first after the last one. A skipped
    task or an expired session does not move the rotation.
    """
    variants = (
        await db.scalars(
            select(VoiceTaskVariant)
            .where(VoiceTaskVariant.active.is_(True))
            .order_by(VoiceTaskVariant.position)
        )
    ).all()

    last_uploaded = await db.execute(
        select(VoiceTaskVariant.task, VoiceTaskVariant.position)
        .join(VoiceRecording, VoiceRecording.variant_id == VoiceTaskVariant.id)
        .join(VoiceSession, VoiceSession.id == VoiceRecording.session_id)
        .where(VoiceSession.senior_id == senior_id, VoiceRecording.uploaded_at.is_not(None))
        .order_by(VoiceRecording.uploaded_at.desc())
    )
    last_position: dict[VoiceTask, int] = {}
    for task, position in last_uploaded:
        last_position.setdefault(task, position)

    chosen = []
    for task in VoiceTask:
        candidates = [variant for variant in variants if variant.task == task]
        if not candidates:
            continue

        after = last_position.get(task, 0)
        chosen.append(next((v for v in candidates if v.position > after), candidates[0]))

    return chosen


async def _get_open_session(db: AsyncSession, senior_id: UUID) -> VoiceSession | None:
    return await db.scalar(
        _session_query().where(
            VoiceSession.senior_id == senior_id,
            VoiceSession.status.in_(OPEN_SESSION_STATUSES),
        )
    )


async def _get_session(db: AsyncSession, senior_id: UUID, session_id: UUID) -> VoiceSession | None:
    """The senior's own session; another senior's one is treated as missing."""
    return await db.scalar(
        _session_query().where(VoiceSession.id == session_id, VoiceSession.senior_id == senior_id)
    )


def _session_query():
    return select(VoiceSession).options(
        selectinload(VoiceSession.recordings).selectinload(VoiceRecording.variant)
    )


def to_session_response(session: VoiceSession) -> VoiceSessionResponse:
    task_order = list(VoiceTask)
    recordings = sorted(session.recordings, key=lambda r: task_order.index(r.variant.task))

    return VoiceSessionResponse(
        id=session.id,
        status=session.status,
        created_at=session.created_at,
        completed_at=session.completed_at,
        recordings=[VoiceRecordingResponse.model_validate(recording) for recording in recordings],
    )
