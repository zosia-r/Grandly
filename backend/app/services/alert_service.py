from datetime import datetime, timedelta, timezone
from math import ceil
from uuid import UUID

from fastapi import HTTPException, status
from sqlalchemy import func, select, update
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.models.alert import Alert, AlertType
from app.models.occurrence import Occurrence
from app.models.senior import Senior
from app.schemas.alert import AlertOccurrence, AlertResponse, AlertSenior
from app.services.senior_service import get_own_senior

# Pressing SOS again within this time returns the unread alert instead of a new one
SOS_REPEAT_WINDOW = timedelta(minutes=5)


async def create_sos_alert(
    db: AsyncSession,
    senior: Senior,
) -> tuple[AlertResponse, bool]:
    """Raise an SOS alert for the senior's caregiver.

    A frightened senior may press the button many times, so an unread SOS from the last
    few minutes is returned instead of creating another one. Returns the alert and
    whether it was created now.
    """
    now = datetime.now(timezone.utc)

    recent = await db.scalar(
        select(Alert)
        .where(
            Alert.senior_id == senior.id,
            Alert.type == AlertType.SOS,
            Alert.read_at.is_(None),
            Alert.created_at >= now - SOS_REPEAT_WINDOW,
        )
        .order_by(Alert.created_at.desc())
        .limit(1)
        .options(selectinload(Alert.senior), selectinload(Alert.occurrence))
    )

    if recent is not None:
        return to_alert_response(recent), False

    alert = Alert(senior=senior, occurrence=None, type=AlertType.SOS)
    db.add(alert)

    try:
        await db.commit()
        # Only the column filled in by the database, the relationships are already set
        await db.refresh(alert, ["created_at"])
    except SQLAlchemyError:
        await db.rollback()
        raise

    return to_alert_response(alert), True


async def list_alerts(
    db: AsyncSession,
    caregiver_id: UUID,
    senior_id: UUID | None = None,
    unread_only: bool = False,
    page: int = 1,
    limit: int = 20,
) -> dict:
    """A page of alerts about the caregiver's seniors, newest first."""
    seniors = await _own_senior_ids(db, caregiver_id, senior_id)
    query = select(Alert).where(Alert.senior_id.in_(seniors))

    unread_count = await db.scalar(
        select(func.count()).select_from(query.where(Alert.read_at.is_(None)).subquery())
    )

    if unread_only:
        query = query.where(Alert.read_at.is_(None))

    total = await db.scalar(select(func.count()).select_from(query.subquery()))

    alerts = await db.scalars(
        query
        .options(
            selectinload(Alert.senior),
            selectinload(Alert.occurrence).selectinload(Occurrence.reminder),
        )
        .order_by(Alert.created_at.desc(), Alert.id)
        .limit(limit)
        .offset((page - 1) * limit)
    )

    return {
        "items": [to_alert_response(alert) for alert in alerts],
        "total": total,
        "page": page,
        "limit": limit,
        "total_pages": ceil(total / limit) if total > 0 else 0,
        "unread_count": unread_count,
    }


async def mark_alert_read(
    db: AsyncSession,
    alert_id: UUID,
    caregiver_id: UUID,
) -> AlertResponse:
    """Mark one alert as read; reading it again keeps the first read time.

    An alert about someone else's senior gets the same 404 as a missing one.
    """
    alert = await db.scalar(
        select(Alert)
        .join(Senior, Senior.id == Alert.senior_id)
        .where(Alert.id == alert_id, Senior.caregiver_id == caregiver_id)
        .options(
            selectinload(Alert.senior),
            selectinload(Alert.occurrence).selectinload(Occurrence.reminder),
        )
    )

    if alert is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Alert not found",
        )

    if alert.read_at is None:
        alert.read_at = datetime.now(timezone.utc)

        try:
            await db.commit()
        except SQLAlchemyError:
            await db.rollback()
            raise

    return to_alert_response(alert)


async def mark_all_alerts_read(
    db: AsyncSession,
    caregiver_id: UUID,
    senior_id: UUID | None = None,
) -> None:
    """Mark every unread alert of the caregiver's seniors (or of one senior) as read."""
    seniors = await _own_senior_ids(db, caregiver_id, senior_id)

    try:
        await db.execute(
            update(Alert)
            .where(Alert.senior_id.in_(seniors), Alert.read_at.is_(None))
            .values(read_at=datetime.now(timezone.utc))
        )
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        raise


async def _own_senior_ids(
    db: AsyncSession,
    caregiver_id: UUID,
    senior_id: UUID | None,
):
    """Subquery of the seniors whose alerts the caregiver asked for.

    A senior_id of someone else's senior gets 404, like a missing one.
    """
    if senior_id is not None:
        await get_own_senior(db, senior_id, caregiver_id)
        return select(Senior.id).where(Senior.id == senior_id)

    return select(Senior.id).where(Senior.caregiver_id == caregiver_id)


def to_alert_response(alert: Alert) -> AlertResponse:
    occurrence = alert.occurrence

    return AlertResponse(
        id=alert.id,
        type=alert.type,
        created_at=alert.created_at,
        read_at=alert.read_at,
        senior=AlertSenior.model_validate(alert.senior),
        occurrence=AlertOccurrence(
            id=occurrence.id,
            reminder_id=occurrence.reminder_id,
            title=occurrence.reminder.title,
            scheduled_at=occurrence.scheduled_at,
            status=occurrence.status,
            completed_at=occurrence.completed_at,
        ) if occurrence else None,
    )
