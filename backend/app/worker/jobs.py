"""Jobs of the background worker, run one after another every minute.

Each job takes the current time as `now`, so tests can run it for any moment, and can be
run again for the same moment: it only does what is still left to do. Each job commits
its own changes and returns how many things it changed.
"""

from datetime import datetime, time, timedelta
from zoneinfo import ZoneInfo

from sqlalchemy import Interval, func, literal, or_, select, update
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.models.alert import Alert, AlertType
from app.models.category import Category
from app.models.occurrence import Occurrence, OccurrenceStatus
from app.models.reminder import Reminder
from app.models.senior import Senior
from app.models.voice import OPEN_SESSION_STATUSES, VoiceSession, VoiceSessionStatus
from app.models.wake_up import WakeUp
from app.models.worker_state import WorkerState
from app.services.occurrence_calculation import local_to_utc
from app.services.occurrence_service import get_saved_until, store_due_occurrences
from app.services.push_service import PUSH_MAX_AGE, send_alerts
from app.services.voice_service import mark_week_done

# A deadline passed longer ago than this (e.g. the worker was stopped) still makes the
# occurrence MISSED, but the caregiver gets no alert about something that old
ALERT_MAX_DELAY = timedelta(hours=24)

# A voice session the phone has not closed by then is closed by the worker
VOICE_SESSION_MAX_OPEN = timedelta(hours=24)


async def save_due_occurrences(db: AsyncSession, now: datetime) -> int:
    """Store every occurrence of the active reminders whose time has come as a PENDING row,
    continuing where the previous run stopped. Returns the number of new rows.
    """
    saved_until = await get_saved_until(db)
    if saved_until is not None and now <= saved_until:
        return 0

    reminders = (
        await db.execute(
            select(Reminder, Senior.timezone)
            .join(Senior, Senior.id == Reminder.senior_id)
            .where(Reminder.is_active.is_(True))
        )
    ).all()

    created = 0
    for reminder, timezone_name in reminders:
        created += await store_due_occurrences(db, reminder, ZoneInfo(timezone_name), saved_until, now)

    await db.execute(
        insert(WorkerState)
        .values(id=1, occurrences_saved_until=now)
        .on_conflict_do_update(index_elements=["id"], set_={"occurrences_saved_until": now})
    )
    await db.commit()
    return created


async def mark_missed(db: AsyncSession, now: datetime) -> int:
    """Mark PENDING occurrences that need confirmation as MISSED once their grace time is over.

    The category of the occurrence's own reminder decides, so after an edit the history is
    judged by the rules it had. The caregiver gets a MISSED_TASK alert if the category asks
    for it. The deadline counts from scheduled_at, so a moved occurrence is judged by its
    new time. Occurrences of deleted reminders are left alone. Returns the number marked.
    """
    grace = func.coalesce(Category.grace_minutes, 0) * literal(timedelta(minutes=1), Interval)
    deadline = Occurrence.scheduled_at + grace

    missed = (
        await db.execute(
            update(Occurrence)
            .where(
                Occurrence.status == OccurrenceStatus.PENDING,
                Occurrence.reminder_id == Reminder.id,
                or_(Reminder.is_active.is_(True), Reminder.replaced_by_id.is_not(None)),
                Reminder.category_id == Category.id,
                Category.requires_confirmation.is_(True),
                deadline <= now,
            )
            .values(status=OccurrenceStatus.MISSED)
            .returning(Occurrence.id, Reminder.senior_id, Category.notify_caregiver_on_miss, deadline)
            .execution_options(synchronize_session=False)
        )
    ).all()

    for occurrence_id, senior_id, notify_caregiver, missed_at in missed:
        if notify_caregiver and now - missed_at <= ALERT_MAX_DELAY:
            db.add(
                Alert(
                    senior_id=senior_id,
                    occurrence_id=occurrence_id,
                    type=AlertType.MISSED_TASK,
                    created_at=now,
                )
            )

    await db.commit()
    return len(missed)


async def alert_missing_wake_ups(db: AsyncSession, now: datetime) -> int:
    """Raise a NO_WAKE_UP alert for every paired senior who has not checked in by their
    wake_up_alert_time today, in the senior's timezone. At most one alert a day.
    Returns the number of alerts raised.
    """
    seniors = await db.scalars(
        select(Senior).where(
            Senior.wake_up_alert_time.is_not(None),
            # Without a paired phone the senior has no way to check in
            Senior.paired_at.is_not(None),
        )
    )

    raised = 0
    for senior in seniors:
        tz = ZoneInfo(senior.timezone)
        local_now = now.astimezone(tz)
        if local_now.time() < senior.wake_up_alert_time:
            continue

        today = local_now.date()
        checked_in = await db.scalar(
            select(WakeUp.id).where(WakeUp.senior_id == senior.id, WakeUp.local_date == today)
        )
        already_alerted = await db.scalar(
            select(Alert.id).where(
                Alert.senior_id == senior.id,
                Alert.type == AlertType.NO_WAKE_UP,
                Alert.created_at >= local_to_utc(datetime.combine(today, time()), tz),
            )
        )

        if checked_in is None and already_alerted is None:
            db.add(Alert(senior_id=senior.id, type=AlertType.NO_WAKE_UP, created_at=now))
            raised += 1

    await db.commit()
    return raised


async def close_abandoned_voice_sessions(db: AsyncSession, now: datetime) -> int:
    """Close voice sessions the phone has not closed within a day: with an uploaded
    recording they go to the voice-worker's queue (and the week counts as done), without
    one they expire. Returns the number closed.
    """
    sessions = (
        await db.execute(
            select(VoiceSession, Senior.timezone)
            .join(Senior, Senior.id == VoiceSession.senior_id)
            .where(
                VoiceSession.status.in_(OPEN_SESSION_STATUSES),
                VoiceSession.created_at <= now - VOICE_SESSION_MAX_OPEN,
            )
            .options(selectinload(VoiceSession.recordings))
        )
    ).all()

    closed = 0
    for session, timezone_name in sessions:
        uploaded = any(recording.uploaded_at is not None for recording in session.recordings)
        session.status = VoiceSessionStatus.QUEUED if uploaded else VoiceSessionStatus.EXPIRED
        session.completed_at = now
        if uploaded:
            await mark_week_done(db, session.senior_id, timezone_name, session)
        closed += 1

    await db.commit()
    return closed


async def push_alerts(db: AsyncSession, now: datetime) -> int:
    """Push the alerts not sent yet to the caregivers' browsers: the ones raised by the jobs
    above, by the API (LATE_COMPLETION), and an SOS whose immediate push failed.
    Returns the number sent.
    """
    return await send_alerts(
        db,
        now,
        Alert.created_at > now - PUSH_MAX_AGE,
        Alert.created_at <= now,
    )
