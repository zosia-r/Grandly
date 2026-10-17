from uuid import UUID

from fastapi import HTTPException, status
from sqlalchemy import select, func
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession
from math import ceil


from app.models.caregiver import Caregiver
from app.schemas.caregiver import CaregiverCreate, CaregiverUpdate


async def get_caregiver_or_404(
    db: AsyncSession,
    caregiver_id: UUID,
) -> Caregiver:
    result = await db.execute(
        select(Caregiver).where(Caregiver.id == caregiver_id)
    )
    caregiver = result.scalar_one_or_none()

    if caregiver is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Caregiver not found",
        )

    return caregiver


async def list_caregivers(
    db: AsyncSession,
    page: int = 1,
    limit: int = 20,
) -> dict:
    count_result = await db.execute(
        select(func.count()).select_from(Caregiver)
    )
    total = count_result.scalar_one()

    offset = (page - 1) * limit

    result = await db.execute(
        select(Caregiver)
        .order_by(
            Caregiver.last_name,
            Caregiver.first_name,
            Caregiver.id,
        )
        .limit(limit)
        .offset(offset)
    )

    return {
        "items": list(result.scalars().all()),
        "total": total,
        "page": page,
        "limit": limit,
        "total_pages": ceil(total / limit) if total else 0,
    }


async def create_caregiver(
    db: AsyncSession,
    data: CaregiverCreate,
) -> Caregiver:
    email = str(data.email).strip().lower()

    result = await db.execute(
        select(Caregiver).where(Caregiver.email == email)
    )
    if result.scalar_one_or_none() is not None:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="A caregiver with this email already exists",
        )

    caregiver = Caregiver(
        first_name=data.first_name.strip(),
        last_name=data.last_name.strip(),
        email=email,
    )
    db.add(caregiver)

    try:
        await db.commit()
        await db.refresh(caregiver)
    except IntegrityError:
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not create caregiver due to a data conflict",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise

    return caregiver


async def update_caregiver(
    db: AsyncSession,
    caregiver_id: UUID,
    data: CaregiverUpdate,
) -> Caregiver:
    caregiver = await get_caregiver_or_404(db, caregiver_id)
    changes = data.model_dump(exclude_unset=True)

    if not changes:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail="At least one field must be provided",
        )

    if "email" in changes:
        if changes["email"] is None:
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
                detail="Email cannot be null",
            )

        changes["email"] = str(changes["email"]).strip().lower()

        result = await db.execute(
            select(Caregiver).where(
                Caregiver.email == changes["email"],
                Caregiver.id != caregiver_id,
            )
        )
        if result.scalar_one_or_none() is not None:
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail="A caregiver with this email already exists",
            )

    for field, value in changes.items():
        if value is None:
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
) -> None:
    caregiver = await get_caregiver_or_404(db, caregiver_id)

    try:
        await db.delete(caregiver)
        await db.commit()
    except IntegrityError:
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not delete caregiver due to a data conflict",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise