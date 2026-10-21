import hashlib
import logging
import secrets
from datetime import datetime, timedelta, timezone
from uuid import UUID

from fastapi import HTTPException, status
from fastapi.concurrency import run_in_threadpool
from firebase_admin import auth, exceptions
from sqlalchemy import delete, update
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.exc import IntegrityError, SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import senior_firebase_uid
from app.models.senior import Senior
from app.models.senior_pairing_code import SeniorPairingCode
from app.services.senior_service import get_own_senior

logger = logging.getLogger(__name__)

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

    # One code per senior: new code replaces the previous one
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


async def claim_pairing_code(db: AsyncSession, code: str) -> tuple[str, UUID]:
    """Use up a pairing code and sign the phone in as its senior.

    Returns a Firebase custom token and the senior's id. The phone paired before is signed
    out, a senior has one phone. The code is deleted first in the open transaction and
    committed only after Firebase, so a Firebase failure rolls it back and the code can be
    scanned again.
    """
    # DELETE ... RETURNING is atomic: of two phones sending the same code, only one gets it
    statement = (
        delete(SeniorPairingCode)
        .where(
            SeniorPairingCode.code_hash == hash_pairing_code(code),
            SeniorPairingCode.expires_at > datetime.now(timezone.utc),
        )
        .returning(SeniorPairingCode.senior_id)
        .execution_options(synchronize_session=False)
    )

    try:
        senior_id = (await db.execute(statement)).scalar_one_or_none()
    except SQLAlchemyError:
        await db.rollback()
        raise

    if senior_id is None:
        await db.rollback()
        # The same answer for a wrong, expired and used code: guessing reveals nothing
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Invalid or expired code",
        )

    # In the same transaction as the code, so a Firebase failure rolls it back too
    try:
        await db.execute(
            update(Senior)
            .where(Senior.id == senior_id)
            .values(paired_at=datetime.now(timezone.utc))
            .execution_options(synchronize_session=False)
        )
    except SQLAlchemyError:
        await db.rollback()
        raise

    uid = senior_firebase_uid(senior_id)

    try:
        try:
            # Blocking HTTP calls to Firebase, so keep them off the event loop
            await run_in_threadpool(auth.revoke_refresh_tokens, uid)
        except auth.UserNotFoundError:
            # First pairing: the Firebase user is created when the phone signs in
            pass
        custom_token = await run_in_threadpool(auth.create_custom_token, uid)
    except exceptions.FirebaseError as exc:
        await db.rollback()
        logger.error("Could not pair senior's phone: %s", type(exc).__name__)
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Authentication service unavailable",
        ) from None

    try:
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        raise

    return custom_token.decode(), senior_id
