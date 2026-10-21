import hashlib
import logging
from datetime import datetime, timedelta, timezone
from uuid import UUID, uuid4

import pytest
from firebase_admin import auth, exceptions
from sqlalchemy import select, update

from app.core.security import get_verified_token
from app.main import app
from app.models import SeniorPairingCode
from app.services import pairing_service
from app.services.pairing_service import PAIRING_CODE_ALPHABET, PAIRING_CODE_LENGTH, PAIRING_CODE_TTL


def pairing_code_url(senior_id: str) -> str:
    return f"/api/v1/seniors/{senior_id}/pairing-code"


@pytest.fixture
async def caregiver(sign_in, make_caregiver) -> dict:
    """The registered caregiver the test's requests are sent as."""
    user = sign_in()
    return await make_caregiver(firebase_uid=user.uid)


@pytest.fixture
async def senior(caregiver, make_senior) -> dict:
    """A senior of the signed-in caregiver."""
    return await make_senior(caregiver["id"])


async def stored_codes(db) -> list[SeniorPairingCode]:
    db.expire_all()
    return list((await db.scalars(select(SeniorPairingCode))).all())


# ============================================================
# CREATE PAIRING CODE
# ============================================================

async def test_create_pairing_code(client, db, senior):
    before = datetime.now(timezone.utc)

    response = await client.post(pairing_code_url(senior["id"]))

    after = datetime.now(timezone.utc)
    assert response.status_code == 201
    body = response.json()
    assert set(body) == {"code", "expires_at"}

    code = body["code"]
    assert len(code) == PAIRING_CODE_LENGTH
    assert set(code) <= set(PAIRING_CODE_ALPHABET)

    expires_at = datetime.fromisoformat(body["expires_at"])
    assert before + PAIRING_CODE_TTL <= expires_at <= after + PAIRING_CODE_TTL

    [stored] = await stored_codes(db)
    assert stored.senior_id == UUID(senior["id"])
    assert stored.expires_at == expires_at


async def test_only_the_hash_of_the_code_is_stored(client, db, senior):
    code = (await client.post(pairing_code_url(senior["id"]))).json()["code"]

    [stored] = await stored_codes(db)
    assert stored.code_hash == hashlib.sha256(code.encode()).hexdigest()
    assert code not in stored.code_hash


async def test_pairing_code_is_not_cached(client, senior):
    response = await client.post(pairing_code_url(senior["id"]))

    assert response.headers["Cache-Control"] == "no-store"


async def test_new_pairing_code_replaces_the_previous_one(client, db, senior):
    first = (await client.post(pairing_code_url(senior["id"]))).json()["code"]
    second = (await client.post(pairing_code_url(senior["id"]))).json()["code"]

    assert first != second
    [stored] = await stored_codes(db)
    assert stored.code_hash == pairing_service.hash_pairing_code(second)


async def test_pairing_code_of_one_senior_keeps_the_others(client, db, caregiver, make_senior):
    first = await make_senior(caregiver["id"])
    second = await make_senior(caregiver["id"])

    first_code = (await client.post(pairing_code_url(first["id"]))).json()["code"]
    second_code = (await client.post(pairing_code_url(second["id"]))).json()["code"]

    codes = {stored.senior_id: stored.code_hash for stored in await stored_codes(db)}
    assert codes == {
        UUID(first["id"]): pairing_service.hash_pairing_code(first_code),
        UUID(second["id"]): pairing_service.hash_pairing_code(second_code),
    }


async def test_generated_codes_are_random():
    codes = {pairing_service.generate_pairing_code() for _ in range(1000)}

    assert len(codes) == 1000
    symbols = set("".join(codes))
    assert symbols == set(PAIRING_CODE_ALPHABET)
    # Written out here, not taken from the code: easy to type, nothing to misread
    assert symbols <= set("ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789")
    assert symbols.isdisjoint("0O1I")


# ============================================================
# CREATE PAIRING CODE - access
# ============================================================

async def test_create_pairing_code_without_token_returns_401(client, db, make_senior):
    senior = await make_senior()

    response = await client.post(pairing_code_url(senior["id"]))

    assert response.status_code == 401
    assert await stored_codes(db) == []


async def test_create_pairing_code_without_caregiver_account_returns_403(
    client, db, sign_in, make_senior
):
    senior = await make_senior()
    sign_in(uid="not-registered")

    response = await client.post(pairing_code_url(senior["id"]))

    assert response.status_code == 403
    assert await stored_codes(db) == []


async def test_create_pairing_code_for_someone_elses_senior_returns_404(
    client, db, caregiver, make_senior
):
    other_senior = await make_senior()

    response = await client.post(pairing_code_url(other_senior["id"]))

    assert response.status_code == 404
    assert response.json()["detail"] == "Senior not found"
    assert await stored_codes(db) == []


async def test_create_pairing_code_does_not_replace_someone_elses_code(
    client, db, sign_in, caregiver, make_caregiver, make_senior
):
    # The owner of the other senior creates a code, then our caregiver tries to replace it
    other_caregiver = await make_caregiver(firebase_uid="other-uid")
    other_senior = await make_senior(other_caregiver["id"])
    sign_in(uid="other-uid")
    other_code = (await client.post(pairing_code_url(other_senior["id"]))).json()["code"]

    sign_in()  # back to our caregiver
    response = await client.post(pairing_code_url(other_senior["id"]))

    assert response.status_code == 404
    [stored] = await stored_codes(db)
    assert stored.code_hash == pairing_service.hash_pairing_code(other_code)


async def test_create_pairing_code_for_missing_senior_returns_404(client, db, caregiver):
    response = await client.post(pairing_code_url(str(uuid4())))

    assert response.status_code == 404
    assert await stored_codes(db) == []


async def test_create_pairing_code_invalid_id_returns_422(client, caregiver):
    response = await client.post(pairing_code_url("not-a-uuid"))

    assert response.status_code == 422


async def test_pairing_code_does_not_need_recent_sign_in(client, sign_in, make_caregiver, make_senior):
    user = sign_in(auth_time=datetime.now(timezone.utc) - timedelta(days=30))
    caregiver = await make_caregiver(firebase_uid=user.uid)
    senior = await make_senior(caregiver["id"])

    response = await client.post(pairing_code_url(senior["id"]))

    assert response.status_code == 201


# ============================================================
# CREATE PAIRING CODE - collision
# ============================================================

async def test_code_used_by_another_senior_returns_409(client, db, monkeypatch, caregiver, make_senior):
    first = await make_senior(caregiver["id"])
    second = await make_senior(caregiver["id"])
    monkeypatch.setattr(pairing_service, "generate_pairing_code", lambda: "SAMECODE")
    await client.post(pairing_code_url(first["id"]))

    response = await client.post(pairing_code_url(second["id"]))

    assert response.status_code == 409
    [stored] = await stored_codes(db)
    assert stored.senior_id == UUID(first["id"])


async def test_same_code_twice_for_one_senior_is_fine(client, db, monkeypatch, senior):
    # The upsert replaces the senior's own row, so its unique hash does not clash with itself
    monkeypatch.setattr(pairing_service, "generate_pairing_code", lambda: "SAMECODE")

    first = await client.post(pairing_code_url(senior["id"]))
    second = await client.post(pairing_code_url(senior["id"]))

    assert (first.status_code, second.status_code) == (201, 201)
    [stored] = await stored_codes(db)
    assert stored.code_hash == pairing_service.hash_pairing_code("SAMECODE")


# ============================================================
# CLAIM PAIRING CODE
# ============================================================

CLAIM_URL = "/api/v1/pairing/claim"


async def new_code(client, senior: dict) -> str:
    response = await client.post(pairing_code_url(senior["id"]))
    assert response.status_code == 201, response.text
    return response.json()["code"]


def phone_uid(senior: dict) -> str:
    return f"senior:{senior['id']}"


async def test_claim_pairing_code(client, db, firebase_auth, senior):
    code = await new_code(client, senior)

    response = await client.post(CLAIM_URL, json={"code": code})

    assert response.status_code == 200
    assert response.json() == {
        "custom_token": f"custom-token-for-{phone_uid(senior)}",
        "senior_id": senior["id"],
    }
    assert response.headers["Cache-Control"] == "no-store"
    assert firebase_auth.custom_token_uids == [phone_uid(senior)]
    # The phone paired before (if any) is signed out
    assert firebase_auth.revoked_uids == [phone_uid(senior)]
    assert await stored_codes(db) == []


async def test_claim_sets_paired_at(client, senior):
    assert senior["paired_at"] is None
    code = await new_code(client, senior)
    before = datetime.now(timezone.utc)

    await client.post(CLAIM_URL, json={"code": code})

    after = datetime.now(timezone.utc)
    body = (await client.get(f"/api/v1/seniors/{senior['id']}")).json()
    assert before <= datetime.fromisoformat(body["paired_at"]) <= after


async def test_failed_claim_keeps_paired_at(client, firebase_auth, senior):
    code = await new_code(client, senior)
    firebase_auth.errors["create_custom_token"] = auth.TokenSignError("Failed to sign", None)

    await client.post(CLAIM_URL, json={"code": code})

    body = (await client.get(f"/api/v1/seniors/{senior['id']}")).json()
    assert body["paired_at"] is None


async def test_claim_needs_no_bearer_token(client, senior):
    code = await new_code(client, senior)
    app.dependency_overrides.pop(get_verified_token)

    response = await client.post(CLAIM_URL, json={"code": code})

    assert response.status_code == 200


async def test_claim_gives_the_senior_of_the_code(client, firebase_auth, caregiver, make_senior):
    first = await make_senior(caregiver["id"])
    second = await make_senior(caregiver["id"])
    await new_code(client, first)
    second_code = await new_code(client, second)

    response = await client.post(CLAIM_URL, json={"code": second_code})

    assert response.json()["senior_id"] == second["id"]
    assert firebase_auth.custom_token_uids == [phone_uid(second)]


@pytest.mark.parametrize(
    "typed",
    [str.lower, lambda code: f"{code[:4]}-{code[4:]}", lambda code: f"  {code[:4]} {code[4:]} "],
    ids=["lower-case", "dash", "spaces"],
)
async def test_claim_accepts_code_typed_by_hand(client, senior, typed):
    code = await new_code(client, senior)

    response = await client.post(CLAIM_URL, json={"code": typed(code)})

    assert response.status_code == 200


async def test_claim_with_the_same_code_twice_returns_400(client, firebase_auth, senior):
    code = await new_code(client, senior)
    await client.post(CLAIM_URL, json={"code": code})

    response = await client.post(CLAIM_URL, json={"code": code})

    assert response.status_code == 400
    assert response.json()["detail"] == "Invalid or expired code"
    assert firebase_auth.custom_token_uids == [phone_uid(senior)]


async def test_claim_with_wrong_code_returns_400(client, db, firebase_auth, senior):
    code = await new_code(client, senior)
    wrong = "AAAAAAAA" if code != "AAAAAAAA" else "BBBBBBBB"

    response = await client.post(CLAIM_URL, json={"code": wrong})

    assert response.status_code == 400
    assert response.json()["detail"] == "Invalid or expired code"
    assert firebase_auth.revoked_uids == firebase_auth.custom_token_uids == []
    # The real code still works
    assert len(await stored_codes(db)) == 1


async def test_claim_with_expired_code_returns_400(client, db, firebase_auth, senior):
    code = await new_code(client, senior)
    await db.execute(
        update(SeniorPairingCode).values(
            expires_at=datetime.now(timezone.utc) - timedelta(seconds=1)
        )
    )
    await db.commit()

    response = await client.post(CLAIM_URL, json={"code": code})

    assert response.status_code == 400
    assert response.json()["detail"] == "Invalid or expired code"
    assert firebase_auth.revoked_uids == firebase_auth.custom_token_uids == []


async def test_claim_with_replaced_code_returns_400(client, senior):
    old_code = await new_code(client, senior)
    new = await new_code(client, senior)

    assert (await client.post(CLAIM_URL, json={"code": old_code})).status_code == 400
    assert (await client.post(CLAIM_URL, json={"code": new})).status_code == 200


async def test_claim_code_of_deleted_senior_returns_400(client, senior):
    code = await new_code(client, senior)
    await client.delete(f"/api/v1/seniors/{senior['id']}")

    response = await client.post(CLAIM_URL, json={"code": code})

    assert response.status_code == 400


@pytest.mark.parametrize(
    "payload",
    [{}, {"code": ""}, {"code": "A" * 33}, {"code": None}, {"code": "ABCDEFGH", "senior_id": str(uuid4())}],
    ids=["missing", "empty", "too-long", "null", "extra-field"],
)
async def test_claim_invalid_payload_returns_422(client, firebase_auth, payload):
    response = await client.post(CLAIM_URL, json=payload)

    assert response.status_code == 422
    assert firebase_auth.custom_token_uids == []


async def test_first_pairing_with_no_firebase_user_yet(client, firebase_auth, senior):
    # The Firebase user is created only when the phone signs in, so there is nothing to revoke
    code = await new_code(client, senior)
    firebase_auth.errors["revoke_refresh_tokens"] = auth.UserNotFoundError("No user record found")

    response = await client.post(CLAIM_URL, json={"code": code})

    assert response.status_code == 200
    assert firebase_auth.custom_token_uids == [phone_uid(senior)]


@pytest.mark.parametrize(
    "call, error",
    [
        ("revoke_refresh_tokens", exceptions.UnavailableError("Firebase is down: secret-detail")),
        ("create_custom_token", auth.TokenSignError("Failed to sign: secret-detail", None)),
    ],
    ids=["revoke", "sign"],
)
async def test_claim_when_firebase_fails_keeps_the_code(
    client, db, firebase_auth, caplog, senior, call, error
):
    code = await new_code(client, senior)
    firebase_auth.errors[call] = error

    with caplog.at_level(logging.ERROR):
        response = await client.post(CLAIM_URL, json={"code": code})

    assert response.status_code == 503
    assert response.json()["detail"] == "Authentication service unavailable"
    assert type(error).__name__ in caplog.text
    assert "secret-detail" not in caplog.text
    assert len(await stored_codes(db)) == 1

    # Scanning the same code again works once Firebase is back
    firebase_auth.errors.clear()
    assert (await client.post(CLAIM_URL, json={"code": code})).status_code == 200
