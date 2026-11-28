import logging
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from uuid import UUID

from fastapi import Depends, HTTPException, status
from fastapi.concurrency import run_in_threadpool
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from firebase_admin import auth, exceptions
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.db.session import get_db
from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.models.standalone_senior import StandaloneSenior

logger = logging.getLogger(__name__)

# Tolerates a slightly off server clock ("Token used too early"); Firebase allows at most 60
CLOCK_SKEW_SECONDS = 60

# Caregivers sign in with Google or with an email and password; either way the email
# address must be verified (see get_firebase_user)
ALLOWED_SIGN_IN_PROVIDERS = {"google.com", "password"}

# The senior's phone signs in with a custom token from POST /pairing/claim
SENIOR_SIGN_IN_PROVIDER = "custom"
SENIOR_UID_PREFIX = "senior:"

# A senior's phone without a caregiver signs in anonymously; accepted only by the
# standalone senior endpoints and image generation
STANDALONE_SIGN_IN_PROVIDER = "anonymous"

# Irreversible actions (deleting the account) need a sign-in at most this old
RECENT_SIGN_IN = timedelta(minutes=5)

# auto_error=False lets us always answer 401 with WWW-Authenticate
bearer_scheme = HTTPBearer(auto_error=False)


@dataclass(frozen=True)
class FirebaseUser:
    """Verified identity taken from a Firebase ID token."""

    uid: str
    email: str | None
    name: str | None
    email_verified: bool
    # When the user actually signed in; refreshed ID tokens keep the original time
    auth_time: datetime


@dataclass(frozen=True)
class VerifiedToken:
    """Claims of a Firebase ID token that passed verification, of a caregiver or a senior."""

    claims: dict
    # When the user actually signed in; refreshed ID tokens keep the original time
    auth_time: datetime

    @property
    def uid(self) -> str:
        return self.claims["uid"]

    @property
    def sign_in_provider(self) -> str | None:
        return self.claims.get("firebase", {}).get("sign_in_provider")


def senior_firebase_uid(senior_id: UUID) -> str:
    """Firebase user of the senior's phone; the same for every pairing of that senior."""
    return f"{SENIOR_UID_PREFIX}{senior_id}"


def _senior_id_from_uid(uid: str) -> UUID | None:
    """The senior id in a uid made by senior_firebase_uid, None for any other uid."""
    try:
        senior_id = UUID(uid.removeprefix(SENIOR_UID_PREFIX))
    except ValueError:
        return None

    # Exactly the form we issue: no missing prefix, upper case or other UUID spellings
    return senior_id if senior_firebase_uid(senior_id) == uid else None


def _unauthorized(detail: str) -> HTTPException:
    return HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail=detail,
        headers={"WWW-Authenticate": "Bearer"},
    )


def _parse_auth_time(value: object) -> datetime | None:
    """Turn the auth_time claim (seconds since the epoch) into a datetime, None if unusable."""
    # bool is an int subclass, but True is not a timestamp
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        return None

    try:
        return datetime.fromtimestamp(value, tz=timezone.utc)
    except (OverflowError, OSError, ValueError):
        return None


async def get_verified_token(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
) -> VerifiedToken:
    """Verify the bearer ID token, whoever it belongs to; the dependencies below check who."""
    if credentials is None:
        raise _unauthorized("Missing bearer token")

    try:
        # verify_id_token is blocking (it may fetch Google's public keys), so keep it off the event loop
        claims = await run_in_threadpool(
            auth.verify_id_token,
            credentials.credentials,
            check_revoked=True,
            clock_skew_seconds=CLOCK_SKEW_SECONDS,
        )
    except auth.ExpiredIdTokenError:
        # The frontend should fetch a fresh token with getIdToken()
        raise _unauthorized("Token expired") from None
    except (
        auth.InvalidIdTokenError,
        auth.RevokedIdTokenError,
        auth.UserDisabledError,
        # check_revoked looks the user up, so a token of a deleted account ends up here
        auth.UserNotFoundError,
    ) as exc:
        # Only the error type is logged: the messages may quote the token sent by the client
        logger.warning("Rejected Firebase ID token: %s", type(exc).__name__)
        raise _unauthorized("Invalid token") from None
    except exceptions.FirebaseError as exc:
        # Google's public keys or the user lookup (check_revoked) could not be fetched:
        # the token may be fine, Firebase is just unreachable
        logger.error("Could not verify Firebase ID token: %s", type(exc).__name__)
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Authentication service unavailable",
        ) from None

    auth_time = _parse_auth_time(claims.get("auth_time"))
    if auth_time is None:
        # Firebase always sets it; without it we cannot tell how old the sign-in is
        logger.warning("Rejected Firebase ID token: missing or invalid auth_time")
        raise _unauthorized("Invalid token")

    return VerifiedToken(claims=claims, auth_time=auth_time)


async def get_firebase_user(
    token: VerifiedToken = Depends(get_verified_token),
) -> FirebaseUser:
    """A caregiver's identity: Google or email-and-password sign-in with a verified email address.

    An email-and-password account starts unverified, so it is refused until the user clicks
    the link Firebase sends; otherwise anyone could register with someone else's address.
    """
    claims = token.claims

    if token.sign_in_provider not in ALLOWED_SIGN_IN_PROVIDERS:
        raise _sign_in_method_not_allowed()
    
    if not claims.get("email_verified", False):
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Email address is not verified",
        )

    return FirebaseUser(
        uid=token.uid,
        email=claims.get("email"),
        name=claims.get("name"),
        email_verified=True,
        auth_time=token.auth_time,
    )


def _sign_in_method_not_allowed() -> HTTPException:
    return HTTPException(
        status_code=status.HTTP_403_FORBIDDEN,
        detail="Sign-in method not allowed",
    )


async def get_recently_signed_in_user(
    firebase_user: FirebaseUser = Depends(get_firebase_user),
) -> FirebaseUser:
    """Like get_firebase_user, but only for a sign-in from the last few minutes.

    The refresh token keeps a session alive indefinitely, so a valid token does not mean
    the user is at the keyboard. The client should sign in again and retry on this 401.
    """
    _ensure_recent_sign_in(firebase_user.auth_time)
    return firebase_user


def _ensure_recent_sign_in(auth_time: datetime) -> None:
    signed_in_for = datetime.now(timezone.utc) - auth_time
    if signed_in_for > RECENT_SIGN_IN + timedelta(seconds=CLOCK_SKEW_SECONDS):
        raise _unauthorized("Recent login required")


async def get_current_caregiver(
    firebase_user: FirebaseUser = Depends(get_firebase_user),
    db: AsyncSession = Depends(get_db),
) -> Caregiver:
    """The caregiver account of the logged-in Firebase user.

    The account is created by POST /caregivers/ on the first login, a user without an account gets 403.
    """
    caregiver = await db.scalar(
        select(Caregiver).where(Caregiver.firebase_uid == firebase_user.uid)
    )

    if caregiver is None:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Caregiver not registered",
        )

    return caregiver


async def get_current_senior(
    token: VerifiedToken = Depends(get_verified_token),
    db: AsyncSession = Depends(get_db),
) -> Senior:
    """The senior whose paired phone sent the request.

    A deleted senior's phone gets 401, like any token that is no longer accepted.
    """
    if token.sign_in_provider != SENIOR_SIGN_IN_PROVIDER:
        raise _sign_in_method_not_allowed()

    senior_id = _senior_id_from_uid(token.uid)
    senior = await db.get(Senior, senior_id) if senior_id is not None else None

    if senior is None:
        logger.warning("Rejected senior ID token: unknown senior")
        raise _unauthorized("Invalid token")

    return senior


async def get_principal(
    token: VerifiedToken = Depends(get_verified_token),
    db: AsyncSession = Depends(get_db),
) -> Caregiver | Senior:
    """Who sent the request: a caregiver (Google or email sign-in) or a senior's paired phone.

    For endpoints open to both; each then checks access to the data on its own.
    """
    if token.sign_in_provider == SENIOR_SIGN_IN_PROVIDER:
        return await get_current_senior(token, db)

    return await get_current_caregiver(await get_firebase_user(token), db)


async def get_principal_for_irreversible_action(
    token: VerifiedToken = Depends(get_verified_token),
    db: AsyncSession = Depends(get_db),
) -> Caregiver | Senior:
    """Like get_principal, but a caregiver must have signed in within the last few minutes.

    The senior's phone signs in only when it is paired, so the check cannot apply to it;
    the app has to confirm such actions with the senior instead.
    """
    principal = await get_principal(token, db)

    if isinstance(principal, Caregiver):
        _ensure_recent_sign_in(token.auth_time)

    return principal


async def get_anonymous_uid(
    token: VerifiedToken = Depends(get_verified_token),
) -> str:
    """The uid of an anonymous Firebase user, for registering a standalone senior."""
    if token.sign_in_provider != STANDALONE_SIGN_IN_PROVIDER:
        raise _sign_in_method_not_allowed()

    return token.uid


async def get_current_standalone_senior(
    uid: str = Depends(get_anonymous_uid),
    db: AsyncSession = Depends(get_db),
) -> StandaloneSenior:
    """The standalone senior of the anonymous Firebase user.

    The account is created by POST /standalone-seniors/, a user without one gets 403.
    """
    standalone_senior = await db.scalar(
        select(StandaloneSenior).where(StandaloneSenior.firebase_uid == uid)
    )

    if standalone_senior is None:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Standalone senior not registered",
        )

    if standalone_senior.blocked_at is not None:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Account is blocked",
        )

    return standalone_senior


async def get_image_requester(
    token: VerifiedToken = Depends(get_verified_token),
    db: AsyncSession = Depends(get_db),
) -> Senior | StandaloneSenior:
    """A senior's phone, paired or standalone; caregivers get 403."""
    if token.sign_in_provider == STANDALONE_SIGN_IN_PROVIDER:
        return await get_current_standalone_senior(await get_anonymous_uid(token), db)

    return await get_current_senior(token, db)
