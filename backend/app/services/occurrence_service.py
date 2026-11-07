from collections.abc import Awaitable, Callable
from datetime import datetime, timedelta, timezone
from uuid import UUID
from zoneinfo import ZoneInfo

from fastapi import HTTPException, status
from sqlalchemy import or_, select
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.models.alert import Alert, AlertType
from app.models.caregiver import Caregiver
from app.models.occurrence import Occurrence, OccurrenceStatus
from app.models.reminder import Reminder
from app.models.senior import Senior
from app.models.worker_state import WorkerState
from app.schemas.category import CategoryResponse
from app.schemas.occurrence import OccurrenceComplete, OccurrenceResponse, OccurrenceUpdate
from app.services.occurrence_calculation import calculate_occurrences, is_occurrence_time
from app.services.senior_service import can_access_senior, get_accessible_senior

# Enough for a month view of a calendar with the neighbouring weeks
MAX_RANGE = timedelta(days=93)

# Rows inserted with one statement, well below the limit of query parameters
INSERT_BATCH_SIZE = 1000


def validate_range(range_start: datetime, range_end: datetime) -> None:
    if range_start.tzinfo is None or range_end.tzinfo is None:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail="from and to must include a timezone, e.g. 2026-11-01T00:00:00Z",
        )

    if range_end <= range_start:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail="to must be after from",
        )

    if range_end - range_start > MAX_RANGE:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail=f"The range can be at most {MAX_RANGE.days} days",
        )


async def list_occurrences_for_senior(
    db: AsyncSession,
    senior_id: UUID,
    principal: Caregiver | Senior,
    range_start: datetime,
    range_end: datetime,
) -> list[OccurrenceResponse]:
    """Occurrences scheduled in [range_start, range_end), sorted by time.

    Combines stored rows (the history, also of deleted reminders and of the versions an
    edited reminder had before, and instances changed in advance) with times calculated
    from the rules of active reminders. Times the worker has already stored are not
    calculated again, so the past stays as it was.
    For the senior's caregiver and the senior's own phone; anyone else gets 404.
    """
    validate_range(range_start, range_end)
    senior = await get_accessible_senior(db, senior_id, principal)
    tz = ZoneInfo(senior.timezone)

    reminders = (
        await db.scalars(
            select(Reminder)
            .where(Reminder.senior_id == senior_id)
            .options(selectinload(Reminder.category))
        )
    ).all()
    reminders_by_id = {reminder.id: reminder for reminder in reminders}
    new_versions = {reminder.replaced_by_id for reminder in reminders if reminder.replaced_by_id}

    # Also rows whose original time is in the range: an instance moved out of the
    # range must not be calculated again from the rule
    stored = (
        await db.scalars(
            select(Occurrence).where(
                Occurrence.reminder_id.in_(reminders_by_id.keys()),
                or_(
                    Occurrence.scheduled_at.between(range_start, range_end),
                    Occurrence.original_scheduled_at.between(range_start, range_end),
                ),
            )
        )
    ).all()
    stored_keys = {(row.reminder_id, row.original_scheduled_at) for row in stored}

    items = [
        _to_response(reminders_by_id[row.reminder_id], row, row.original_scheduled_at)
        for row in stored
        if range_start <= row.scheduled_at < range_end
    ]

    saved_until = await get_saved_until(db)

    for reminder in reminders:
        if not reminder.is_active:
            continue

        calculate_from = max(range_start, saved_until) if saved_until else range_start
        if reminder.id in new_versions:
            # Earlier times belong to the version before the edit
            calculate_from = max(calculate_from, reminder.created_at)

        if calculate_from >= range_end:
            continue

        for time in calculate_occurrences(
            reminder.starts_at_local, reminder.rrule, tz, calculate_from, range_end
        ):
            if (reminder.id, time) not in stored_keys:
                items.append(_to_response(reminder, None, time))

    items.sort(key=lambda item: (item.scheduled_at, item.title))
    return items


async def complete_occurrence(
    db: AsyncSession,
    reminder_id: UUID,
    senior: Senior,
    data: OccurrenceComplete,
) -> OccurrenceResponse:
    """Mark one occurrence of the senior's own reminder as done.

    The row is created on the first action. Confirming an occurrence that was already
    marked MISSED makes it DONE and lets the caregiver know with a LATE_COMPLETION alert.
    """
    reminder = await _get_active_reminder(db, reminder_id, senior)

    # completed_at comes from the phone's clock, which may be ahead of the server
    now = datetime.now(timezone.utc)
    completed_at = min(data.completed_at or now, now)

    row = await _get_or_create_row(db, reminder, data.original_scheduled_at)

    if row.status == OccurrenceStatus.DONE:
        # Repeated confirmation, e.g. the phone retried after a lost response
        return _to_response(reminder, row, row.original_scheduled_at)

    if row.status in (OccurrenceStatus.SKIPPED, OccurrenceStatus.CANCELLED):
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail=f"Occurrence is {row.status.value.lower()} and cannot be completed",
        )

    was_missed = row.status == OccurrenceStatus.MISSED
    row.status = OccurrenceStatus.DONE
    row.completed_at = completed_at

    async def add_late_completion_alert() -> None:
        # The alert needs the row's id
        await db.flush()
        db.add(
            Alert(
                senior_id=reminder.senior_id,
                occurrence_id=row.id,
                type=AlertType.LATE_COMPLETION,
            )
        )

    await _save(db, row, before_commit=add_late_completion_alert if was_missed else None)
    return _to_response(reminder, row, row.original_scheduled_at)


async def update_occurrence(
    db: AsyncSession,
    reminder_id: UUID,
    caregiver: Caregiver,
    data: OccurrenceUpdate,
) -> OccurrenceResponse:
    """The caregiver changes one occurrence: its status, its time, or both.

    The row is created on the first change. A done occurrence cannot be moved without
    changing its status too. Marking it DONE creates no alert: the caregiver already knows.
    """
    reminder = await _get_active_reminder(db, reminder_id, caregiver)
    row = await _get_or_create_row(db, reminder, data.original_scheduled_at)

    new_status = data.status or row.status
    if data.scheduled_at is not None and new_status == OccurrenceStatus.DONE:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="A done occurrence cannot be moved",
        )

    if data.status == OccurrenceStatus.DONE:
        now = datetime.now(timezone.utc)
        if data.completed_at is not None:
            row.completed_at = min(data.completed_at, now)
        elif row.status != OccurrenceStatus.DONE:
            row.completed_at = now
    elif data.status is not None:
        row.completed_at = None

    if data.status is not None:
        row.status = data.status

    if data.scheduled_at is not None:
        row.scheduled_at = data.scheduled_at

    await _save(db, row)
    return _to_response(reminder, row, row.original_scheduled_at)


async def get_saved_until(db: AsyncSession) -> datetime | None:
    """Up to when the worker has stored every occurrence; None before its first run."""
    return await db.scalar(select(WorkerState.occurrences_saved_until))


async def store_due_occurrences(
    db: AsyncSession,
    reminder: Reminder,
    tz: ZoneInfo,
    saved_until: datetime | None,
    until: datetime,
) -> int:
    """Store the reminder's occurrences before `until` that the worker has not stored yet,
    as PENDING rows. Returns the number of new rows.

    Times before the reminder was created were never real tasks, so they are skipped.
    Rows that already exist (confirmed or moved in advance) are left as they are.
    Does not commit.
    """
    start = max(saved_until, reminder.created_at) if saved_until else reminder.created_at
    rows = [
        {"reminder_id": reminder.id, "original_scheduled_at": time, "scheduled_at": time}
        for time in calculate_occurrences(reminder.starts_at_local, reminder.rrule, tz, start, until)
    ]

    created = 0
    for batch_start in range(0, len(rows), INSERT_BATCH_SIZE):
        result = await db.execute(
            insert(Occurrence)
            .values(rows[batch_start:batch_start + INSERT_BATCH_SIZE])
            .on_conflict_do_nothing(index_elements=["reminder_id", "original_scheduled_at"])
        )
        created += result.rowcount

    return created


async def _get_active_reminder(
    db: AsyncSession,
    reminder_id: UUID,
    principal: Caregiver | Senior,
) -> Reminder:
    """The caller's reminder with its category; a deleted one gets 409.

    A reminder replaced by an edit still accepts changes of its stored occurrences, e.g.
    a confirmation sent by a phone that has not loaded the new version yet.
    """
    reminder = await _get_accessible_reminder_with_category(db, reminder_id, principal)

    if not reminder.is_active and reminder.replaced_by_id is None:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Reminder is deleted",
        )

    return reminder


async def _get_or_create_row(
    db: AsyncSession,
    reminder: Reminder,
    original_scheduled_at: datetime,
) -> Occurrence:
    """The stored row of the occurrence, or a new PENDING one if the rule produces this time.

    A time the rule does not produce gets 404, as does a time without a row of a replaced
    reminder: all its occurrences were stored when it was replaced, later ones are the new
    version's.
    """
    row = await db.scalar(
        select(Occurrence).where(
            Occurrence.reminder_id == reminder.id,
            Occurrence.original_scheduled_at == original_scheduled_at,
        )
    )

    if row is not None:
        return row

    timezone_name = await db.scalar(select(Senior.timezone).where(Senior.id == reminder.senior_id))

    if not reminder.is_active or not is_occurrence_time(
        reminder.starts_at_local,
        reminder.rrule,
        ZoneInfo(timezone_name),
        original_scheduled_at,
    ):
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="The reminder has no occurrence at this time",
        )

    row = Occurrence(
        reminder_id=reminder.id,
        original_scheduled_at=original_scheduled_at,
        scheduled_at=original_scheduled_at,
    )
    db.add(row)
    return row


async def _save(
    db: AsyncSession,
    row: Occurrence,
    before_commit: Callable[[], Awaitable[None]] | None = None,
) -> None:
    try:
        if before_commit is not None:
            await before_commit()

        await db.commit()
        await db.refresh(row)
    except IntegrityError:
        # Another request created the same occurrence in the meantime
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Occurrence was changed at the same time, try again",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise


async def _get_accessible_reminder_with_category(
    db: AsyncSession,
    reminder_id: UUID,
    principal: Caregiver | Senior,
) -> Reminder:
    """The reminder with its category; anyone without access gets the same 404 as for a missing one."""
    reminder = await db.scalar(
        select(Reminder)
        .where(Reminder.id == reminder_id)
        .options(selectinload(Reminder.category))
    )

    if reminder is None or not await can_access_senior(db, reminder.senior_id, principal):
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Reminder not found",
        )

    return reminder


def _to_response(
    reminder: Reminder,
    row: Occurrence | None,
    original_scheduled_at: datetime,
) -> OccurrenceResponse:
    return OccurrenceResponse(
        id=row.id if row else None,
        reminder_id=reminder.id,
        original_scheduled_at=original_scheduled_at,
        scheduled_at=row.scheduled_at if row else original_scheduled_at,
        status=row.status if row else OccurrenceStatus.PENDING,
        completed_at=row.completed_at if row else None,
        title=reminder.title,
        description=reminder.description,
        category=CategoryResponse.model_validate(reminder.category),
    )
