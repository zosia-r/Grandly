import logging
from datetime import date, datetime, timedelta, timezone
from uuid import UUID, uuid4

import pytest
from firebase_admin import exceptions
from sqlalchemy import func, select
from sqlalchemy.exc import IntegrityError, OperationalError

from app.core.security import VerifiedToken, get_verified_token
from app.main import app
from app.models import Caregiver, Senior, SeniorPairingCode, WakeUp
from app.schemas.senior import SeniorResponse
from app.services import senior_service

URL = "/api/v1/seniors/"


@pytest.fixture
async def caregiver(sign_in, make_caregiver) -> dict:
    """The registered caregiver the test's requests are sent as."""
    user = sign_in()
    return await make_caregiver(firebase_uid=user.uid)


async def count_seniors(db) -> int:
    return await db.scalar(select(func.count()).select_from(Senior))


async def load_senior(db, senior_id: str) -> dict | None:
    """Read a senior straight from the database, as the API would return it."""
    db.expire_all()
    senior = await db.get(Senior, UUID(senior_id))
    if senior is None:
        return None
    return SeniorResponse.model_validate(senior).model_dump(mode="json")


# ============================================================
# CREATE
# ============================================================

async def test_create_senior(client, db, caregiver):
    response = await client.post(URL, json={"first_name": "Jan", "last_name": "Kowalski", "sex": "FEMALE"})

    assert response.status_code == 201
    body = response.json()
    assert body["first_name"] == "Jan"
    assert body["last_name"] == "Kowalski"
    assert body["caregiver_id"] == caregiver["id"]
    assert body["timezone"] == "Europe/Warsaw"
    assert body["wake_up_alert_time"] is None
    assert body["sex"] == "FEMALE"
    assert "id" in body

    stored = await db.get(Senior, UUID(body["id"]))
    assert str(stored.caregiver_id) == caregiver["id"]


async def test_create_senior_without_token_returns_401(client, db, make_caregiver):
    await make_caregiver()

    response = await client.post(URL, json={"first_name": "Jan", "last_name": "Kowalski", "sex": "FEMALE"})

    assert response.status_code == 401
    assert await count_seniors(db) == 0


async def test_create_senior_without_caregiver_account_returns_403(client, db, sign_in, make_caregiver):
    # Signed in to Firebase, but POST /caregivers/ was never called for this user
    await make_caregiver(firebase_uid="someone-else")
    sign_in(uid="not-registered")

    response = await client.post(URL, json={"first_name": "Jan", "last_name": "Kowalski", "sex": "FEMALE"})

    assert response.status_code == 403
    assert response.json()["detail"] == "Caregiver not registered"
    assert await count_seniors(db) == 0


async def test_create_senior_is_added_to_the_signed_in_caregiver(
    client, db, sign_in, make_caregiver
):
    first = await make_caregiver(firebase_uid="first-uid")
    second = await make_caregiver(firebase_uid="second-uid")

    sign_in(uid="second-uid")
    response = await client.post(URL, json={"first_name": "Jan", "last_name": "Kowalski", "sex": "FEMALE"})

    assert response.status_code == 201
    assert response.json()["caregiver_id"] == second["id"]
    assert response.json()["caregiver_id"] != first["id"]


@pytest.mark.parametrize("whose", ["own", "other", "unknown", "invalid"])
async def test_create_senior_with_caregiver_id_in_body_returns_422(
    client, db, caregiver, make_caregiver, whose
):
    # The caregiver comes only from the token, so nobody can add a senior to someone else
    other = await make_caregiver()
    caregiver_id = {
        "own": caregiver["id"],
        "other": other["id"],
        "unknown": str(uuid4()),
        "invalid": "not-a-uuid",
    }[whose]

    response = await client.post(
        URL,
        json={"first_name": "Jan", "last_name": "Kowalski", "sex": "FEMALE", "caregiver_id": caregiver_id},
    )

    assert response.status_code == 422
    assert await count_seniors(db) == 0


async def test_create_senior_with_wake_up_alert_time(client, caregiver):
    response = await client.post(
        URL,
        json={"first_name": "Jan", "last_name": "Kowalski", "sex": "FEMALE", "wake_up_alert_time": "10:00"},
    )

    assert response.status_code == 201
    assert response.json()["wake_up_alert_time"] == "10:00:00"


@pytest.mark.parametrize("wake_up_alert_time", ["25:00", "10am", "tomorrow"])
async def test_create_senior_invalid_wake_up_alert_time_returns_422(
    client, caregiver, wake_up_alert_time
):
    response = await client.post(
        URL,
        json={
            "first_name": "Jan",
            "last_name": "Kowalski",
            "sex": "FEMALE",
            "wake_up_alert_time": wake_up_alert_time,
        },
    )

    assert response.status_code == 422


async def test_create_senior_with_timezone(client, caregiver):
    response = await client.post(
        URL,
        json={"first_name": "Jan", "last_name": "Kowalski", "sex": "FEMALE", "timezone": "America/New_York"},
    )

    assert response.status_code == 201
    assert response.json()["timezone"] == "America/New_York"


@pytest.mark.parametrize(
    "timezone",
    ["Warsaw", "Mars/Olympus", "", "../etc/passwd"],
    ids=["city-only", "unknown", "empty", "path"],
)
async def test_create_senior_invalid_timezone_returns_422(client, caregiver, timezone):
    response = await client.post(
        URL,
        json={"first_name": "Jan", "last_name": "Kowalski", "sex": "FEMALE", "timezone": timezone},
    )

    assert response.status_code == 422


async def test_create_senior_strips_names(client, caregiver):
    response = await client.post(URL, json={"first_name": "  Jan ", "last_name": " Kowalski  ", "sex": "FEMALE"})

    assert response.status_code == 201
    assert response.json()["first_name"] == "Jan"
    assert response.json()["last_name"] == "Kowalski"


@pytest.mark.parametrize(
    "payload",
    [
        {"first_name": "", "last_name": "Kowalski", "sex": "FEMALE"},
        {"first_name": "   ", "last_name": "Kowalski", "sex": "FEMALE"},
        {"first_name": "Jan", "last_name": "", "sex": "FEMALE"},
        {"first_name": "J" * 101, "last_name": "Kowalski", "sex": "FEMALE"},
        {"first_name": "Jan", "last_name": "K" * 101, "sex": "FEMALE"},
        {"last_name": "Kowalski", "sex": "FEMALE"},
        {"first_name": "Jan", "sex": "FEMALE"},
        {"first_name": "Jan", "last_name": "Kowalski"},
        {"first_name": "Jan", "last_name": "Kowalski", "sex": None},
    ],
    ids=[
        "empty-first-name",
        "whitespace-first-name",
        "empty-last-name",
        "first-name-too-long",
        "last-name-too-long",
        "missing-first-name",
        "missing-last-name",
        "missing-sex",
        "null-sex",
    ],
)
async def test_create_senior_invalid_payload_returns_422(client, db, caregiver, payload):
    response = await client.post(URL, json=payload)

    assert response.status_code == 422
    assert await count_seniors(db) == 0


# ============================================================
# GET
# ============================================================

async def test_caregiver_gets_own_senior(client, caregiver, make_senior):
    senior = await make_senior(caregiver["id"])

    response = await client.get(f"{URL}{senior['id']}")

    assert response.status_code == 200
    assert response.json() == senior


async def test_senior_gets_themselves(client, make_senior, sign_in_senior):
    senior = await make_senior()
    sign_in_senior(senior["id"])

    response = await client.get(f"{URL}{senior['id']}")

    assert response.status_code == 200
    assert response.json() == senior


async def test_senior_sees_the_phone_number_of_their_caregiver(client, make_caregiver, make_senior, sign_in_senior):
    caregiver = await make_caregiver(phone_number="+48600100200")
    senior = await make_senior(caregiver["id"])
    sign_in_senior(senior["id"])

    response = await client.get(f"{URL}{senior['id']}")

    assert response.status_code == 200
    assert response.json()["caregiver_phone"] == "+48600100200"


async def test_caregiver_phone_is_null_when_the_caregiver_gave_none(client, make_senior, sign_in_senior):
    senior = await make_senior()
    sign_in_senior(senior["id"])

    response = await client.get(f"{URL}{senior['id']}")

    assert response.json()["caregiver_phone"] is None


async def test_seniors_of_a_caregiver_carry_the_caregivers_phone_number(client, make_caregiver, make_senior, as_caregiver):
    caregiver = await make_caregiver(phone_number="+48600100200")
    created = await make_senior(caregiver["id"])
    async with as_caregiver(caregiver["id"]):
        listed = await client.get(URL)
        updated = await client.patch(f"{URL}{created['id']}", json={"first_name": "Adam"})

    assert created["caregiver_phone"] == "+48600100200"
    assert [item["caregiver_phone"] for item in listed.json()["items"]] == ["+48600100200"]
    assert updated.json()["caregiver_phone"] == "+48600100200"


async def test_get_senior_without_token_returns_401(client, make_senior):
    senior = await make_senior()

    response = await client.get(f"{URL}{senior['id']}")

    assert response.status_code == 401


async def test_caregiver_gets_404_for_someone_elses_senior(client, caregiver, make_senior):
    other_senior = await make_senior()

    response = await client.get(f"{URL}{other_senior['id']}")

    assert response.status_code == 404
    assert response.json()["detail"] == "Senior not found"


async def test_senior_gets_404_for_another_senior(client, caregiver, make_senior, sign_in_senior):
    # Even a senior of the same caregiver
    senior = await make_senior(caregiver["id"])
    other_senior = await make_senior(caregiver["id"])
    sign_in_senior(senior["id"])

    response = await client.get(f"{URL}{other_senior['id']}")

    assert response.status_code == 404
    assert response.json()["detail"] == "Senior not found"


async def test_get_senior_without_caregiver_account_returns_403(client, sign_in, make_senior):
    senior = await make_senior()
    sign_in(uid="not-registered")

    response = await client.get(f"{URL}{senior['id']}")

    assert response.status_code == 403
    assert response.json()["detail"] == "Caregiver not registered"


async def test_get_senior_still_checks_caregiver_email(client, sign_in, make_caregiver, make_senior):
    # The caregiver's own senior, but the same token is refused by the caregiver endpoints
    caregiver = await make_caregiver(firebase_uid="firebase-uid")
    senior = await make_senior(caregiver["id"])
    sign_in(email_verified=False)

    response = await client.get(f"{URL}{senior['id']}")

    assert response.status_code == 403
    assert response.json()["detail"] == "Email address is not verified"


async def test_deleted_senior_phone_gets_401(client, db, make_senior, sign_in_senior):
    senior = await make_senior()
    await db.delete(await db.get(Senior, UUID(senior["id"])))
    await db.commit()
    sign_in_senior(senior["id"])

    response = await client.get(f"{URL}{senior['id']}")

    assert response.status_code == 401
    assert response.json()["detail"] == "Invalid token"


@pytest.mark.parametrize(
    "uid_of",
    [
        lambda senior_id: senior_id,
        lambda senior_id: f"senior:{senior_id.upper()}",
        lambda senior_id: f"senior:{senior_id.replace('-', '')}",
        lambda senior_id: f"Senior:{senior_id}",
        lambda senior_id: f"senior:{senior_id}x",
        lambda senior_id: "senior:",
        lambda senior_id: "firebase-uid",
    ],
    ids=["no-prefix", "upper-case", "no-dashes", "prefix-case", "trailing", "empty-id", "caregiver-uid"],
)
async def test_senior_token_with_unexpected_uid_returns_401(
    client, caregiver, make_senior, sign_in_senior, uid_of
):
    # Custom tokens with any other uid were not issued by POST /pairing/claim
    senior = await make_senior(caregiver["id"])
    sign_in_senior(senior["id"], uid=uid_of(senior["id"]))

    response = await client.get(f"{URL}{senior['id']}")

    assert response.status_code == 401


async def test_get_senior_not_found_returns_404(client, caregiver):
    response = await client.get(f"{URL}{uuid4()}")

    assert response.status_code == 404


async def test_get_senior_invalid_id_returns_422(client, caregiver):
    response = await client.get(f"{URL}not-a-uuid")

    assert response.status_code == 422


# ============================================================
# LIST
# ============================================================

async def test_list_seniors_empty(client, caregiver, make_senior):
    # Seniors of other caregivers do not count
    await make_senior()

    response = await client.get(URL)

    assert response.status_code == 200
    assert response.json() == {
        "items": [],
        "total": 0,
        "page": 1,
        "limit": 20,
        "total_pages": 0,
    }


async def test_list_seniors_returns_only_own_seniors(client, caregiver, make_caregiver, make_senior):
    other_caregiver = await make_caregiver()
    await make_senior(caregiver["id"], last_name="Kowalski")
    await make_senior(other_caregiver["id"], last_name="Zielinski")
    await make_senior(caregiver["id"], last_name="Wisniewski")

    response = await client.get(URL)

    assert response.status_code == 200
    body = response.json()
    assert [s["last_name"] for s in body["items"]] == ["Kowalski", "Wisniewski"]
    assert all(s["caregiver_id"] == caregiver["id"] for s in body["items"])
    assert body["total"] == 2
    assert body["total_pages"] == 1


@pytest.mark.parametrize("whose", ["other", "unknown", "invalid"])
async def test_list_seniors_ignores_caregiver_id_parameter(
    client, caregiver, make_caregiver, make_senior, whose
):
    # The old filter must not give access to someone else's seniors
    other_caregiver = await make_caregiver()
    await make_senior(caregiver["id"], last_name="Kowalski")
    await make_senior(other_caregiver["id"], last_name="Zielinski")
    caregiver_id = {"other": other_caregiver["id"], "unknown": str(uuid4()), "invalid": "not-a-uuid"}[whose]

    response = await client.get(URL, params={"caregiver_id": caregiver_id})

    assert response.status_code == 200
    assert [s["last_name"] for s in response.json()["items"]] == ["Kowalski"]


async def test_list_seniors_without_token_returns_401(client, make_senior):
    await make_senior()

    response = await client.get(URL)

    assert response.status_code == 401


async def test_list_seniors_without_caregiver_account_returns_403(client, sign_in, make_senior):
    await make_senior()
    sign_in(uid="not-registered")

    response = await client.get(URL)

    assert response.status_code == 403
    assert response.json()["detail"] == "Caregiver not registered"


async def test_list_seniors_refuses_senior_token(client, make_senior, sign_in_senior):
    # The phone reads its own senior with GET /seniors/{id}, the list is for caregivers
    senior = await make_senior()
    sign_in_senior(senior["id"])

    response = await client.get(URL)

    assert response.status_code == 403


async def test_list_seniors_sorted_by_last_then_first_name(client, caregiver, make_senior):
    caregiver_id = caregiver["id"]
    await make_senior(caregiver_id, first_name="Zenon", last_name="Nowak")
    await make_senior(caregiver_id, first_name="Adam", last_name="Nowak")
    await make_senior(caregiver_id, first_name="Ewa", last_name="Kowalska")

    response = await client.get(URL)

    assert response.status_code == 200
    names = [(s["last_name"], s["first_name"]) for s in response.json()["items"]]
    assert names == [("Kowalska", "Ewa"), ("Nowak", "Adam"), ("Nowak", "Zenon")]


async def test_list_seniors_pagination(client, caregiver, make_caregiver, make_senior):
    caregiver_id = caregiver["id"]
    for last_name in ["A", "B", "C"]:
        await make_senior(caregiver_id, last_name=last_name)
    # Another caregiver's senior would land on the pages if it were not filtered out
    await make_senior((await make_caregiver())["id"], last_name="AA")

    first_page = (await client.get(URL, params={"page": 1, "limit": 2})).json()
    second_page = (await client.get(URL, params={"page": 2, "limit": 2})).json()
    past_end = (await client.get(URL, params={"page": 3, "limit": 2})).json()

    assert [s["last_name"] for s in first_page["items"]] == ["A", "B"]
    assert [s["last_name"] for s in second_page["items"]] == ["C"]
    assert past_end["items"] == []
    for page in (first_page, second_page, past_end):
        assert page["total"] == 3
        assert page["total_pages"] == 2
        assert page["limit"] == 2


@pytest.mark.parametrize(
    "params",
    [{"page": 0}, {"limit": 0}, {"limit": 101}],
    ids=["page-zero", "limit-zero", "limit-too-high"],
)
async def test_list_seniors_invalid_pagination_returns_422(client, caregiver, params):
    response = await client.get(URL, params=params)

    assert response.status_code == 422


# ============================================================
# UPDATE
# ============================================================

async def test_update_senior_changes_only_sent_fields(client, db, caregiver, make_senior):
    senior = await make_senior(caregiver["id"], first_name="Jan", last_name="Kowalski")

    response = await client.patch(f"{URL}{senior['id']}", json={"first_name": "Piotr"})

    assert response.status_code == 200
    body = response.json()
    assert body["first_name"] == "Piotr"
    assert body["last_name"] == "Kowalski"
    assert body["caregiver_id"] == senior["caregiver_id"]

    # Change is persisted
    assert (await load_senior(db, senior["id"]))["first_name"] == "Piotr"


async def test_update_senior_strips_names(client, caregiver, make_senior):
    senior = await make_senior(caregiver["id"])

    response = await client.patch(f"{URL}{senior['id']}", json={"last_name": "  Nowak "})

    assert response.status_code == 200
    assert response.json()["last_name"] == "Nowak"


async def test_update_senior_timezone(client, caregiver, make_senior):
    senior = await make_senior(caregiver["id"])

    response = await client.patch(f"{URL}{senior['id']}", json={"timezone": "Europe/London"})

    assert response.status_code == 200
    assert response.json()["timezone"] == "Europe/London"
    assert response.json()["first_name"] == senior["first_name"]


async def test_update_senior_wake_up_alert_time(client, caregiver, make_senior):
    senior = await make_senior(caregiver["id"])

    response = await client.patch(f"{URL}{senior['id']}", json={"wake_up_alert_time": "09:30"})

    assert response.status_code == 200
    assert response.json()["wake_up_alert_time"] == "09:30:00"


@pytest.mark.parametrize("sex", ["FEMALE", "MALE"])
async def test_create_senior_with_sex(client, db, caregiver, sex):
    response = await client.post(URL, json={"first_name": "Jan", "last_name": "Kowalski", "sex": sex})

    assert response.status_code == 201
    assert response.json()["sex"] == sex
    assert (await load_senior(db, response.json()["id"]))["sex"] == sex


@pytest.mark.parametrize("sex", ["OTHER", "female", "", 1])
async def test_create_senior_invalid_sex_returns_422(client, db, caregiver, sex):
    response = await client.post(URL, json={"first_name": "Jan", "last_name": "Kowalski", "sex": sex})

    assert response.status_code == 422
    assert await count_seniors(db) == 0


async def test_update_senior_sex(client, db, caregiver, make_senior):
    senior = await make_senior(caregiver["id"], sex="MALE")

    response = await client.patch(f"{URL}{senior['id']}", json={"sex": "FEMALE"})

    assert response.status_code == 200
    assert response.json()["sex"] == "FEMALE"
    assert (await load_senior(db, senior["id"]))["sex"] == "FEMALE"


async def test_update_senior_sex_to_null_returns_422(client, db, caregiver, make_senior):
    senior = await make_senior(caregiver["id"], sex="MALE")

    response = await client.patch(f"{URL}{senior['id']}", json={"sex": None})

    assert response.status_code == 422
    assert (await load_senior(db, senior["id"]))["sex"] == "MALE"


async def test_update_senior_invalid_sex_returns_422(client, db, caregiver, make_senior):
    senior = await make_senior(caregiver["id"])

    response = await client.patch(f"{URL}{senior['id']}", json={"sex": "OTHER"})

    assert response.status_code == 422
    assert await load_senior(db, senior["id"]) == senior


async def test_update_senior_wake_up_alert_time_to_null_turns_alert_off(
    client, db, caregiver, make_senior
):
    senior = await make_senior(caregiver["id"], wake_up_alert_time="09:30")

    response = await client.patch(f"{URL}{senior['id']}", json={"wake_up_alert_time": None})

    assert response.status_code == 200
    assert response.json()["wake_up_alert_time"] is None
    assert (await load_senior(db, senior["id"]))["wake_up_alert_time"] is None


@pytest.mark.parametrize(
    "payload",
    [
        {},
        {"first_name": None},
        {"last_name": None},
        {"first_name": ""},
        {"first_name": "   "},
        {"last_name": "K" * 101},
        {"timezone": None},
        {"timezone": "Warsaw"},
        {"wake_up_alert_time": "25:00"},
    ],
    ids=[
        "empty-body",
        "null-first-name",
        "null-last-name",
        "empty-first-name",
        "whitespace-first-name",
        "last-name-too-long",
        "null-timezone",
        "invalid-timezone",
        "invalid-wake-up-alert-time",
    ],
)
async def test_update_senior_invalid_payload_returns_422(client, db, caregiver, make_senior, payload):
    senior = await make_senior(caregiver["id"])

    response = await client.patch(f"{URL}{senior['id']}", json=payload)

    assert response.status_code == 422
    assert await load_senior(db, senior["id"]) == senior


@pytest.mark.parametrize("whose", ["other", "unknown", "invalid"])
async def test_update_senior_cannot_move_senior_to_another_caregiver(
    client, db, caregiver, make_caregiver, make_senior, whose
):
    senior = await make_senior(caregiver["id"])
    other_caregiver = await make_caregiver()
    caregiver_id = {"other": other_caregiver["id"], "unknown": str(uuid4()), "invalid": "not-a-uuid"}[whose]

    response = await client.patch(
        f"{URL}{senior['id']}", json={"first_name": "Piotr", "caregiver_id": caregiver_id}
    )

    assert response.status_code == 422
    assert await load_senior(db, senior["id"]) == senior


async def test_update_senior_not_found_returns_404(client, caregiver):
    response = await client.patch(f"{URL}{uuid4()}", json={"first_name": "Piotr"})

    assert response.status_code == 404


async def test_update_senior_without_token_returns_401(client, db, make_senior):
    senior = await make_senior()

    response = await client.patch(f"{URL}{senior['id']}", json={"first_name": "Piotr"})

    assert response.status_code == 401
    assert await load_senior(db, senior["id"]) == senior


async def test_update_someone_elses_senior_returns_404(client, db, caregiver, make_senior):
    other_senior = await make_senior()

    response = await client.patch(f"{URL}{other_senior['id']}", json={"first_name": "Piotr"})

    assert response.status_code == 404
    assert response.json()["detail"] == "Senior not found"
    assert await load_senior(db, other_senior["id"]) == other_senior


async def test_update_senior_without_caregiver_account_returns_403(client, db, sign_in, make_senior):
    senior = await make_senior()
    sign_in(uid="not-registered")

    response = await client.patch(f"{URL}{senior['id']}", json={"first_name": "Piotr"})

    assert response.status_code == 403
    assert response.json()["detail"] == "Caregiver not registered"
    assert await load_senior(db, senior["id"]) == senior


async def test_senior_updates_own_names_and_timezone(client, db, make_senior, sign_in_senior):
    senior = await make_senior()
    sign_in_senior(senior["id"])

    response = await client.patch(
        f"{URL}{senior['id']}",
        json={"first_name": " Piotr ", "last_name": "Nowak", "timezone": "Europe/London"},
    )

    assert response.status_code == 200
    expected = {**senior, "first_name": "Piotr", "last_name": "Nowak", "timezone": "Europe/London"}
    assert response.json() == expected
    assert await load_senior(db, senior["id"]) == expected


@pytest.mark.parametrize(
    "payload",
    [
        {"wake_up_alert_time": "11:00"},
        {"wake_up_alert_time": None},
        # Nothing is changed, not even the allowed field
        {"first_name": "Piotr", "wake_up_alert_time": "11:00"},
    ],
    ids=["set-alert", "turn-alert-off", "with-allowed-field"],
)
async def test_senior_cannot_change_wake_up_alert_time(
    client, db, make_senior, sign_in_senior, payload
):
    # The alert tells the caregiver the senior did not check in, so only the caregiver sets it
    senior = await make_senior(wake_up_alert_time="09:30")
    sign_in_senior(senior["id"])

    response = await client.patch(f"{URL}{senior['id']}", json=payload)

    assert response.status_code == 403
    assert response.json()["detail"] == "Only the caregiver can change: wake_up_alert_time"
    assert await load_senior(db, senior["id"]) == senior


async def test_senior_cannot_update_another_senior(
    client, db, caregiver, make_senior, sign_in_senior
):
    # Even a senior of the same caregiver
    senior = await make_senior(caregiver["id"])
    other_senior = await make_senior(caregiver["id"])
    sign_in_senior(senior["id"])

    response = await client.patch(f"{URL}{other_senior['id']}", json={"first_name": "Piotr"})

    assert response.status_code == 404
    assert response.json()["detail"] == "Senior not found"
    assert await load_senior(db, other_senior["id"]) == other_senior


@pytest.mark.parametrize(
    "payload",
    [{}, {"first_name": ""}, {"timezone": "Warsaw"}, {"caregiver_id": str(uuid4())}],
    ids=["empty-body", "empty-first-name", "invalid-timezone", "caregiver-id"],
)
async def test_senior_update_invalid_payload_returns_422(
    client, db, make_senior, sign_in_senior, payload
):
    senior = await make_senior()
    sign_in_senior(senior["id"])

    response = await client.patch(f"{URL}{senior['id']}", json=payload)

    assert response.status_code == 422
    assert await load_senior(db, senior["id"]) == senior


async def test_deleted_senior_phone_cannot_update(client, db, make_senior, sign_in_senior):
    senior = await make_senior()
    await db.delete(await db.get(Senior, UUID(senior["id"])))
    await db.commit()
    sign_in_senior(senior["id"])

    response = await client.patch(f"{URL}{senior['id']}", json={"first_name": "Piotr"})

    assert response.status_code == 401


async def test_update_senior_does_not_need_recent_sign_in(client, sign_in, make_caregiver, make_senior):
    user = sign_in(auth_time=datetime.now(timezone.utc) - timedelta(days=30))
    caregiver = await make_caregiver(firebase_uid=user.uid)
    senior = await make_senior(caregiver["id"])

    response = await client.patch(f"{URL}{senior['id']}", json={"first_name": "Piotr"})

    assert response.status_code == 200


# ============================================================
# DELETE
# ============================================================

def phone_uid(senior: dict) -> str:
    return f"senior:{senior['id']}"


async def test_caregiver_deletes_own_senior(client, db, caregiver, make_senior, firebase_auth):
    senior = await make_senior(caregiver["id"])
    other_senior = await make_senior(caregiver["id"])

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 204
    assert response.content == b""
    assert await load_senior(db, senior["id"]) is None
    assert await load_senior(db, other_senior["id"]) == other_senior
    # The phone is signed out
    assert firebase_auth.deleted_uids == [phone_uid(senior)]


async def test_senior_deletes_themselves(client, db, make_senior, sign_in_senior, firebase_auth):
    senior = await make_senior()
    sign_in_senior(senior["id"])

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 204
    assert await load_senior(db, senior["id"]) is None
    assert firebase_auth.deleted_uids == [phone_uid(senior)]


async def test_senior_deletes_themselves_without_recent_sign_in(
    client, db, make_senior, firebase_auth
):
    # The phone signed in once, when it was paired; that cannot be required to be recent
    senior = await make_senior()
    _accept_senior_token_signed_in_ago(senior, timedelta(days=60))

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 204


def _accept_senior_token_signed_in_ago(senior: dict, ago: timedelta) -> None:
    token = VerifiedToken(
        claims={"uid": phone_uid(senior), "firebase": {"sign_in_provider": "custom"}},
        auth_time=datetime.now(timezone.utc) - ago,
    )
    app.dependency_overrides[get_verified_token] = lambda: token


async def test_delete_senior_with_old_caregiver_sign_in_returns_401(
    client, db, sign_in, make_caregiver, make_senior, firebase_auth
):
    user = sign_in(auth_time=datetime.now(timezone.utc) - timedelta(minutes=30))
    caregiver = await make_caregiver(firebase_uid=user.uid)
    senior = await make_senior(caregiver["id"])

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 401
    assert response.json() == {"detail": "Recent login required"}
    assert await load_senior(db, senior["id"]) == senior
    assert firebase_auth.deleted_uids == []


async def test_delete_senior_with_caregiver_sign_in_a_few_minutes_ago(
    client, sign_in, make_caregiver, make_senior
):
    user = sign_in(auth_time=datetime.now(timezone.utc) - timedelta(minutes=4))
    caregiver = await make_caregiver(firebase_uid=user.uid)
    senior = await make_senior(caregiver["id"])

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 204


async def test_delete_senior_without_token_returns_401(client, db, make_senior, firebase_auth):
    senior = await make_senior()

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 401
    assert await load_senior(db, senior["id"]) == senior
    assert firebase_auth.deleted_uids == []


async def test_delete_someone_elses_senior_returns_404(
    client, db, caregiver, make_senior, firebase_auth
):
    other_senior = await make_senior()

    response = await client.delete(f"{URL}{other_senior['id']}")

    assert response.status_code == 404
    assert response.json() == {"detail": "Senior not found"}
    assert await load_senior(db, other_senior["id"]) == other_senior
    assert firebase_auth.deleted_uids == []


async def test_senior_cannot_delete_another_senior(
    client, db, caregiver, make_senior, sign_in_senior, firebase_auth
):
    # Even a senior of the same caregiver
    senior = await make_senior(caregiver["id"])
    other_senior = await make_senior(caregiver["id"])
    sign_in_senior(senior["id"])

    response = await client.delete(f"{URL}{other_senior['id']}")

    assert response.status_code == 404
    assert await load_senior(db, other_senior["id"]) == other_senior
    assert firebase_auth.deleted_uids == []


async def test_delete_senior_without_caregiver_account_returns_403(
    client, db, sign_in, make_senior, firebase_auth
):
    senior = await make_senior()
    sign_in(uid="not-registered")

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 403
    assert await load_senior(db, senior["id"]) == senior
    assert firebase_auth.deleted_uids == []


async def test_deleted_senior_phone_gets_401_afterwards(client, make_senior, sign_in_senior):
    senior = await make_senior()
    sign_in_senior(senior["id"])
    await client.delete(f"{URL}{senior['id']}")

    response = await client.get(f"{URL}{senior['id']}")

    assert response.status_code == 401


async def test_delete_senior_never_paired(client, db, caregiver, make_senior, firebase_auth):
    # No Firebase user exists for the phone yet; Firebase counts that as deleted
    senior = await make_senior(caregiver["id"])

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 204
    assert firebase_auth.delete_users_calls == [[phone_uid(senior)]]


@pytest.mark.parametrize("failure", ["reported", "raised"])
async def test_delete_senior_when_firebase_fails_keeps_data(
    client, db, caregiver, make_senior, make_reminder_with_history, firebase_auth, caplog, failure
):
    senior = await make_senior(caregiver["id"])
    count_remaining = await make_reminder_with_history(senior["id"])
    if failure == "reported":
        firebase_auth.undeletable_uids = {phone_uid(senior)}
    else:
        firebase_auth.errors["delete_users"] = exceptions.UnavailableError(
            "Firebase is down: secret-detail"
        )

    with caplog.at_level(logging.ERROR):
        response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 503
    assert response.json() == {"detail": "Authentication service unavailable"}
    # Rolled back: the senior and the cascaded history are still there
    assert await load_senior(db, senior["id"]) == senior
    assert await count_remaining() == {"reminders": 1, "occurrences": 1, "alerts": 1}
    assert "secret-detail" not in caplog.text


async def test_delete_senior_database_error_does_not_touch_firebase(
    client, db, caregiver, make_senior, firebase_auth, monkeypatch
):
    senior = await make_senior(caregiver["id"])

    async def failing_flush(*args, **kwargs):
        raise IntegrityError("DELETE FROM seniors", {}, Exception("constraint"))

    monkeypatch.setattr(db, "flush", failing_flush)

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 409
    assert firebase_auth.delete_users_calls == []
    monkeypatch.undo()
    assert await load_senior(db, senior["id"]) == senior


async def test_delete_senior_commit_failure_after_firebase_is_logged(
    db, make_caregiver, make_senior, firebase_auth, monkeypatch, caplog
):
    # The one case the order cannot cover: the phone is signed out, the data stays for cleanup
    caregiver = await make_caregiver()
    senior = await make_senior(caregiver["id"])
    owner = await db.get(Caregiver, UUID(caregiver["id"]))

    async def failing_commit():
        raise OperationalError("COMMIT", {}, Exception("connection lost"))

    monkeypatch.setattr(db, "commit", failing_commit)

    with caplog.at_level(logging.ERROR), pytest.raises(OperationalError):
        await senior_service.delete_senior(db, UUID(senior["id"]), owner)

    assert firebase_auth.deleted_uids == [phone_uid(senior)]
    assert senior["id"] in caplog.text
    assert phone_uid(senior) in caplog.text
    monkeypatch.undo()
    assert await load_senior(db, senior["id"]) == senior


async def test_phone_accounts_are_deleted_in_batches_of_1000(firebase_auth):
    senior_ids = [uuid4() for _ in range(2500)]

    await senior_service.delete_senior_phone_accounts(senior_ids)

    assert [len(batch) for batch in firebase_auth.delete_users_calls] == [1000, 1000, 500]
    assert firebase_auth.deleted_uids == [f"senior:{senior_id}" for senior_id in senior_ids]


async def test_no_phone_accounts_to_delete_makes_no_call(firebase_auth):
    await senior_service.delete_senior_phone_accounts([])

    assert firebase_auth.delete_users_calls == []


async def test_delete_senior_keeps_caregiver(client, db, caregiver, make_senior):
    senior = await make_senior(caregiver["id"])

    await client.delete(f"{URL}{senior['id']}")

    db.expire_all()
    assert await db.get(Caregiver, UUID(caregiver["id"])) is not None


async def test_delete_senior_also_deletes_reminders_occurrences_and_alerts(
    client, caregiver, make_senior, make_reminder_with_history
):
    senior = await make_senior(caregiver["id"])
    other_senior = await make_senior()
    count_remaining = await make_reminder_with_history(senior["id"])
    count_other = await make_reminder_with_history(other_senior["id"])

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 204
    assert await count_remaining() == {"reminders": 0, "occurrences": 0, "alerts": 0}
    assert await count_other() == {"reminders": 1, "occurrences": 1, "alerts": 1}


async def test_delete_senior_also_deletes_wake_ups(client, db, caregiver, make_senior):
    senior = await make_senior(caregiver["id"])
    other_senior = await make_senior()
    for s in (senior, other_senior):
        db.add(
            WakeUp(
                senior_id=UUID(s["id"]),
                local_date=date(2026, 10, 17),
                woke_up_at=datetime(2026, 10, 17, 5, 30, tzinfo=timezone.utc),
            )
        )
    await db.commit()

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 204
    remaining = (await db.scalars(select(WakeUp.senior_id))).all()
    assert remaining == [UUID(other_senior["id"])]


async def test_delete_senior_also_deletes_pairing_code(client, db, caregiver, make_senior):
    senior = await make_senior(caregiver["id"])
    other_senior = await make_senior()
    expires_at = datetime(2026, 10, 19, 12, 10, tzinfo=timezone.utc)
    for s, code_hash in ((senior, "a" * 64), (other_senior, "b" * 64)):
        db.add(SeniorPairingCode(senior_id=UUID(s["id"]), code_hash=code_hash, expires_at=expires_at))
    await db.commit()

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 204
    remaining = (await db.scalars(select(SeniorPairingCode.senior_id))).all()
    assert remaining == [UUID(other_senior["id"])]


async def test_delete_senior_leaves_no_data_behind(
    client, caregiver, make_senior, fill_senior_data, make_push_subscription, count_rows_per_table
):
    senior = await make_senior(caregiver["id"])
    other_senior = await make_senior(caregiver["id"])
    for s in (senior, other_senior):
        await fill_senior_data(s["id"])
    await make_push_subscription(caregiver["id"])
    before = await count_rows_per_table()
    # Every table has data, so a table missed by the delete would show up below
    assert all(before.values()), before

    response = await client.delete(f"{URL}{senior['id']}")

    assert response.status_code == 204
    # Half of everything is left: the other senior's data; the caregiver's own stays
    caregiver_tables = {"caregivers", "push_subscriptions"}
    assert await count_rows_per_table() == {
        table: count if table in caregiver_tables else count // 2 for table, count in before.items()
    }


async def test_pairing_code_hash_is_unique(db, make_senior):
    first, second = await make_senior(), await make_senior()
    expires_at = datetime(2026, 10, 19, 12, 10, tzinfo=timezone.utc)
    db.add(SeniorPairingCode(senior_id=UUID(first["id"]), code_hash="a" * 64, expires_at=expires_at))
    await db.commit()

    db.add(SeniorPairingCode(senior_id=UUID(second["id"]), code_hash="a" * 64, expires_at=expires_at))
    with pytest.raises(IntegrityError):
        await db.commit()
    await db.rollback()


async def test_delete_senior_not_found_returns_404(client, caregiver, firebase_auth):
    response = await client.delete(f"{URL}{uuid4()}")

    assert response.status_code == 404
    assert firebase_auth.delete_users_calls == []
