from uuid import UUID

from fastapi import APIRouter, Depends, File, Header, Request, Response, UploadFile, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import FirebaseUser, get_firebase_user, get_principal, get_recently_signed_in_user
from app.db.session import get_db
from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.schemas.caregiver import (
    CaregiverResponse,
    CaregiverUpdate,
)
from app.services.caregiver_service import (
    delete_caregiver,
    get_or_create_caregiver,
    get_own_caregiver,
    get_visible_caregiver,
    update_caregiver,
)
from app.services.photo_service import photo_response, remove_photo, set_photo
from app.services.photo_storage import PhotoOwner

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

@router.get("/{caregiver_id}", response_model=CaregiverResponse)
async def get_caregiver_endpoint(
    caregiver_id: UUID,
    firebase_user: FirebaseUser = Depends(get_firebase_user),
    db: AsyncSession = Depends(get_db),
) -> CaregiverResponse:
    return await get_own_caregiver(db, caregiver_id, firebase_user.uid)


@router.put("/{caregiver_id}/photo", response_model=CaregiverResponse)
async def set_caregiver_photo_endpoint(
    caregiver_id: UUID,
    file: UploadFile = File(...),
    firebase_user: FirebaseUser = Depends(get_firebase_user),
    db: AsyncSession = Depends(get_db),
) -> CaregiverResponse:
    """Set the logged-in caregiver's own photo (multipart, field `file`): JPEG, PNG or WebP,
    at most 10 MB.

    Stored as a 256x256 WebP cropped to the centre, without the original's metadata.
    Someone else's id gets 404. 422 for a file that is not such an image, 503 when the
    storage is unavailable.
    """
    caregiver = await get_own_caregiver(db, caregiver_id, firebase_user.uid)
    await set_photo(db, PhotoOwner.CAREGIVER, caregiver, file)
    return caregiver


@router.delete("/{caregiver_id}/photo", status_code=status.HTTP_204_NO_CONTENT)
async def delete_caregiver_photo_endpoint(
    caregiver_id: UUID,
    firebase_user: FirebaseUser = Depends(get_firebase_user),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """Remove the logged-in caregiver's own photo; 204 also when there is none."""
    caregiver = await get_own_caregiver(db, caregiver_id, firebase_user.uid)
    await remove_photo(db, PhotoOwner.CAREGIVER, caregiver)
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.get(
    "/{caregiver_id}/photo",
    response_class=Response,
    responses={200: {"content": {"image/webp": {}}, "description": "The photo"}},
)
async def get_caregiver_photo_endpoint(
    caregiver_id: UUID,
    if_none_match: str | None = Header(default=None),
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """The caregiver's photo as image/webp, for the caregiver and the phones of their seniors
    (caregiver_photo_updated_at of the senior). Anyone else gets 404, as does a caregiver
    without a photo. With the ETag in If-None-Match, 304 while the photo has not changed.
    """
    caregiver = await get_visible_caregiver(db, caregiver_id, principal)
    return await photo_response(PhotoOwner.CAREGIVER, caregiver, if_none_match)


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
    """Edit the logged-in caregiver's own names and phone number (null removes the phone
    number); someone else's id gets 404."""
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
