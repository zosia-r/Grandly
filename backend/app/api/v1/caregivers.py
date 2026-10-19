from uuid import UUID

from fastapi import APIRouter, Depends, Query, Request, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import FirebaseUser, get_firebase_user, get_recently_signed_in_user
from app.db.session import get_db
from app.schemas.caregiver import (
    CaregiverPage,
    CaregiverResponse,
    CaregiverUpdate,
)
from app.services.caregiver_service import (
    delete_caregiver,
    get_or_create_caregiver,
    get_own_caregiver,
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
    request: Request,
    response: Response,
    firebase_user: FirebaseUser = Depends(get_firebase_user),
    db: AsyncSession = Depends(get_db),
) -> CaregiverResponse:
    """Register the logged-in Firebase user as a caregiver on the first login.

    For an already existing caregiver it returns 200 instead of 201.
    Use GET /{caregiver_id} (the Location header) to read the caregiver's data.
    """
    caregiver, created = await get_or_create_caregiver(db, firebase_user)

    if created:
        response.headers["Location"] = request.app.url_path_for(
            "get_caregiver_endpoint", caregiver_id=str(caregiver.id)
        )
    else:
        response.status_code = status.HTTP_200_OK

    return caregiver

# TODO: DELETE DUE TO SECURITY REASONS
# for now, it stays just for easy testing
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
    firebase_user: FirebaseUser = Depends(get_firebase_user),
    db: AsyncSession = Depends(get_db),
) -> CaregiverResponse:
    return await get_own_caregiver(db, caregiver_id, firebase_user.uid)


@router.patch(
    "/{caregiver_id}",
    response_model=CaregiverResponse,
)
async def update_caregiver_endpoint(
    caregiver_id: UUID,
    data: CaregiverUpdate,
    firebase_user: FirebaseUser = Depends(get_firebase_user),
    db: AsyncSession = Depends(get_db),
) -> CaregiverResponse:
    """Edit the logged-in caregiver's own names; someone else's id gets 404."""
    return await update_caregiver(db, caregiver_id, firebase_user.uid, data)


@router.delete(
    "/{caregiver_id}",
    status_code=status.HTTP_204_NO_CONTENT,
)
async def delete_caregiver_endpoint(
    caregiver_id: UUID,
    firebase_user: FirebaseUser = Depends(get_recently_signed_in_user),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """Delete the logged-in caregiver's account: their data, their seniors (cascade)
    and the Firebase account. Needs a sign-in from the last few minutes; someone else's
    id gets 404.
    """
    await delete_caregiver(db, caregiver_id, firebase_user.uid)
    return Response(status_code=status.HTTP_204_NO_CONTENT)
