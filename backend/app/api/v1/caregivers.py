from uuid import UUID

from fastapi import APIRouter, Depends, Query, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import FirebaseUser, get_firebase_user
from app.db.session import get_db
from app.schemas.caregiver import (
    CaregiverPage,
    CaregiverResponse,
    CaregiverUpdate,
)
from app.services.caregiver_service import (
    delete_caregiver,
    get_caregiver_or_404,
    get_or_create_caregiver,
    list_caregivers,
    update_caregiver,
)

router = APIRouter(
    prefix="/caregivers",
    tags=["Caregivers"],
)


@router.post(
    "/",
    response_model=CaregiverResponse,
    status_code=status.HTTP_201_CREATED,
)
async def create_caregiver_endpoint(
    response: Response,
    firebase_user: FirebaseUser = Depends(get_firebase_user),
    db: AsyncSession = Depends(get_db),
) -> CaregiverResponse:
    """Create the caregiver of the logged-in Firebase user on the first login.

    Idempotent: for an already existing caregiver it returns 200 instead of 201.
    """
    caregiver, created = await get_or_create_caregiver(db, firebase_user)

    if not created:
        response.status_code = status.HTTP_200_OK

    return caregiver


@router.get("/", response_model=CaregiverPage)
async def list_caregivers_endpoint(
    page: int = Query(default=1, ge=1),
    limit: int = Query(default=20, ge=1, le=100),
    db: AsyncSession = Depends(get_db),
) -> CaregiverPage:
    return await list_caregivers(db, page=page, limit=limit)


@router.get("/{caregiver_id}", response_model=CaregiverResponse)
async def get_caregiver_endpoint(
    caregiver_id: UUID,
    db: AsyncSession = Depends(get_db),
) -> CaregiverResponse:
    return await get_caregiver_or_404(db, caregiver_id)


@router.patch(
    "/{caregiver_id}",
    response_model=CaregiverResponse,
)
async def update_caregiver_endpoint(
    caregiver_id: UUID,
    data: CaregiverUpdate,
    db: AsyncSession = Depends(get_db),
) -> CaregiverResponse:
    return await update_caregiver(db, caregiver_id, data)


@router.delete(
    "/{caregiver_id}",
    status_code=status.HTTP_204_NO_CONTENT,
)
async def delete_caregiver_endpoint(
    caregiver_id: UUID,
    db: AsyncSession = Depends(get_db),
) -> Response:
    await delete_caregiver(db, caregiver_id)
    return Response(status_code=status.HTTP_204_NO_CONTENT)
