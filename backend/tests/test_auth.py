import pytest
from firebase_admin import auth

from app.core import security
from app.core.config import settings

# Any endpoint protected by get_firebase_user works here; this one needs no other data
PROTECTED_URL = "/api/v1/caregivers/"
AUTH_HEADER = {"Authorization": "Bearer some-id-token"}

VALID_CLAIMS = {
    "uid": "firebase-uid",
    "email": "anna.nowak@example.com",
    "name": "Anna Nowak",
    "email_verified": True,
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
        ValueError("Wrong number of segments in token"),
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


async def test_unverified_email_returns_403(client, verify_id_token):
    verify_id_token.result = {**VALID_CLAIMS, "email_verified": False}

    response = await client.post(PROTECTED_URL, headers=AUTH_HEADER)

    assert response.status_code == 403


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
