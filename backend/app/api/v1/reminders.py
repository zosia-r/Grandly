from uuid import UUID

from fastapi import APIRouter, Depends, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.db.session import get_db
from app.schemas.occurrence import OccurrenceComplete, OccurrenceResponse
from app.schemas.reminder import (
    ReminderCreate,
    ReminderResponse,
    ReminderUpdate,
)
from app.services.occurrence_service import complete_occurrence
from app.services.reminder_service import (
    create_reminder,
    delete_reminder,
    get_reminder_or_404,
    update_reminder,
)

router = APIRouter(
    prefix="/reminders",
    tags=["Reminders"],
)


@router.post(
    "/",
    response_model=ReminderResponse,
    status_code=status.HTTP_201_CREATED,
)
async def create_reminder_endpoint(
    data: ReminderCreate,
    db: AsyncSession = Depends(get_db),
) -> ReminderResponse:
    return await create_reminder(db, data)


@router.get("/{reminder_id}", response_model=ReminderResponse)
async def get_reminder_endpoint(
    reminder_id: UUID,
    db: AsyncSession = Depends(get_db),
) -> ReminderResponse:
    return await get_reminder_or_404(db, reminder_id)


@router.patch(
    "/{reminder_id}",
    response_model=ReminderResponse,
)
async def update_reminder_endpoint(
    reminder_id: UUID,
    data: ReminderUpdate,
    db: AsyncSession = Depends(get_db),
) -> ReminderResponse:
    return await update_reminder(db, reminder_id, data)


@router.delete(
    "/{reminder_id}",
    status_code=status.HTTP_204_NO_CONTENT,
)
async def delete_reminder_endpoint(
    reminder_id: UUID,
    db: AsyncSession = Depends(get_db),
) -> Response:
    await delete_reminder(db, reminder_id)
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.post(
    "/{reminder_id}/occurrences/complete",
    response_model=OccurrenceResponse,
)
async def complete_occurrence_endpoint(
    reminder_id: UUID,
    data: OccurrenceComplete,
    db: AsyncSession = Depends(get_db),
) -> OccurrenceResponse:
    """The senior confirms one occurrence ("Done" on the phone)."""
    return await complete_occurrence(db, reminder_id, data)
