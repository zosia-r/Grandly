from datetime import datetime, timedelta
from uuid import UUID
from zoneinfo import ZoneInfo

from fastapi import HTTPException, status
from sqlalchemy import or_, select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.models.occurrence import Occurrence, OccurrenceStatus
from app.models.reminder import Reminder
from app.schemas.category import CategoryResponse
from app.schemas.occurrence import OccurrenceResponse
from app.services.occurrence_calculation import calculate_occurrences
from app.services.senior_service import get_senior_or_404

# Enough for a month view of a calendar with the neighbouring weeks
MAX_RANGE = timedelta(days=93)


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
    range_start: datetime,
    range_end: datetime,
) -> list[OccurrenceResponse]:
    """Occurrences scheduled in [range_start, range_end), sorted by time.

    Combines times calculated from the rules of active reminders with stored rows
    (statuses, moved and cancelled instances, history of deleted reminders).
    """
    validate_range(range_start, range_end)
    senior = await get_senior_or_404(db, senior_id)
    tz = ZoneInfo(senior.timezone)

    reminders = (
        await db.scalars(
            select(Reminder)
            .where(Reminder.senior_id == senior_id)
            .options(selectinload(Reminder.category))
        )
    ).all()
    reminders_by_id = {reminder.id: reminder for reminder in reminders}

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

    for reminder in reminders:
        if not reminder.is_active:
            continue

        for time in calculate_occurrences(
            reminder.starts_at_local, reminder.rrule, tz, range_start, range_end
        ):
            if (reminder.id, time) not in stored_keys:
                items.append(_to_response(reminder, None, time))

    items.sort(key=lambda item: (item.scheduled_at, item.title))
    return items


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
