from uuid import UUID

from fastapi import APIRouter, Depends, File, Form, Response, UploadFile, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import get_current_senior
from app.db.session import get_db
from app.models.senior import Senior
from app.models.voice import VoiceQualityStatus
from app.schemas.voice import (
    VoiceAvailability,
    VoiceConsentCreate,
    VoiceConsentResponse,
    VoiceConsentStatus,
    VoiceRecordingResponse,
    VoiceSessionResponse,
)
from app.services.voice_service import (
    complete_session,
    get_availability,
    get_consent_status,
    get_open_session,
    grant_consent,
    start_session,
    upload_recording,
    withdraw_consent,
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


@router.delete(
    "/consent",
    status_code=status.HTTP_204_NO_CONTENT,
)
async def withdraw_consent_endpoint(
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """Withdraw the consent: deletes all sessions, results, the personal norm and the audio
    files. The consent history stays. 204 also when there was nothing to withdraw.
    """
    await withdraw_consent(db, senior)
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.get("/availability", response_model=VoiceAvailability)
async def get_availability_endpoint(
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> VoiceAvailability:
    """Whether the exercise can be done now, and when the next window opens.

    The window opens at each time of the weekly reminder (created with the consent) and
    lasts until the next one or until a session is done. Reasons when not available:
    NO_CONSENT, NOT_YET (the reminder's first time is ahead), DONE (this week's is done).
    An open session can always be continued (`open_session_id`).
    """
    return await get_availability(db, senior)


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
    409 when the exercise is not available now (see GET /voice/availability).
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


@router.put("/sessions/{session_id}/recordings/{recording_id}", response_model=VoiceRecordingResponse)
async def upload_recording_endpoint(
    session_id: UUID,
    recording_id: UUID,
    file: UploadFile = File(description="WAV, 16 kHz, mono, 16-bit PCM, at most 8 MB and 200 s"),
    quality_status: VoiceQualityStatus = Form(
        VoiceQualityStatus.OK, description="Result of the phone's own check"
    ),
    quality_reason: str | None = Form(None, max_length=200),
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> VoiceRecordingResponse:
    """Upload the audio of one task (multipart/form-data); the duration is read from the file.

    Uploading again replaces it while the session is open, so a retry is safe. 409 once the
    session is closed (the phone can delete its copy), 422 for a file in another format.
    """
    return await upload_recording(db, senior, session_id, recording_id, file, quality_status, quality_reason)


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
