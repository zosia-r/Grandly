from datetime import date, datetime, timedelta, timezone
from uuid import UUID
from zoneinfo import ZoneInfo

from fastapi import HTTPException, status
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.models.wake_up import WakeUp
from app.schemas.wake_up import WakeUpCreate
from app.services.senior_service import get_accessible_senior

# Enough for a month view of a calendar with the neighbouring weeks, as for occurrences
MAX_DAYS = 93


async def check_in(
    db: AsyncSession,
    senior: Senior,
    data: WakeUpCreate,
) -> tuple[WakeUp, bool]:
    """Save the senior's morning check-in for the day it was made, in the senior's timezone.

    The senior checks in at most once a day: tapping again returns the first check-in.
    Returns the check-in and whether it was created now.
    """
    # woke_up_at comes from the phone's clock, which may be ahead of the server
    now = datetime.now(timezone.utc)
    woke_up_at = min(data.woke_up_at or now, now)
    local_date = woke_up_at.astimezone(ZoneInfo(senior.timezone)).date()

    existing = await _get_wake_up(db, senior.id, local_date)
    if existing is not None:
        return existing, False

    wake_up = WakeUp(senior_id=senior.id, local_date=local_date, woke_up_at=woke_up_at)
    db.add(wake_up)

    try:
        await db.commit()
        await db.refresh(wake_up)
    except IntegrityError:
        # Another tap of the same morning was saved in the meantime
        await db.rollback()
        existing = await _get_wake_up(db, senior.id, local_date)
        if existing is None:
            raise
        return existing, False
    except SQLAlchemyError:
        await db.rollback()
        raise

    return wake_up, True


async def list_wake_ups(
    db: AsyncSession,
    senior_id: UUID,
    principal: Caregiver | Senior,
    date_from: date,
    date_to: date,
) -> list[WakeUp]:
    """The senior's check-ins on days in [date_from, date_to] (both inclusive), oldest first.

    For the senior's caregiver and the senior's own phone; anyone else gets 404.
    """
    if date_to < date_from:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail="to must not be before from",
        )

    if date_to - date_from >= timedelta(days=MAX_DAYS):
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail=f"The range can be at most {MAX_DAYS} days",
        )

    senior = await get_accessible_senior(db, senior_id, principal)

    result = await db.scalars(
        select(WakeUp)
        .where(
            WakeUp.senior_id == senior.id,
            WakeUp.local_date.between(date_from, date_to),
        )
        .order_by(WakeUp.local_date)
    )
    return list(result.all())


async def _get_wake_up(db: AsyncSession, senior_id: UUID, local_date: date) -> WakeUp | None:
    return await db.scalar(
        select(WakeUp).where(WakeUp.senior_id == senior_id, WakeUp.local_date == local_date)
    )
