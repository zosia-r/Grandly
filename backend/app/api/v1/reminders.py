from uuid import UUID

from fastapi import APIRouter, Depends, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import get_current_caregiver, get_current_senior, get_principal
from app.db.session import get_db
from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.schemas.occurrence import OccurrenceComplete, OccurrenceResponse, OccurrenceUpdate
from app.schemas.reminder import (
    ReminderCreate,
    ReminderResponse,
    ReminderUpdate,
)
from app.services.occurrence_service import complete_occurrence, update_occurrence
from app.services.reminder_service import (
    create_reminder,
    delete_reminder,
    get_accessible_reminder,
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
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> ReminderResponse:
    """Add a reminder: by the senior's caregiver or the senior's own phone. Anyone else gets 404."""
    return await create_reminder(db, principal, data)


@router.get("/{reminder_id}", response_model=ReminderResponse)
async def get_reminder_endpoint(
    reminder_id: UUID,
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> ReminderResponse:
    """For the senior's caregiver and the senior's own phone; anyone else gets 404."""
    return await get_accessible_reminder(db, reminder_id, principal)


@router.patch(
    "/{reminder_id}",
    response_model=ReminderResponse,
)
async def update_reminder_endpoint(
    reminder_id: UUID,
    data: ReminderUpdate,
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> ReminderResponse:
    """Change a reminder. If it already has occurrences in the past, the response is a new
    reminder with a **new id** that holds the changes, and the old one keeps the history
    unchanged. An old id still leads to the newest version in GET, PATCH and DELETE.

    For the senior's caregiver and the senior's own phone; anyone else gets 404.
    """
    return await update_reminder(db, reminder_id, principal, data)


@router.delete(
    "/{reminder_id}",
    status_code=status.HTTP_204_NO_CONTENT,
)
async def delete_reminder_endpoint(
    reminder_id: UUID,
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """For the senior's caregiver and the senior's own phone; anyone else gets 404."""
    await delete_reminder(db, reminder_id, principal)
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.post(
    "/{reminder_id}/occurrences/complete",
    response_model=OccurrenceResponse,
)
async def complete_occurrence_endpoint(
    reminder_id: UUID,
    data: OccurrenceComplete,
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> OccurrenceResponse:
    """The senior confirms one occurrence ("Done" on the phone); only the senior's own phone."""
    return await complete_occurrence(db, reminder_id, senior, data)


@router.patch(
    "/{reminder_id}/occurrences",
    response_model=OccurrenceResponse,
)
async def update_occurrence_endpoint(
    reminder_id: UUID,
    data: OccurrenceUpdate,
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> OccurrenceResponse:
    """The caregiver changes one occurrence, identified by original_scheduled_at.

    - status: SKIPPED, CANCELLED, DONE (completed_at optional, default now), or PENDING to undo
    - scheduled_at: moves only this occurrence; can be sent together with status

    Only for the senior's caregiver; anyone else gets 404.
    """
    return await update_occurrence(db, reminder_id, caregiver, data)
