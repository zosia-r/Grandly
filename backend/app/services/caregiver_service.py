import logging
from uuid import UUID

from fastapi import HTTPException, status
from fastapi.concurrency import run_in_threadpool
from firebase_admin import auth, exceptions
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import FirebaseUser
from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.schemas.caregiver import CaregiverUpdate
from app.services.photo_storage import PhotoOwner, delete_photos
from app.services.senior_service import delete_senior_phone_accounts
from app.services.voice_storage import delete_senior_recordings

logger = logging.getLogger(__name__)


async def get_own_caregiver(
    db: AsyncSession,
    caregiver_id: UUID,
    firebase_uid: str,
) -> Caregiver:
    """Return the caregiver only if it belongs to the logged-in Firebase user.

    Someone else's caregiver gets the same 404 as a missing one, so the API does not reveal
    which ids exist.
    """
    result = await db.execute(
        select(Caregiver).where(
            Caregiver.id == caregiver_id,
            Caregiver.firebase_uid == firebase_uid,
        )
    )
    caregiver = result.scalar_one_or_none()

    if caregiver is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Caregiver not found",
        )

    return caregiver


async def get_visible_caregiver(
    db: AsyncSession,
    caregiver_id: UUID,
    principal: Caregiver | Senior,
) -> Caregiver:
    """Return the caregiver to the caregiver themselves or to the phone of one of their seniors.

    Anyone else gets the same 404 as for a missing caregiver.
    """
    allowed_id = principal.id if isinstance(principal, Caregiver) else principal.caregiver_id
    caregiver = await db.get(Caregiver, caregiver_id) if caregiver_id == allowed_id else None

    if caregiver is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Caregiver not found",
        )

    return caregiver


def split_full_name(full_name: str | None) -> tuple[str, str]:
    """Split a Firebase display name into (first_name, last_name).

    The last word is the last name, everything before it the first name. A single word
    becomes the first name and the last name stays empty, as does a missing name.
    """
    parts = (full_name or "").split()

    if not parts:
        return "", ""

    if len(parts) == 1:
        first_name, last_name = parts[0], ""
    else:
        first_name, last_name = " ".join(parts[:-1]), parts[-1]

    return first_name[:100], last_name[:100]


async def get_caregiver_by_firebase_uid(
    db: AsyncSession,
    firebase_uid: str,
) -> Caregiver | None:
    result = await db.execute(
        select(Caregiver).where(Caregiver.firebase_uid == firebase_uid)
    )
    return result.scalar_one_or_none()


async def get_or_create_caregiver(
    db: AsyncSession,
    firebase_user: FirebaseUser,
) -> tuple[Caregiver, bool]:
    """Return the caregiver of a verified Firebase user, creating it on the first login.

    The second value tells whether the caregiver has just been created.
    """
    caregiver = await get_caregiver_by_firebase_uid(db, firebase_user.uid)
    if caregiver is not None:
        return caregiver, False

    if not firebase_user.email:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="The account has no email address",
        )

    first_name, last_name = split_full_name(firebase_user.name)

    caregiver = Caregiver(
        firebase_uid=firebase_user.uid,
        first_name=first_name,
        last_name=last_name,
        email=firebase_user.email.strip().lower(),
    )
    db.add(caregiver)

    try:
        await db.commit()
        await db.refresh(caregiver)
    except IntegrityError:
        await db.rollback()

        # Two first logins at once: the other request created the caregiver in the meantime
        caregiver = await get_caregiver_by_firebase_uid(db, firebase_user.uid)
        if caregiver is not None:
            return caregiver, False

        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="A caregiver with this email already exists",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise

    return caregiver, True


# Fields that can be cleared with null in PATCH
NULLABLE_FIELDS = {"phone_number"}


async def update_caregiver(
    db: AsyncSession,
    caregiver_id: UUID,
    firebase_uid: str,
    data: CaregiverUpdate,
) -> Caregiver:
    caregiver = await get_own_caregiver(db, caregiver_id, firebase_uid)
    changes = data.model_dump(exclude_unset=True)

    if not changes:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail="At least one field must be provided",
        )

    for field, value in changes.items():
        if value is None and field not in NULLABLE_FIELDS:
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
                detail=f"{field} cannot be null",
            )

        if field in {"first_name", "last_name"}:
            value = value.strip()

            if not value:
                raise HTTPException(
                    status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
                    detail=f"{field} cannot be empty",
                )

        setattr(caregiver, field, value)

    try:
        await db.commit()
        await db.refresh(caregiver)
    except IntegrityError:
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not update caregiver due to a data conflict",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise

    return caregiver


async def delete_caregiver(
    db: AsyncSession,
    caregiver_id: UUID,
    firebase_uid: str,
) -> None:
    """Delete the logged-in caregiver with their seniors (cascade) and the Firebase accounts
    of both: the caregiver's and the seniors' phones.

    The database and Firebase share no transaction, so the order keeps a failure harmless:
    the delete is flushed first (database errors show up before Firebase is touched),
    then the Firebase accounts go, and only then is the delete committed.
    """
    caregiver = await get_own_caregiver(db, caregiver_id, firebase_uid)
    senior_ids = list(
        await db.scalars(select(Senior.id).where(Senior.caregiver_id == caregiver.id))
    )

    try:
        await db.delete(caregiver)
        await db.flush()
    except IntegrityError:
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not delete caregiver due to a data conflict",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise

    try:
        # Seniors' phones first: if the caregiver's account then fails, the rollback keeps
        # all the data and the phones only need pairing again
        await delete_senior_phone_accounts(senior_ids)
        try:
            # delete_user is blocking (an HTTP call to Firebase), so keep it off the event loop
            await run_in_threadpool(auth.delete_user, firebase_uid)
        except auth.UserNotFoundError:
            # Already gone, which is what we want
            pass
    except exceptions.FirebaseError as exc:
        await db.rollback()
        logger.error("Could not delete Firebase user: %s", type(exc).__name__)
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Authentication service unavailable",
        ) from None

    try:
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        # The Firebase account is gone, so nobody can sign in to this data any more,
        # but it has to be removed by hand
        logger.error(
            "Firebase user deleted but caregiver %s (uid %s) is still in the database",
            caregiver_id,
            firebase_uid,
        )
        raise

    # The seniors' voice recordings and the photos are files, not rows; after the commit, as for one senior
    for senior_id in senior_ids:
        await delete_senior_recordings(senior_id)
    await delete_photos(PhotoOwner.SENIOR, senior_ids)
    await delete_photos(PhotoOwner.CAREGIVER, [caregiver_id])
    