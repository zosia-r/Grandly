import logging
from pathlib import Path

import pytest
from firebase_admin import auth, exceptions

from app.core import security
from app.core.config import ROOT_DIR, Settings, settings

# Any endpoint protected by get_firebase_user works here; this one needs no other data
PROTECTED_URL = "/api/v1/caregivers/"
AUTH_HEADER = {"Authorization": "Bearer some-id-token"}

VALID_CLAIMS = {
    "uid": "firebase-uid",
    "email": "anna.nowak@example.com",
    "name": "Anna Nowak",
    "email_verified": True,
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


@pytest.mark.parametrize(
    "claims",
    [
        {**VALID_CLAIMS, "email_verified": False},
        {key: value for key, value in VALID_CLAIMS.items() if key != "email_verified"},
    ],
    ids=["false", "missing"],
)
async def test_unverified_email_returns_403(client, verify_id_token, claims):
    verify_id_token.result = claims

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 403
    assert response.json()["detail"] == "Email address is not verified"


@pytest.mark.parametrize(
    "firebase_claim",
    [{"sign_in_provider": "password"}, {"sign_in_provider": "anonymous"}, {}],
    ids=["email-and-password", "anonymous", "missing"],
)
async def test_sign_in_provider_other_than_google_returns_403(client, verify_id_token, firebase_claim):
    verify_id_token.result = {**VALID_CLAIMS, "firebase": firebase_claim}

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 403
    assert response.json()["detail"] == "Sign-in method not allowed"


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
