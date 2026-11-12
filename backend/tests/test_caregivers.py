import logging
from datetime import datetime, timedelta, timezone
from uuid import UUID, uuid4

import pytest
from firebase_admin import auth, exceptions
from sqlalchemy import func, select
from sqlalchemy.exc import IntegrityError, OperationalError

from app.models import Caregiver, Senior
from app.schemas.caregiver import CaregiverResponse
from app.services import caregiver_service
from app.services.caregiver_service import split_full_name

URL = "/api/v1/caregivers/"


async def load_caregiver(db, caregiver_id: str) -> dict | None:
    """Read a caregiver straight from the database, as the API would return it."""
    db.expire_all()
    caregiver = await db.get(Caregiver, UUID(caregiver_id))
    if caregiver is None:
        return None
    return CaregiverResponse.model_validate(caregiver).model_dump(mode="json")


# ============================================================
# CREATE (first login)
# ============================================================

async def test_create_caregiver_without_token_returns_401(client):
    response = await client.post(URL)

    assert response.status_code == 401
    assert response.headers["WWW-Authenticate"] == "Bearer"


async def test_create_caregiver_from_token_claims(client, db, sign_in):
    sign_in(uid="uid-anna", name="Anna Maria Nowak", email="Anna.Nowak@Example.COM")

    response = await client.post(URL)

    assert response.status_code == 201
    body = response.json()
    assert response.headers["Location"] == f"{URL}{body['id']}"
    assert body["first_name"] == "Anna Maria"
    assert body["last_name"] == "Nowak"
    assert body["email"] == "anna.nowak@example.com"
    assert "firebase_uid" not in body

    stored = await db.scalar(select(Caregiver).where(Caregiver.id == body["id"]))
    assert stored.firebase_uid == "uid-anna"


async def test_create_caregiver_again_returns_existing_with_200(client, db, sign_in):
    sign_in()
    first = await client.post(URL)

    # A changed name in Google does not overwrite the stored caregiver
    sign_in(name="Maria Lis")
    second = await client.post(URL)

    assert first.status_code == 201
    assert second.status_code == 200
    assert "Location" not in second.headers
    assert second.json() == first.json()
    assert await db.scalar(select(func.count()).select_from(Caregiver)) == 1


async def test_create_caregiver_on_simultaneous_first_logins_returns_existing(
    client, db, make_caregiver, sign_in, monkeypatch
):
    # Simulates two first logins at once: the lookup misses the caregiver that the other
    # request has just created, so the insert hits the unique firebase_uid
    user = sign_in()
    existing = await make_caregiver(firebase_uid=user.uid)

    real_lookup = caregiver_service.get_caregiver_by_firebase_uid
    lookups = 0

    async def lookup_missing_first_time(db, firebase_uid):
        nonlocal lookups
        lookups += 1
        return None if lookups == 1 else await real_lookup(db, firebase_uid)

    monkeypatch.setattr(caregiver_service, "get_caregiver_by_firebase_uid", lookup_missing_first_time)

    response = await client.post(URL)

    assert response.status_code == 200
    assert "Location" not in response.headers
    assert response.json() == existing
    assert lookups == 2
    assert await db.scalar(select(func.count()).select_from(Caregiver)) == 1


async def test_create_caregiver_ignores_request_body(client, db, sign_in):
    # Identity comes only from the verified token, never from the client
    sign_in(uid="uid-anna", email="anna@example.com")

    response = await client.post(
        URL,
        json={"first_name": "Eve", "last_name": "Hacker", "email": "eve@example.com"},
    )

    assert response.status_code == 201
    assert response.json()["email"] == "anna@example.com"
    assert response.json()["first_name"] == "Anna"


async def test_create_caregiver_without_name_leaves_names_empty(client, sign_in):
    sign_in(name=None)

    response = await client.post(URL)

    assert response.status_code == 201
    assert response.json()["first_name"] == ""
    assert response.json()["last_name"] == ""


async def test_create_caregiver_without_email_returns_403(client, db, sign_in):
    sign_in(email=None)

    response = await client.post(URL)

    assert response.status_code == 403
    assert await db.scalar(select(func.count()).select_from(Caregiver)) == 0


async def test_create_caregiver_email_taken_by_other_account_returns_409(
    client, make_caregiver, sign_in
):
    await make_caregiver(email="anna@example.com", firebase_uid="other-uid")
    sign_in(uid="new-uid", email="ANNA@example.com")

    response = await client.post(URL)

    assert response.status_code == 409


@pytest.mark.parametrize(
    ("full_name", "expected"),
    [
        (None, ("", "")),
        ("", ("", "")),
        ("   ", ("", "")),
        ("Anna", ("Anna", "")),
        ("Anna Nowak", ("Anna", "Nowak")),
        ("  Anna   Maria  Nowak ", ("Anna Maria", "Nowak")),
        ("A" * 150 + " Nowak", ("A" * 100, "Nowak")),
        ("Anna " + "N" * 150, ("Anna", "N" * 100)),
    ],
    ids=[
        "missing",
        "empty",
        "whitespace",
        "single-word",
        "first-and-last",
        "two-first-names-extra-spaces",
        "first-name-truncated",
        "last-name-truncated",
    ],
)
def test_split_full_name(full_name, expected):
    assert split_full_name(full_name) == expected


# ============================================================
# GET
# ============================================================

async def test_get_own_caregiver(client, make_caregiver, sign_in):
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid)

    response = await client.get(f"{URL}{caregiver['id']}")

    assert response.status_code == 200
    assert response.json() == caregiver


async def test_get_caregiver_registered_on_login(client, sign_in):
    # The flow of the caregiver panel: register on login, then read the data by id
    sign_in(name="Anna Nowak")
    caregiver_id = (await client.post(URL)).json()["id"]

    response = await client.get(f"{URL}{caregiver_id}")

    assert response.status_code == 200
    assert response.json()["first_name"] == "Anna"
    assert response.json()["last_name"] == "Nowak"


async def test_get_caregiver_without_token_returns_401(client, make_caregiver):
    caregiver = await make_caregiver()

    response = await client.get(f"{URL}{caregiver['id']}")

    assert response.status_code == 401
    assert response.headers["WWW-Authenticate"] == "Bearer"


async def test_get_other_caregiver_returns_404(client, make_caregiver, sign_in):
    # The same answer as for a missing id, so it is not revealed that the id exists
    other = await make_caregiver(firebase_uid="other-uid")
    sign_in(uid="my-uid")

    response = await client.get(f"{URL}{other['id']}")

    assert response.status_code == 404
    assert response.json() == {"detail": "Caregiver not found"}


async def test_get_caregiver_not_found_returns_404(client, sign_in):
    sign_in()

    response = await client.get(f"{URL}{uuid4()}")

    assert response.status_code == 404


async def test_get_caregiver_invalid_id_returns_422(client, sign_in):
    sign_in()

    response = await client.get(f"{URL}not-a-uuid")

    assert response.status_code == 422


# ============================================================
# LIST
# ============================================================

async def test_list_of_all_caregivers_does_not_exist(client, make_caregiver, sign_in):
    # It would show every caregiver's name and email to anyone
    user = sign_in()
    await make_caregiver(firebase_uid=user.uid)

    response = await client.get(URL)

    assert response.status_code == 405


# ============================================================
# UPDATE
# ============================================================

async def test_update_caregiver_changes_only_sent_fields(client, db, make_caregiver, sign_in):
    user = sign_in()
    caregiver = await make_caregiver(first_name="Anna", last_name="Nowak", firebase_uid=user.uid)

    response = await client.patch(f"{URL}{caregiver['id']}", json={"first_name": "Maria"})

    assert response.status_code == 200
    body = response.json()
    assert body["first_name"] == "Maria"
    assert body["last_name"] == "Nowak"
    assert body["email"] == caregiver["email"]

    # Change is persisted
    stored = await load_caregiver(db, caregiver["id"])
    assert stored["first_name"] == "Maria"


async def test_update_caregiver_fills_in_missing_last_name(client, sign_in):
    # A single-word Google name leaves the last name empty on the first login
    sign_in(name="Anna")
    caregiver_id = (await client.post(URL)).json()["id"]

    response = await client.patch(f"{URL}{caregiver_id}", json={"last_name": "Nowak"})

    assert response.status_code == 200
    assert response.json()["last_name"] == "Nowak"


async def test_new_caregiver_has_no_phone_number(client, sign_in):
    sign_in()

    response = await client.post(URL)

    assert response.json()["phone_number"] is None


@pytest.mark.parametrize(
    ("sent", "stored"),
    [
        ("+48600100200", "+48600100200"),
        ("+48 600 100 200", "+48600100200"),
        ("600-100-200", "600100200"),
        ("(22) 123.45.67", "221234567"),
    ],
)
async def test_update_caregiver_phone_number(client, db, make_caregiver, sign_in, sent, stored):
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid)

    response = await client.patch(f"{URL}{caregiver['id']}", json={"phone_number": sent})

    assert response.status_code == 200
    assert response.json()["phone_number"] == stored
    assert (await load_caregiver(db, caregiver["id"]))["phone_number"] == stored


async def test_update_caregiver_phone_number_to_null_removes_it(client, db, make_caregiver, sign_in):
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid, phone_number="+48600100200")

    response = await client.patch(f"{URL}{caregiver['id']}", json={"phone_number": None})

    assert response.status_code == 200
    assert response.json()["phone_number"] is None
    assert (await load_caregiver(db, caregiver["id"]))["phone_number"] is None


@pytest.mark.parametrize(
    "phone_number",
    ["", "abc", "123456", "1234567890123456", "600+100200", "+48 600 100 200 300 400", "+"],
    ids=["empty", "letters", "too-short", "too-long", "plus-inside", "too-long-with-spaces", "plus-only"],
)
async def test_update_caregiver_invalid_phone_number_returns_422(
    client, db, make_caregiver, sign_in, phone_number
):
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid)

    response = await client.patch(f"{URL}{caregiver['id']}", json={"phone_number": phone_number})

    assert response.status_code == 422
    assert await load_caregiver(db, caregiver["id"]) == caregiver


async def test_update_caregiver_does_not_need_recent_sign_in(client, make_caregiver, sign_in):
    # Only the irreversible delete asks for a fresh sign-in
    user = sign_in(auth_time=datetime.now(timezone.utc) - timedelta(days=30))
    caregiver = await make_caregiver(firebase_uid=user.uid)

    response = await client.patch(f"{URL}{caregiver['id']}", json={"first_name": "Maria"})

    assert response.status_code == 200


async def test_update_caregiver_without_token_returns_401(client, db, make_caregiver):
    caregiver = await make_caregiver()

    response = await client.patch(f"{URL}{caregiver['id']}", json={"first_name": "Maria"})

    assert response.status_code == 401
    assert response.headers["WWW-Authenticate"] == "Bearer"
    assert await load_caregiver(db, caregiver["id"]) == caregiver


async def test_update_other_caregiver_returns_404(client, db, make_caregiver, sign_in):
    # The same answer as for a missing id, so it is not revealed that the id exists
    other = await make_caregiver(firebase_uid="other-uid")
    sign_in(uid="my-uid")

    response = await client.patch(f"{URL}{other['id']}", json={"first_name": "Maria"})

    assert response.status_code == 404
    assert response.json() == {"detail": "Caregiver not found"}
    assert await load_caregiver(db, other["id"]) == other


@pytest.mark.parametrize(
    "payload",
    [
        {},
        {"first_name": None},
        {"last_name": None},
        {"first_name": ""},
        {"first_name": "   "},
        {"last_name": "N" * 101},
        # The email comes from the verified token and cannot be edited
        {"email": "new@example.com"},
        {"first_name": "Maria", "email": "new@example.com"},
    ],
    ids=[
        "empty-body",
        "null-first-name",
        "null-last-name",
        "empty-first-name",
        "whitespace-first-name",
        "last-name-too-long",
        "email",
        "name-with-email",
    ],
)
async def test_update_caregiver_invalid_payload_returns_422(
    client, db, make_caregiver, sign_in, payload
):
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid)

    response = await client.patch(f"{URL}{caregiver['id']}", json=payload)

    assert response.status_code == 422
    assert await load_caregiver(db, caregiver["id"]) == caregiver


async def test_update_caregiver_not_found_returns_404(client, sign_in):
    sign_in()

    response = await client.patch(f"{URL}{uuid4()}", json={"first_name": "Maria"})

    assert response.status_code == 404


# ============================================================
# DELETE
# ============================================================

async def test_delete_own_caregiver_also_deletes_firebase_account(
    client, db, make_caregiver, sign_in, firebase_auth
):
    user = sign_in(uid="my-uid")
    caregiver = await make_caregiver(firebase_uid=user.uid)

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204
    assert response.content == b""
    assert await load_caregiver(db, caregiver["id"]) is None
    assert firebase_auth.deleted_uids == ["my-uid"]


async def test_delete_caregiver_without_token_returns_401(
    client, db, make_caregiver, firebase_auth
):
    caregiver = await make_caregiver()

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 401
    assert response.headers["WWW-Authenticate"] == "Bearer"
    assert await load_caregiver(db, caregiver["id"]) == caregiver
    assert firebase_auth.deleted_uids == []


async def test_delete_caregiver_with_old_sign_in_returns_401(
    client, db, make_caregiver, sign_in, firebase_auth
):
    # A session kept alive by the refresh token is not enough for an irreversible action
    user = sign_in(auth_time=datetime.now(timezone.utc) - timedelta(minutes=30))
    caregiver = await make_caregiver(firebase_uid=user.uid)

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 401
    assert response.json() == {"detail": "Recent login required"}
    assert response.headers["WWW-Authenticate"] == "Bearer"
    assert await load_caregiver(db, caregiver["id"]) == caregiver
    assert firebase_auth.deleted_uids == []


async def test_delete_caregiver_with_sign_in_a_few_minutes_ago(
    client, make_caregiver, sign_in
):
    user = sign_in(auth_time=datetime.now(timezone.utc) - timedelta(minutes=4))
    caregiver = await make_caregiver(firebase_uid=user.uid)

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204


async def test_delete_other_caregiver_returns_404(
    client, db, make_caregiver, sign_in, firebase_auth
):
    # The same answer as for a missing id, so it is not revealed that the id exists
    other = await make_caregiver(firebase_uid="other-uid")
    sign_in(uid="my-uid")

    response = await client.delete(f"{URL}{other['id']}")

    assert response.status_code == 404
    assert response.json() == {"detail": "Caregiver not found"}
    assert await load_caregiver(db, other["id"]) == other
    assert firebase_auth.deleted_uids == []


async def test_delete_caregiver_not_found_returns_404(client, sign_in, firebase_auth):
    sign_in()

    response = await client.delete(f"{URL}{uuid4()}")

    assert response.status_code == 404
    assert firebase_auth.deleted_uids == []


async def count_seniors(db, senior_id: str) -> int:
    return await db.scalar(
        select(func.count()).select_from(Senior).where(Senior.id == UUID(senior_id))
    )


async def test_delete_caregiver_when_firebase_fails_keeps_data(
    client, db, make_caregiver, make_senior, sign_in, firebase_auth, caplog
):
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid)
    senior = await make_senior(caregiver_id=caregiver["id"])
    firebase_auth.errors["delete_user"] = exceptions.UnavailableError("Firebase is down: secret-detail")

    with caplog.at_level(logging.ERROR):
        response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 503
    assert response.json() == {"detail": "Authentication service unavailable"}
    # Rolled back: neither the caregiver nor the cascaded senior is gone
    assert await load_caregiver(db, caregiver["id"]) == caregiver
    assert await count_seniors(db, senior["id"]) == 1
    # Only the error type is logged, as in security.py
    assert "UnavailableError" in caplog.text
    assert "secret-detail" not in caplog.text


async def test_delete_caregiver_database_error_does_not_touch_firebase(
    client, db, make_caregiver, sign_in, firebase_auth, monkeypatch
):
    # The flush runs before Firebase, so a database error leaves the Firebase account alone
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid)

    async def failing_flush(*args, **kwargs):
        raise IntegrityError("DELETE FROM caregivers", {}, Exception("constraint"))

    monkeypatch.setattr(db, "flush", failing_flush)

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 409
    assert firebase_auth.deleted_uids == []
    monkeypatch.undo()
    assert await load_caregiver(db, caregiver["id"]) == caregiver


async def test_delete_caregiver_commit_failure_after_firebase_is_logged(
    db, make_caregiver, make_senior, firebase_auth, monkeypatch, caplog
):
    # The one case the order cannot cover: Firebase is gone, the data stays for manual cleanup
    caregiver = await make_caregiver(firebase_uid="my-uid")
    senior = await make_senior(caregiver_id=caregiver["id"])

    async def failing_commit():
        raise OperationalError("COMMIT", {}, Exception("connection lost"))

    monkeypatch.setattr(db, "commit", failing_commit)

    with caplog.at_level(logging.ERROR), pytest.raises(OperationalError):
        await caregiver_service.delete_caregiver(db, UUID(caregiver["id"]), "my-uid")

    assert firebase_auth.deleted_uids == [f"senior:{senior['id']}", "my-uid"]
    assert caregiver["id"] in caplog.text
    assert "my-uid" in caplog.text
    monkeypatch.undo()
    assert await load_caregiver(db, caregiver["id"]) == caregiver
    assert await count_seniors(db, senior["id"]) == 1


async def test_delete_caregiver_whose_firebase_account_is_already_gone(
    client, db, make_caregiver, sign_in, firebase_auth
):
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid)
    firebase_auth.errors["delete_user"] = auth.UserNotFoundError("No user record found")

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204
    assert await load_caregiver(db, caregiver["id"]) is None


async def test_delete_caregiver_also_deletes_their_seniors(
    client, db, make_caregiver, make_senior, sign_in
):
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid)
    senior = await make_senior(caregiver_id=caregiver["id"])
    other_senior = await make_senior()

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204
    db.expire_all()
    assert await db.get(Senior, UUID(senior["id"])) is None
    assert await db.get(Senior, UUID(other_senior["id"])) is not None


async def test_delete_caregiver_also_deletes_seniors_phone_accounts(
    client, make_caregiver, make_senior, sign_in, firebase_auth
):
    user = sign_in(uid="my-uid")
    caregiver = await make_caregiver(firebase_uid=user.uid)
    first = await make_senior(caregiver_id=caregiver["id"])
    second = await make_senior(caregiver_id=caregiver["id"])
    other_senior = await make_senior()

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204
    # The phones are signed out; another caregiver's senior keeps theirs
    assert sorted(firebase_auth.deleted_uids) == sorted(
        [f"senior:{first['id']}", f"senior:{second['id']}", "my-uid"]
    )
    assert f"senior:{other_senior['id']}" not in firebase_auth.deleted_uids


async def test_delete_caregiver_without_seniors_does_not_call_delete_users(
    client, make_caregiver, sign_in, firebase_auth
):
    user = sign_in(uid="my-uid")
    caregiver = await make_caregiver(firebase_uid=user.uid)

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204
    assert firebase_auth.delete_users_calls == []
    assert firebase_auth.deleted_uids == ["my-uid"]


@pytest.mark.parametrize("failure", ["reported", "raised"])
async def test_delete_caregiver_when_seniors_phone_accounts_fail_keeps_everything(
    client, db, make_caregiver, make_senior, sign_in, firebase_auth, caplog, failure
):
    user = sign_in(uid="my-uid")
    caregiver = await make_caregiver(firebase_uid=user.uid)
    senior = await make_senior(caregiver_id=caregiver["id"])
    if failure == "reported":
        firebase_auth.undeletable_uids = {f"senior:{senior['id']}"}
    else:
        firebase_auth.errors["delete_users"] = exceptions.UnavailableError("Firebase is down")

    with caplog.at_level(logging.ERROR):
        response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 503
    assert await load_caregiver(db, caregiver["id"]) == caregiver
    assert await count_seniors(db, senior["id"]) == 1
    # The phones go first, so the caregiver can still sign in and try again
    assert "my-uid" not in firebase_auth.deleted_uids


async def test_delete_caregiver_also_deletes_seniors_reminder_history(
    client, make_caregiver, make_senior, make_reminder_with_history, sign_in
):
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid)
    senior = await make_senior(caregiver_id=caregiver["id"])
    other_senior = await make_senior()
    count_remaining = await make_reminder_with_history(senior["id"])
    count_other = await make_reminder_with_history(other_senior["id"])

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204
    assert await count_remaining() == {"reminders": 0, "occurrences": 0, "alerts": 0}
    assert await count_other() == {"reminders": 1, "occurrences": 1, "alerts": 1}


async def test_delete_caregiver_leaves_no_data_behind(
    client, make_caregiver, make_senior, sign_in, fill_senior_data, make_push_subscription, count_rows_per_table
):
    user = sign_in()
    caregiver = await make_caregiver(firebase_uid=user.uid)
    other_caregiver = await make_caregiver()
    for owner in (caregiver, other_caregiver):
        senior = await make_senior(caregiver_id=owner["id"])
        await fill_senior_data(senior["id"])
        await make_push_subscription(owner["id"])
    before = await count_rows_per_table()
    # Every table has data, so a table missed by the delete would show up below
    assert all(before.values()), before

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204
    # Exactly the other caregiver's half is left
    assert await count_rows_per_table() == {table: count // 2 for table, count in before.items()}
