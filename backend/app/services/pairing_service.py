import hashlib
import secrets
from datetime import datetime, timedelta, timezone
from uuid import UUID

from fastapi import HTTPException, status
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.senior_pairing_code import SeniorPairingCode
from app.services.senior_service import get_own_senior

PAIRING_CODE_TTL = timedelta(minutes=10)
PAIRING_CODE_LENGTH = 8
# No 0/O and 1/I, so a code typed in by hand is not misread; 32 symbols, 40 bits per code
PAIRING_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"


def generate_pairing_code() -> str:
    return "".join(secrets.choice(PAIRING_CODE_ALPHABET) for _ in range(PAIRING_CODE_LENGTH))


def hash_pairing_code(code: str) -> str:
    # The code is random and short-lived, so a fast hash is enough
    return hashlib.sha256(code.encode()).hexdigest()


async def create_pairing_code(
    db: AsyncSession,
    senior_id: UUID,
    caregiver_id: UUID,
) -> tuple[str, datetime]:
    """Create a pairing code for the caregiver's own senior; it replaces the previous one.

    Returns the code and its expiry time. Only the hash of the code is stored.
    """
    await get_own_senior(db, senior_id, caregiver_id)

    code = generate_pairing_code()
    expires_at = datetime.now(timezone.utc) + PAIRING_CODE_TTL
    values = {"code_hash": hash_pairing_code(code), "expires_at": expires_at}

    # One code per senior: an new code replaces the previous one
    statement = (
        insert(SeniorPairingCode)
        .values(senior_id=senior_id, **values)
        .on_conflict_do_update(index_elements=[SeniorPairingCode.senior_id], set_=values)
    )

    try:
        await db.execute(statement)
        await db.commit()
    except IntegrityError:
        # The same code already belongs to another senior (practically never happens)
        await db.rollback()
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Could not create pairing code, try again",
        ) from None
    except SQLAlchemyError:
        await db.rollback()
        raise

    return code, expires_at
