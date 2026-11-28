import logging
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path
from uuid import uuid4

import pytest
from fastapi import HTTPException
from firebase_admin import auth, exceptions
from sqlalchemy import func, select

from app.core import security
from app.core.config import ROOT_DIR, Settings, settings
from app.models import Caregiver

# Any endpoint protected by get_firebase_user works here; this one needs no other data
PROTECTED_URL = "/api/v1/caregivers/"
AUTH_HEADER = {"Authorization": "Bearer some-id-token"}

VALID_CLAIMS = {
    "uid": "firebase-uid",
    "email": "anna.nowak@example.com",
    "name": "Anna Nowak",
    "email_verified": True,
    "auth_time": int(time.time()),
    "firebase": {"sign_in_provider": "google.com"},
}


@pytest.fixture
def verify_id_token(monkeypatch):
    """Replace Firebase token verification; set `.result` to claims or to an exception to raise."""

    class FakeVerify:
        def __init__(self):
            self.result: dict | Exception = VALID_CLAIMS
            self.calls: list[tuple[tuple, dict]] = []

        def __call__(self, *args, **kwargs):
            self.calls.append((args, kwargs))
            if isinstance(self.result, Exception):
                raise self.result
            return self.result

    fake = FakeVerify()
    monkeypatch.setattr(security.auth, "verify_id_token", fake)
    return fake


# ============================================================
# ID TOKEN VERIFICATION
# ============================================================

async def test_valid_token_is_accepted(client, verify_id_token):
    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 201
    assert response.json()["email"] == "anna.nowak@example.com"

    args, kwargs = verify_id_token.calls[0]
    assert args == ("some-id-token",)
    assert kwargs["check_revoked"] is True
    assert kwargs["clock_skew_seconds"] == security.CLOCK_SKEW_SECONDS


async def test_missing_token_returns_401(client, verify_id_token):
    response = await client.post(PROTECTED_URL)

    assert response.status_code == 401
    assert response.json()["detail"] == "Missing bearer token"
    assert response.headers["WWW-Authenticate"] == "Bearer"
    assert verify_id_token.calls == []


async def test_non_bearer_authorization_returns_401(client, verify_id_token):
    response = await client.post(PROTECTED_URL, headers={"Authorization": "Basic dXNlcjpwYXNz"})

    assert response.status_code == 401
    assert verify_id_token.calls == []


async def test_expired_token_returns_401(client, verify_id_token):
    verify_id_token.result = auth.ExpiredIdTokenError("Token expired", cause=None)

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 401
    assert response.json()["detail"] == "Token expired"
    assert response.headers["WWW-Authenticate"] == "Bearer"


@pytest.mark.parametrize(
    "error",
    [
        auth.InvalidIdTokenError("Bad signature"),
        auth.RevokedIdTokenError("Token revoked"),
        auth.UserDisabledError("User disabled"),
        auth.UserNotFoundError("User deleted"),
        auth.InvalidIdTokenError("Wrong number of segments in token: b'garbage'"),
    ],
    ids=["invalid", "revoked", "user-disabled", "user-deleted", "malformed"],
)
async def test_rejected_token_returns_401(client, verify_id_token, error):
    verify_id_token.result = error

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 401
    # The reason stays in the server log, the client only learns the token is not accepted
    assert response.json()["detail"] == "Invalid token"
    assert response.headers["WWW-Authenticate"] == "Bearer"


async def test_rejected_token_is_not_written_to_log(client, verify_id_token, caplog):
    verify_id_token.result = auth.InvalidIdTokenError("Wrong number of segments in token: b'secret-token'")

    with caplog.at_level(logging.WARNING):
        response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 401
    assert "InvalidIdTokenError" in caplog.text
    assert "secret-token" not in caplog.text


@pytest.mark.parametrize(
    "error",
    [
        auth.CertificateFetchError("Could not fetch Google's public keys", cause=None),
        exceptions.UnavailableError("Firebase is unavailable"),
    ],
    ids=["public-keys", "user-lookup"],
)
async def test_firebase_unreachable_returns_503(client, verify_id_token, error):
    verify_id_token.result = error

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 503
    assert response.json()["detail"] == "Authentication service unavailable"


PASSWORD_CLAIMS = {**VALID_CLAIMS, "firebase": {"sign_in_provider": "password"}}


@pytest.mark.parametrize(
    "claims",
    [
        {**VALID_CLAIMS, "email_verified": False},
        {key: value for key, value in VALID_CLAIMS.items() if key != "email_verified"},
        # A freshly registered email-and-password account, before the link in the email is clicked
        {**PASSWORD_CLAIMS, "email_verified": False},
    ],
    ids=["false", "missing", "email-and-password"],
)
async def test_unverified_email_returns_403(client, verify_id_token, claims):
    verify_id_token.result = claims

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 403
    assert response.json()["detail"] == "Email address is not verified"


async def test_verified_email_and_password_sign_in_is_accepted(client, verify_id_token):
    verify_id_token.result = PASSWORD_CLAIMS

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 201
    assert response.json()["email"] == PASSWORD_CLAIMS["email"]
    assert response.json()["first_name"] == "Anna"
    assert response.json()["last_name"] == "Nowak"


@pytest.mark.parametrize(
    "firebase_claim",
    [{"sign_in_provider": "anonymous"}, {"sign_in_provider": "phone"}, {}],
    ids=["anonymous", "phone", "missing"],
)
async def test_sign_in_provider_other_than_google_or_password_returns_403(
    client, verify_id_token, firebase_claim
):
    verify_id_token.result = {**VALID_CLAIMS, "firebase": firebase_claim}

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 403
    assert response.json()["detail"] == "Sign-in method not allowed"


# ============================================================
# RECENT SIGN-IN (auth_time claim)
# ============================================================

@pytest.mark.parametrize(
    "claims",
    [
        {key: value for key, value in VALID_CLAIMS.items() if key != "auth_time"},
        {**VALID_CLAIMS, "auth_time": None},
        {**VALID_CLAIMS, "auth_time": "1760000000"},
        {**VALID_CLAIMS, "auth_time": True},
        {**VALID_CLAIMS, "auth_time": float("nan")},
        {**VALID_CLAIMS, "auth_time": 10**20},
    ],
    ids=["missing", "null", "string", "bool", "nan", "out-of-range"],
)
async def test_unusable_auth_time_returns_401(client, db, verify_id_token, claims):
    # Checked for every endpoint, not only the ones that need a recent sign-in
    verify_id_token.result = claims

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 401
    assert response.json()["detail"] == "Invalid token"
    assert response.headers["WWW-Authenticate"] == "Bearer"
    assert await db.scalar(select(func.count()).select_from(Caregiver)) == 0


async def test_auth_time_is_checked_before_the_403_claims(client, verify_id_token):
    # A malformed token is a 401 even if it would also fail the email or provider check
    claims = {key: value for key, value in VALID_CLAIMS.items() if key != "auth_time"}
    verify_id_token.result = {**claims, "email_verified": False}

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 401


async def test_float_auth_time_is_accepted(client, verify_id_token):
    verify_id_token.result = {**VALID_CLAIMS, "auth_time": time.time()}

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 201


@pytest.mark.parametrize(
    ("signed_in_seconds_ago", "expected_status"),
    [(60, 404), (30 * 60, 401)],
    ids=["recent", "old"],
)
async def test_recent_sign_in_is_read_from_auth_time_claim(
    client, verify_id_token, signed_in_seconds_ago, expected_status
):
    # auth_time is the original sign-in, kept in tokens refreshed later
    verify_id_token.result = {**VALID_CLAIMS, "auth_time": int(time.time()) - signed_in_seconds_ago}

    # A missing caregiver: 404 means the recent sign-in check let the request through
    response = await client.delete(f"{PROTECTED_URL}{uuid4()}", headers=AUTH_HEADER)

    assert response.status_code == expected_status


# The limit is RECENT_SIGN_IN plus CLOCK_SKEW_SECONDS; the cases keep a margin of
# 10 s from it so a slow test run cannot flip them
RECENT_SIGN_IN_LIMIT = security.RECENT_SIGN_IN + timedelta(seconds=security.CLOCK_SKEW_SECONDS)


@pytest.mark.parametrize(
    ("signed_in_ago", "accepted"),
    [
        (timedelta(0), True),
        (RECENT_SIGN_IN_LIMIT - timedelta(seconds=10), True),
        (RECENT_SIGN_IN_LIMIT + timedelta(seconds=10), False),
        (timedelta(days=30), False),
        # The token issuer's clock may be slightly ahead of ours
        (-timedelta(seconds=30), True),
    ],
    ids=["just-now", "just-inside-limit", "just-past-limit", "month-old", "slightly-in-future"],
)
async def test_get_recently_signed_in_user_limit(signed_in_ago, accepted):
    user = security.FirebaseUser(
        uid="firebase-uid",
        email="anna.nowak@example.com",
        name="Anna Nowak",
        email_verified=True,
        auth_time=datetime.now(timezone.utc) - signed_in_ago,
    )

    if accepted:
        assert await security.get_recently_signed_in_user(user) is user
    else:
        with pytest.raises(HTTPException) as exc_info:
            await security.get_recently_signed_in_user(user)
        assert exc_info.value.status_code == 401
        assert exc_info.value.detail == "Recent login required"
        assert exc_info.value.headers == {"WWW-Authenticate": "Bearer"}


# ============================================================
# CAREGIVER ACCOUNT (get_current_caregiver)
# ============================================================

CAREGIVER_ONLY_URL = "/api/v1/seniors/"
SENIOR_PAYLOAD = {"first_name": "Jan", "last_name": "Kowalski", "sex": "FEMALE"}


async def test_caregiver_is_found_by_uid_from_token(client, verify_id_token):
    caregiver = (await client.post(PROTECTED_URL, headers=AUTH_HEADER)).json()

    response = await client.post(CAREGIVER_ONLY_URL, headers=AUTH_HEADER, json=SENIOR_PAYLOAD)

    assert response.status_code == 201
    assert response.json()["caregiver_id"] == caregiver["id"]


async def test_valid_token_without_caregiver_account_returns_403(client, db, verify_id_token):
    await client.post(PROTECTED_URL, headers=AUTH_HEADER)
    verify_id_token.result = {**VALID_CLAIMS, "uid": "another-firebase-uid"}

    response = await client.post(CAREGIVER_ONLY_URL, headers=AUTH_HEADER, json=SENIOR_PAYLOAD)

    assert response.status_code == 403
    assert response.json()["detail"] == "Caregiver not registered"


@pytest.mark.parametrize(
    ("claims", "expected_status"),
    [
        ({**VALID_CLAIMS, "firebase": {"sign_in_provider": "custom"}}, 403),
        ({**VALID_CLAIMS, "email_verified": False}, 403),
        ({**PASSWORD_CLAIMS, "email_verified": False}, 403),
        ({key: value for key, value in VALID_CLAIMS.items() if key != "auth_time"}, 401),
    ],
    ids=["custom-token", "unverified-email", "unverified-email-and-password", "no-auth-time"],
)
async def test_caregiver_account_still_needs_valid_caregiver_token(
    client, verify_id_token, claims, expected_status
):
    # Same uid as a registered caregiver, but the token itself is not accepted
    await client.post(PROTECTED_URL, headers=AUTH_HEADER)
    verify_id_token.result = claims

    response = await client.post(CAREGIVER_ONLY_URL, headers=AUTH_HEADER, json=SENIOR_PAYLOAD)

    assert response.status_code == expected_status


# ============================================================
# SENIOR'S PHONE (get_current_senior, get_principal)
# ============================================================

def senior_claims(senior_id: str) -> dict:
    """Claims of an ID token the phone gets after signInWithCustomToken."""
    return {
        "uid": f"senior:{senior_id}",
        "auth_time": int(time.time()),
        "firebase": {"sign_in_provider": "custom"},
    }


async def create_senior_as_caregiver(client) -> dict:
    await client.post(PROTECTED_URL, headers=AUTH_HEADER)
    response = await client.post(CAREGIVER_ONLY_URL, headers=AUTH_HEADER, json=SENIOR_PAYLOAD)
    return response.json()


async def test_senior_token_is_accepted_where_seniors_may_read(client, verify_id_token):
    senior = await create_senior_as_caregiver(client)
    verify_id_token.result = senior_claims(senior["id"])

    response = await client.get(f"{CAREGIVER_ONLY_URL}{senior['id']}", headers=AUTH_HEADER)

    assert response.status_code == 200
    assert response.json()["id"] == senior["id"]
    # Verified like a caregiver's token, revocation included (re-pairing signs the old phone out)
    _, kwargs = verify_id_token.calls[-1]
    assert kwargs["check_revoked"] is True


async def test_senior_token_is_refused_by_caregiver_endpoints(client, verify_id_token):
    senior = await create_senior_as_caregiver(client)
    verify_id_token.result = senior_claims(senior["id"])

    create_response = await client.post(CAREGIVER_ONLY_URL, headers=AUTH_HEADER, json=SENIOR_PAYLOAD)
    register_response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert create_response.status_code == 403
    # A senior cannot become a caregiver either
    assert register_response.status_code == 403
    # The sign-in method is checked first, so the senior is not told about an email
    assert create_response.json()["detail"] == "Sign-in method not allowed"
    assert register_response.json()["detail"] == "Sign-in method not allowed"


@pytest.mark.parametrize(
    ("claims", "expected_status", "expected_detail"),
    [
        # A caregiver's sign-in method, but no caregiver has this uid
        (
            {"firebase": {"sign_in_provider": "password"}, "email_verified": True},
            403,
            "Caregiver not registered",
        ),
        # Not a senior's token, so the caregiver checks apply (and fail on the sign-in method)
        ({"firebase": {"sign_in_provider": "anonymous"}}, 403, "Sign-in method not allowed"),
        ({"firebase": {}}, 403, "Sign-in method not allowed"),
        ({"auth_time": None}, 401, "Invalid token"),
    ],
    ids=["password", "anonymous", "no-provider", "no-auth-time"],
)
async def test_other_tokens_are_refused_where_seniors_may_read(
    client, verify_id_token, claims, expected_status, expected_detail
):
    # The senior's own uid, but not a token from POST /pairing/claim
    senior = await create_senior_as_caregiver(client)
    verify_id_token.result = {**senior_claims(senior["id"]), **claims}

    response = await client.get(f"{CAREGIVER_ONLY_URL}{senior['id']}", headers=AUTH_HEADER)

    assert response.status_code == expected_status
    assert response.json()["detail"] == expected_detail


@pytest.mark.parametrize("provider", ["google.com", "password", "anonymous", None])
async def test_get_current_senior_accepts_only_custom_tokens(client, db, verify_id_token, provider):
    # Not used on its own by an endpoint yet, so checked directly
    senior = await create_senior_as_caregiver(client)
    claims = {**senior_claims(senior["id"]), "firebase": {"sign_in_provider": provider}}
    token = security.VerifiedToken(claims=claims, auth_time=datetime.now(timezone.utc))

    with pytest.raises(HTTPException) as exc_info:
        await security.get_current_senior(token, db)

    assert exc_info.value.status_code == 403
    assert exc_info.value.detail == "Sign-in method not allowed"


async def test_get_current_senior_returns_the_senior(client, db, verify_id_token):
    senior = await create_senior_as_caregiver(client)
    token = security.VerifiedToken(
        claims=senior_claims(senior["id"]), auth_time=datetime.now(timezone.utc)
    )

    assert str((await security.get_current_senior(token, db)).id) == senior["id"]


async def test_revoked_senior_token_returns_401(client, verify_id_token):
    # What the old phone gets after the senior is paired with a new one
    senior = await create_senior_as_caregiver(client)
    verify_id_token.result = auth.RevokedIdTokenError("Token revoked")

    response = await client.get(f"{CAREGIVER_ONLY_URL}{senior['id']}", headers=AUTH_HEADER)

    assert response.status_code == 401


# ============================================================
# FIREBASE CREDENTIALS PATH
# ============================================================

def test_relative_credentials_path_is_resolved_against_repository_root():
    config = Settings(FIREBASE_CREDENTIALS_PATH="./secrets/firebase-key.json")

    assert config.FIREBASE_CREDENTIALS_PATH == (ROOT_DIR / "secrets" / "firebase-key.json").resolve()


def test_absolute_credentials_path_is_kept():
    # The path the key is mounted at in the Docker container (on the drive of the repository on Windows)
    absolute = Path(ROOT_DIR.anchor, "run", "secrets", "firebase-credentials.json")

    config = Settings(FIREBASE_CREDENTIALS_PATH=str(absolute))

    assert config.FIREBASE_CREDENTIALS_PATH == absolute


# ============================================================
# CORS
# ============================================================

async def test_cors_allows_caregiver_panel_origin(client):
    origin = settings.CORS_ORIGINS[0]

    response = await client.options(
        PROTECTED_URL,
        headers={
            "Origin": origin,
            "Access-Control-Request-Method": "POST",
            "Access-Control-Request-Headers": "Authorization",
        },
    )

    assert response.status_code == 200
    assert response.headers["Access-Control-Allow-Origin"] == origin
    assert "authorization" in response.headers["Access-Control-Allow-Headers"].lower()


async def test_cors_rejects_unknown_origin(client):
    response = await client.options(
        PROTECTED_URL,
        headers={
            "Origin": "https://evil.example.com",
            "Access-Control-Request-Method": "POST",
        },
    )

    assert "Access-Control-Allow-Origin" not in response.headers
