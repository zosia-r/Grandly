from uuid import UUID

from fastapi import HTTPException, status
from sqlalchemy import func, select
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from math import ceil

from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.schemas.senior import SeniorCreate, SeniorUpdate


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


async def delete_senior(
    db: AsyncSession,
    senior_id: UUID,
) -> None:
    senior = await get_senior_or_404(db, senior_id)

    try:
        await db.delete(senior)
        await db.commit()
    except IntegrityError:
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not delete senior due to a data conflict",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise
