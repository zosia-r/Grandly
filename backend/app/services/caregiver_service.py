from uuid import UUID

from fastapi import HTTPException, status
from sqlalchemy import select, func
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession
from math import ceil


from app.core.security import FirebaseUser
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


async def update_caregiver(
    db: AsyncSession,
    caregiver_id: UUID,
    data: CaregiverUpdate,
) -> Caregiver:
    caregiver = await get_caregiver_or_404(db, caregiver_id)
    changes = data.model_dump(exclude_unset=True)

    if not changes:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail="At least one field must be provided",
        )

    if "email" in changes:
        if changes["email"] is None:
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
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
                status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                detail=f"{field} cannot be null",
            )

        if field in {"first_name", "last_name"}:
            value = value.strip()

            if not value:
                raise HTTPException(
                    status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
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