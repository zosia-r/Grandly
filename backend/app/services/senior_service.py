import logging
from uuid import UUID

from fastapi import HTTPException, status
from fastapi.concurrency import run_in_threadpool
from firebase_admin import auth, exceptions
from sqlalchemy import func, select
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from math import ceil

from app.core.security import senior_firebase_uid
from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.schemas.senior import SeniorCreate, SeniorUpdate
from app.services.photo_storage import PhotoOwner, delete_photos
from app.services.voice_storage import delete_senior_recordings

logger = logging.getLogger(__name__)


async def get_senior_or_404(
    db: AsyncSession,
    senior_id: UUID,
) -> Senior:
    result = await db.execute(
        select(Senior).where(Senior.id == senior_id)
    )
    senior = result.scalar_one_or_none()

    if senior is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Senior not found",
        )

    return senior


async def get_own_senior(
    db: AsyncSession,
    senior_id: UUID,
    caregiver_id: UUID,
) -> Senior:
    """Return the senior only if it belongs to the logged-in caregiver.

    Someone else's senior gets the same 404 as a missing one, so the API does not reveal
    which ids exist.
    """
    senior = await db.scalar(
        select(Senior).where(
            Senior.id == senior_id,
            Senior.caregiver_id == caregiver_id,
        )
    )

    if senior is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Senior not found",
        )

    return senior


async def can_access_senior(
    db: AsyncSession,
    senior_id: UUID,
    principal: Caregiver | Senior,
) -> bool:
    """Whether the caller is the senior's caregiver or the senior's own phone."""
    if isinstance(principal, Senior):
        return principal.id == senior_id

    owned = await db.scalar(
        select(Senior.id).where(
            Senior.id == senior_id,
            Senior.caregiver_id == principal.id,
        )
    )
    return owned is not None


async def get_accessible_senior(
    db: AsyncSession,
    senior_id: UUID,
    principal: Caregiver | Senior,
) -> Senior:
    """Return the senior if the caller may see it: its caregiver or the senior's own phone.

    Anyone else gets the same 404 as for a missing senior.
    """
    if isinstance(principal, Senior):
        if principal.id != senior_id:
            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail="Senior not found",
            )
        return principal

    return await get_own_senior(db, senior_id, principal.id)


async def list_seniors(
    db: AsyncSession,
    caregiver_id: UUID,
    page: int = 1,
    limit: int = 20,
) -> dict:
    """A page of the logged-in caregiver's seniors."""
    query = select(Senior).where(Senior.caregiver_id == caregiver_id)

    count_result = await db.execute(
        select(func.count()).select_from(query.subquery())
    )
    total = count_result.scalar_one()

    total_pages = ceil(total / limit) if total > 0 else 0
    offset = (page - 1) * limit

    result = await db.execute(
        query
        .order_by(
            Senior.last_name,
            Senior.first_name,
            Senior.id,
        )
        .limit(limit)
        .offset(offset)
    )

    return {
        "items": list(result.scalars().all()),
        "total": total,
        "page": page,
        "limit": limit,
        "total_pages": total_pages,
    }


async def create_senior(
    db: AsyncSession,
    caregiver_id: UUID,
    data: SeniorCreate,
) -> Senior:
    """Add a senior to the logged-in caregiver."""
    senior = Senior(**data.model_dump(), caregiver_id=caregiver_id)
    db.add(senior)

    try:
        await db.commit()
        await db.refresh(senior)
    except IntegrityError:
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not create senior due to a data conflict",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise

    return senior


# Fields that can be cleared with null in PATCH (null = feature turned off)
NULLABLE_FIELDS = {"wake_up_alert_time"}

# What the senior's phone may change; wake_up_alert_time is the caregiver's alert setting
SENIOR_EDITABLE_FIELDS = {"first_name", "last_name", "timezone"}


async def update_senior(
    db: AsyncSession,
    senior_id: UUID,
    principal: Caregiver | Senior,
    data: SeniorUpdate,
) -> Senior:
    """Edit a senior: by its caregiver, or by the senior's own phone (only some fields).

    Anyone else gets 404.
    """
    senior = await get_accessible_senior(db, senior_id, principal)
    changes = data.model_dump(exclude_unset=True)

    if not changes:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail="At least one field must be provided",
        )

    if isinstance(principal, Senior):
        not_allowed = sorted(changes.keys() - SENIOR_EDITABLE_FIELDS)
        if not_allowed:
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail=f"Only the caregiver can change: {', '.join(not_allowed)}",
            )

    for field, value in changes.items():
        if value is None and field not in NULLABLE_FIELDS:
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
                detail=f"{field} cannot be null",
            )

        if isinstance(value, str):
            value = value.strip()

            if not value:
                raise HTTPException(
                    status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
                    detail=f"{field} cannot be empty",
                )

        setattr(senior, field, value)

    try:
        await db.commit()
        await db.refresh(senior)
    except IntegrityError:
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not update senior due to a data conflict",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise

    return senior


# Firebase deletes at most this many users in one call
FIREBASE_DELETE_BATCH_SIZE = 1000


async def delete_senior_phone_accounts(senior_ids: list[UUID]) -> None:
    """Delete the Firebase users of these seniors' phones, which signs the phones out.

    A senior whose phone was never paired has no Firebase user; Firebase counts that as
    deleted. Raises FirebaseError if any user could not be deleted.
    """
    uids = [senior_firebase_uid(senior_id) for senior_id in senior_ids]

    for start in range(0, len(uids), FIREBASE_DELETE_BATCH_SIZE):
        # delete_users is blocking (an HTTP call to Firebase), so keep it off the event loop
        result = await run_in_threadpool(
            auth.delete_users, uids[start:start + FIREBASE_DELETE_BATCH_SIZE]
        )
        # Failures are reported in the result, not raised
        if result.failure_count:
            raise exceptions.UnknownError(
                f"{result.failure_count} senior phone account(s) could not be deleted"
            )


async def delete_senior(
    db: AsyncSession,
    senior_id: UUID,
    principal: Caregiver | Senior,
) -> None:
    """Delete a senior (by its caregiver or the senior's own phone) and the phone's account.

    The database and Firebase share no transaction, so the order keeps a failure harmless:
    the delete is flushed first (database errors show up before Firebase is touched),
    then the phone's Firebase user goes, and only then is the delete committed.
    """
    senior = await get_accessible_senior(db, senior_id, principal)

    try:
        # Reminders, their history, alerts, wake-ups and the pairing code go too (cascade)
        await db.delete(senior)
        await db.flush()
    except IntegrityError:
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not delete senior due to a data conflict",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise

    try:
        await delete_senior_phone_accounts([senior_id])
    except exceptions.FirebaseError as exc:
        await db.rollback()
        logger.error("Could not delete senior's phone account: %s", type(exc).__name__)
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Authentication service unavailable",
        ) from None

    try:
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        # The phone is signed out already, but the senior's data has to be removed by hand
        logger.error(
            "Senior's phone account deleted but senior %s (uid %s) is still in the database",
            senior_id,
            senior_firebase_uid(senior_id),
        )
        raise

    # The voice recordings and the photo are files, not rows; after the commit, so a failure
    # here leaves only files without any data
    await delete_senior_recordings(senior_id)
    await delete_photos(PhotoOwner.SENIOR, [senior_id])
