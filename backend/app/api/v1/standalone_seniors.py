from fastapi import APIRouter, Depends, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import get_anonymous_uid, get_current_standalone_senior
from app.db.session import get_db
from app.models.standalone_senior import StandaloneSenior
from app.schemas.standalone_senior import StandaloneSeniorRegister, StandaloneSeniorResponse
from app.services.standalone_senior_service import (
    delete_standalone_senior,
    register_standalone_senior,
)

router = APIRouter(
    prefix="/standalone-seniors",
    tags=["Standalone seniors"],
)


@router.post(
    "/",
    response_model=StandaloneSeniorResponse,
    status_code=status.HTTP_201_CREATED,
)
async def register_standalone_senior_endpoint(
    data: StandaloneSeniorRegister,
    response: Response,
    uid: str = Depends(get_anonymous_uid),
    db: AsyncSession = Depends(get_db),
) -> StandaloneSeniorResponse:
    """Register a senior's phone without a caregiver, signed in anonymously with Firebase.

    Registering again returns 200 with the same account and the timezone updated.
    The account can only generate images.
    """
    standalone_senior, created = await register_standalone_senior(db, uid, data)

    if not created:
        response.status_code = status.HTTP_200_OK

    return standalone_senior


@router.get("/me", response_model=StandaloneSeniorResponse)
async def get_standalone_senior_endpoint(
    standalone_senior: StandaloneSenior = Depends(get_current_standalone_senior),
) -> StandaloneSeniorResponse:
    return standalone_senior


@router.delete("/me", status_code=status.HTTP_204_NO_CONTENT)
async def delete_standalone_senior_endpoint(
    standalone_senior: StandaloneSenior = Depends(get_current_standalone_senior),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """Delete the account with its image history."""
    await delete_standalone_senior(db, standalone_senior)
    return Response(status_code=status.HTTP_204_NO_CONTENT)
