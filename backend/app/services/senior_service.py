from uuid import UUID

from fastapi import HTTPException, status
from sqlalchemy import func, select
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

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


from math import ceil

from sqlalchemy import func, select
from sqlalchemy.ext.asyncio import AsyncSession


async def list_seniors(
    db: AsyncSession,
    page: int = 1,
    limit: int = 20,
    caregiver_id: UUID | None = None,
) -> dict:
    query = select(Senior)

    if caregiver_id is not None:
        query = query.where(Senior.caregiver_id == caregiver_id)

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
    data: SeniorCreate,
) -> Senior:
    caregiver_result = await db.execute(
        select(Caregiver).where(
            Caregiver.id == data.caregiver_id
        )
    )
    caregiver = caregiver_result.scalar_one_or_none()

    if caregiver is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Caregiver not found",
        )

    senior = Senior(**data.model_dump())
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


async def update_senior(
    db: AsyncSession,
    senior_id: UUID,
    data: SeniorUpdate,
) -> Senior:
    senior = await get_senior_or_404(db, senior_id)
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
