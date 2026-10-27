from datetime import datetime, timezone
from math import ceil
from uuid import UUID

from fastapi import HTTPException, status
from sqlalchemy import delete, func, select
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.caregiver import Caregiver
from app.models.category import Category
from app.models.occurrence import Occurrence, OccurrenceStatus
from app.models.reminder import Reminder
from app.models.senior import Senior
from app.schemas.reminder import ReminderCreate, ReminderUpdate
from app.services.recurrence import validate_rrule
from app.services.senior_service import can_access_senior, get_accessible_senior

# Fields that can be cleared with null in PATCH
NULLABLE_FIELDS = {"description", "rrule"}

# Changing these makes the already planned occurrences outdated
SCHEDULE_FIELDS = {"starts_at_local", "rrule"}


async def get_accessible_reminder(
    db: AsyncSession,
    reminder_id: UUID,
    principal: Caregiver | Senior,
) -> Reminder:
    """Return the reminder if the caller may use it: the senior's caregiver or the senior's own phone.

    Anyone else gets the same 404 as for a missing reminder.
    """
    reminder = await db.scalar(
        select(Reminder).where(Reminder.id == reminder_id)
    )

    if reminder is None or not await can_access_senior(db, reminder.senior_id, principal):
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Reminder not found",
        )

    return reminder


async def ensure_category_exists(
    db: AsyncSession,
    category_id: UUID,
) -> None:
    result = await db.execute(
        select(Category.id).where(Category.id == category_id)
    )

    if result.scalar_one_or_none() is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Category not found",
        )


async def list_reminders_for_senior(
    db: AsyncSession,
    senior_id: UUID,
    principal: Caregiver | Senior,
    page: int = 1,
    limit: int = 20,
    include_inactive: bool = False,
) -> dict:
    await get_accessible_senior(db, senior_id, principal)

    query = select(Reminder).where(Reminder.senior_id == senior_id)

    if not include_inactive:
        query = query.where(Reminder.is_active.is_(True))

    count_result = await db.execute(
        select(func.count()).select_from(query.subquery())
    )
    total = count_result.scalar_one()

    result = await db.execute(
        query
        .order_by(
            Reminder.starts_at_local,
            Reminder.title,
            Reminder.id,
        )
        .limit(limit)
        .offset((page - 1) * limit)
    )

    return {
        "items": list(result.scalars().all()),
        "total": total,
        "page": page,
        "limit": limit,
        "total_pages": ceil(total / limit) if total else 0,
    }


async def create_reminder(
    db: AsyncSession,
    principal: Caregiver | Senior,
    data: ReminderCreate,
) -> Reminder:
    """Add a reminder for the caller's senior: by its caregiver or the senior's own phone."""
    await get_accessible_senior(db, data.senior_id, principal)
    await ensure_category_exists(db, data.category_id)

    reminder = Reminder(**data.model_dump())
    db.add(reminder)

    try:
        await db.commit()
        await db.refresh(reminder)
    except IntegrityError:
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not create reminder due to a data conflict",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise

    return reminder


async def update_reminder(
    db: AsyncSession,
    reminder_id: UUID,
    principal: Caregiver | Senior,
    data: ReminderUpdate,
) -> Reminder:
    reminder = await get_accessible_reminder(db, reminder_id, principal)

    if not reminder.is_active:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Deleted reminder cannot be changed",
        )

    changes = data.model_dump(exclude_unset=True)

    if not changes:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail="At least one field must be provided",
        )

    for field, value in changes.items():
        if value is None and field not in NULLABLE_FIELDS:
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
                detail=f"{field} cannot be null",
            )

    if "category_id" in changes:
        await ensure_category_exists(db, changes["category_id"])

    schedule_changed = bool(SCHEDULE_FIELDS & changes.keys())

    if schedule_changed:
        # Validate the rule against the start time it will be used with
        starts_at_local = changes.get("starts_at_local", reminder.starts_at_local)
        rule = changes.get("rrule", reminder.rrule)

        if rule is not None:
            try:
                changes["rrule"] = validate_rrule(rule, starts_at_local)
            except ValueError as error:
                raise HTTPException(
                    status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
                    detail=str(error),
                ) from None

    for field, value in changes.items():
        setattr(reminder, field, value)

    if schedule_changed:
        # Past, completed and manually moved occurrences stay,
        # future ones will be created again from the new rule
        await delete_future_pending_occurrences(db, reminder.id, keep_moved=True)

    try:
        await db.commit()
        await db.refresh(reminder)
    except IntegrityError:
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not update reminder due to a data conflict",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise

    return reminder


async def delete_reminder(
    db: AsyncSession,
    reminder_id: UUID,
    principal: Caregiver | Senior,
) -> None:
    """Soft delete: the reminder stops producing occurrences, its history stays."""
    reminder = await get_accessible_reminder(db, reminder_id, principal)

    if not reminder.is_active:
        return

    reminder.is_active = False
    await delete_future_pending_occurrences(db, reminder.id, keep_moved=False)

    try:
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        raise


async def delete_future_pending_occurrences(
    db: AsyncSession,
    reminder_id: UUID,
    keep_moved: bool,
) -> None:
    query = delete(Occurrence).where(
        Occurrence.reminder_id == reminder_id,
        Occurrence.status == OccurrenceStatus.PENDING,
        Occurrence.scheduled_at > datetime.now(timezone.utc),
    )

    if keep_moved:
        query = query.where(Occurrence.scheduled_at == Occurrence.original_scheduled_at)

    await db.execute(query)
