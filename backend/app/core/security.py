import logging
from dataclasses import dataclass

from fastapi import Depends, HTTPException, status
from fastapi.concurrency import run_in_threadpool
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from firebase_admin import auth

logger = logging.getLogger(__name__)

# Tolerates a slightly off server clock ("Token used too early"); Firebase allows at most 60
CLOCK_SKEW_SECONDS = 60

# auto_error=False lets us always answer 401 with WWW-Authenticate, whatever FastAPI's default is
bearer_scheme = HTTPBearer(auto_error=False)


@dataclass(frozen=True)
class FirebaseUser:
    """Verified identity taken from a Firebase ID token."""

    uid: str
    email: str | None
    name: str | None
    email_verified: bool


def _unauthorized(detail: str) -> HTTPException:
    return HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail=detail,
        headers={"WWW-Authenticate": "Bearer"},
    )


async def get_firebase_user(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer_scheme),
) -> FirebaseUser:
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
        ValueError,
    ) as exc:
        # Details stay in the log; the client only learns that the token is not accepted
        logger.warning("Rejected Firebase ID token: %s", exc)
        raise _unauthorized("Invalid token") from None

    if not claims.get("email_verified", False):
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Email address is not verified",
        )

    return FirebaseUser(
        uid=claims["uid"],
        email=claims.get("email"),
        name=claims.get("name"),
        email_verified=True,
    )
