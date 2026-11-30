from datetime import date, datetime
from uuid import UUID

from fastapi import APIRouter, Depends, File, Header, Query, Response, UploadFile, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import (
    get_current_caregiver,
    get_principal,
    get_principal_for_irreversible_action,
)
from app.db.session import get_db
from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.schemas.occurrence import OccurrenceResponse
from app.schemas.pairing import PairingCodeResponse
from app.schemas.reminder import ReminderPage
from app.schemas.senior import (
    SeniorCreate,
    SeniorPage,
    SeniorResponse,
    SeniorUpdate,
)
from app.schemas.voice import VoiceReportResponse
from app.schemas.wake_up import WakeUpResponse
from app.services.occurrence_service import list_occurrences_for_senior
from app.services.pairing_service import create_pairing_code
from app.services.photo_service import photo_response, remove_photo, set_photo
from app.services.photo_storage import PhotoOwner
from app.services.reminder_service import list_reminders_for_senior
from app.services.senior_service import (
    create_senior,
    delete_senior,
    get_accessible_senior,
    get_own_senior,
    list_seniors,
    update_senior,
)
from app.services.voice_report import get_voice_report
from app.services.wake_up_service import list_wake_ups

router = APIRouter(
    prefix="/seniors",
    tags=["Seniors"],
)


@router.post(
    "/",
    response_model=SeniorResponse,
    status_code=status.HTTP_201_CREATED,
)
async def create_senior_endpoint(
    data: SeniorCreate,
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> SeniorResponse:
    """Add a senior to the logged-in caregiver."""
    return await create_senior(db, caregiver.id, data)


@router.post(
    "/{senior_id}/pairing-code",
    response_model=PairingCodeResponse,
    status_code=status.HTTP_201_CREATED,
)
async def create_pairing_code_endpoint(
    senior_id: UUID,
    response: Response,
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> PairingCodeResponse:
    """Create a one-time code (valid for 10 minutes) that signs in the senior's phone.

    Only for the caregiver's own senior, someone else's id gets 404. A new code replaces
    the previous one.
    """
    code, expires_at = await create_pairing_code(db, senior_id, caregiver.id)

    # The code works as a password until it expires, so it must not be cached
    response.headers["Cache-Control"] = "no-store"

    return PairingCodeResponse(code=code, expires_at=expires_at)


@router.get("/", response_model=SeniorPage)
async def list_seniors_endpoint(
    page: int = Query(default=1, ge=1),
    limit: int = Query(default=20, ge=1, le=100),
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> SeniorPage:
    """The logged-in caregiver's seniors; the caregiver comes from the token, not a parameter."""
    return await list_seniors(
        db,
        caregiver.id,
        page=page,
        limit=limit,
    )


@router.get("/{senior_id}/reminders", response_model=ReminderPage)
async def list_senior_reminders_endpoint(
    senior_id: UUID,
    page: int = Query(default=1, ge=1),
    limit: int = Query(default=20, ge=1, le=100),
    include_inactive: bool = Query(default=False),
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> ReminderPage:
    """For the senior's caregiver and the senior's own phone; anyone else gets 404."""
    return await list_reminders_for_senior(
        db,
        senior_id,
        principal,
        page=page,
        limit=limit,
        include_inactive=include_inactive,
    )


@router.get("/{senior_id}/occurrences", response_model=list[OccurrenceResponse])
async def list_senior_occurrences_endpoint(
    senior_id: UUID,
    range_start: datetime = Query(alias="from", description="Inclusive, with timezone"),
    range_end: datetime = Query(alias="to", description="Exclusive, with timezone"),
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> list[OccurrenceResponse]:
    """Reminder instances of the senior in a time range, for calendars and the phone.

    For the senior's caregiver and the senior's own phone; anyone else gets 404.
    """
    return await list_occurrences_for_senior(db, senior_id, principal, range_start, range_end)


@router.get("/{senior_id}/wake-ups", response_model=list[WakeUpResponse])
async def list_senior_wake_ups_endpoint(
    senior_id: UUID,
    date_from: date = Query(alias="from", description="First day, inclusive, in the senior's timezone"),
    date_to: date = Query(alias="to", description="Last day, inclusive, in the senior's timezone"),
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> list[WakeUpResponse]:
    """The senior's morning check-ins, oldest first; a day without a check-in is missing.

    At most 93 days at once. For the senior's caregiver and the senior's own phone;
    anyone else gets 404.
    """
    return await list_wake_ups(db, senior_id, principal, date_from, date_to)


@router.get("/{senior_id}/voice/report", response_model=VoiceReportResponse)
async def get_senior_voice_report_endpoint(
    senior_id: UUID,
    date_from: date | None = Query(None, alias="from", description="First day, inclusive, in the senior's timezone"),
    date_to: date | None = Query(None, alias="to", description="Last day, inclusive, in the senior's timezone"),
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> VoiceReportResponse:
    """Results of the senior's voice exercises, oldest first: the overall fitness index (the main
    indicator) and the indicators of every task, each compared with the senior's personal norm.

    The norm comes from all the senior's sessions; from / to only choose which are listed.
    Only for the senior's caregiver; anyone else gets 404.
    """
    return await get_voice_report(db, senior_id, caregiver, date_from, date_to)


@router.put("/{senior_id}/photo", response_model=SeniorResponse)
async def set_senior_photo_endpoint(
    senior_id: UUID,
    file: UploadFile = File(...),
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> SeniorResponse:
    """Set the senior's photo (multipart, field `file`): JPEG, PNG or WebP, at most 10 MB.

    Stored as a 256x256 WebP cropped to the centre, without the original's metadata.
    Only for the senior's caregiver; anyone else gets 404. 422 for a file that is not
    such an image, 503 when the storage is unavailable.
    """
    senior = await get_own_senior(db, senior_id, caregiver.id)
    await set_photo(db, PhotoOwner.SENIOR, senior, file)
    return senior


@router.delete("/{senior_id}/photo", status_code=status.HTTP_204_NO_CONTENT)
async def delete_senior_photo_endpoint(
    senior_id: UUID,
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """Remove the senior's photo; 204 also when there is none. Only for the senior's caregiver."""
    senior = await get_own_senior(db, senior_id, caregiver.id)
    await remove_photo(db, PhotoOwner.SENIOR, senior)
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.get(
    "/{senior_id}/photo",
    response_class=Response,
    responses={200: {"content": {"image/webp": {}}, "description": "The photo"}},
)
async def get_senior_photo_endpoint(
    senior_id: UUID,
    if_none_match: str | None = Header(default=None),
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """The senior's photo as image/webp, for the senior's caregiver and the senior's own phone.

    404 when there is none (photo_updated_at is null). With the ETag in If-None-Match,
    304 while the photo has not changed.
    """
    senior = await get_accessible_senior(db, senior_id, principal)
    return await photo_response(PhotoOwner.SENIOR, senior, if_none_match)


@router.get("/{senior_id}", response_model=SeniorResponse)
async def get_senior_endpoint(
    senior_id: UUID,
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> SeniorResponse:
    """For the senior's caregiver and for the senior's own phone; anyone else gets 404."""
    return await get_accessible_senior(db, senior_id, principal)


@router.patch(
    "/{senior_id}",
    response_model=SeniorResponse,
)
async def update_senior_endpoint(
    senior_id: UUID,
    data: SeniorUpdate,
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> SeniorResponse:
    """Edit a senior: its caregiver may change everything, the senior's own phone only
    the names and the timezone (other fields get 403). Anyone else gets 404.
    """
    return await update_senior(db, senior_id, principal, data)


@router.delete(
    "/{senior_id}",
    status_code=status.HTTP_204_NO_CONTENT,
)
async def delete_senior_endpoint(
    senior_id: UUID,
    principal: Caregiver | Senior = Depends(get_principal_for_irreversible_action),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """Delete a senior with all their data and sign out their phone.

    Allowed for the senior's caregiver (needs a sign-in from the last few minutes) and for
    the senior's own phone. Anyone else gets 404.
    """
    await delete_senior(db, senior_id, principal)
    return Response(status_code=status.HTTP_204_NO_CONTENT)
