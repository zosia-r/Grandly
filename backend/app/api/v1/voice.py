from uuid import UUID

from fastapi import APIRouter, Depends, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import get_current_senior
from app.db.session import get_db
from app.models.senior import Senior
from app.schemas.voice import (
    VoiceConsentCreate,
    VoiceConsentResponse,
    VoiceConsentStatus,
    VoiceSessionResponse,
)
from app.services.voice_service import (
    complete_session,
    get_consent_status,
    get_open_session,
    grant_consent,
    start_session,
)

router = APIRouter(
    prefix="/voice",
    tags=["Voice"],
)


@router.get("/consent", response_model=VoiceConsentStatus)
async def get_consent_endpoint(
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> VoiceConsentStatus:
    """The senior's consent to the voice exercise: NONE, ACTIVE, EXPIRED (ask again) or
    WITHDRAWN. Only the senior's own phone.
    """
    return await get_consent_status(db, senior)


@router.post(
    "/consent",
    response_model=VoiceConsentResponse,
    status_code=status.HTTP_201_CREATED,
)
async def grant_consent_endpoint(
    data: VoiceConsentCreate,
    response: Response,
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> VoiceConsentResponse:
    """The senior agrees to the voice exercise, for 6 months.

    201 with a new consent, or 200 with the consent that is still valid.
    """
    consent, created = await grant_consent(db, senior, data)

    if not created:
        response.status_code = status.HTTP_200_OK

    return consent


@router.post(
    "/sessions",
    response_model=VoiceSessionResponse,
    status_code=status.HTTP_201_CREATED,
)
async def start_session_endpoint(
    response: Response,
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> VoiceSessionResponse:
    """Start an exercise: a recording for each task (SFT, PFT, CTD) with its variant.

    201 with a new session, or 200 with the session the senior has not closed yet.
    409 without a valid consent.
    """
    session, created = await start_session(db, senior)

    if not created:
        response.status_code = status.HTTP_200_OK

    return session


@router.get("/sessions/current", response_model=VoiceSessionResponse)
async def get_open_session_endpoint(
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> VoiceSessionResponse:
    """The session the senior has not closed yet, e.g. to continue after an app restart;
    404 when there is none.
    """
    return await get_open_session(db, senior)


@router.post("/sessions/{session_id}/complete", response_model=VoiceSessionResponse)
async def complete_session_endpoint(
    session_id: UUID,
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> VoiceSessionResponse:
    """Close the session for processing, also with only 1 or 2 recordings uploaded.

    Completing again returns the session as it is. 409 without any uploaded recording
    or when the session expired.
    """
    return await complete_session(db, senior, session_id)
