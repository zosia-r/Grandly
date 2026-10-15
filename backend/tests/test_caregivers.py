from uuid import uuid4

import pytest

URL = "/api/v1/caregivers/"


# ============================================================
# CREATE
# ============================================================

async def test_create_caregiver(client):
    response = await client.post(
        URL,
        json={"first_name": "Anna", "last_name": "Nowak", "email": "anna@example.com"},
    )

    assert response.status_code == 201
    body = response.json()
    assert body["first_name"] == "Anna"
    assert body["last_name"] == "Nowak"
    assert body["email"] == "anna@example.com"
    assert "id" in body


async def test_create_caregiver_strips_names_and_lowercases_email(client):
    response = await client.post(
        URL,
        json={"first_name": "  Anna ", "last_name": " Nowak  ", "email": "Anna.Nowak@Example.COM"},
    )

    assert response.status_code == 201
    body = response.json()
    assert body["first_name"] == "Anna"
    assert body["last_name"] == "Nowak"
    assert body["email"] == "anna.nowak@example.com"


async def test_create_caregiver_duplicate_email_returns_409(client, make_caregiver):
    await make_caregiver(email="anna@example.com")

    response = await client.post(
        URL,
        json={"first_name": "Maria", "last_name": "Lis", "email": "ANNA@example.com"},
    )

    assert response.status_code == 409


@pytest.mark.parametrize(
    "payload",
    [
        {"first_name": "", "last_name": "Nowak", "email": "a@example.com"},
        {"first_name": "   ", "last_name": "Nowak", "email": "a@example.com"},
        {"first_name": "Anna", "last_name": "", "email": "a@example.com"},
        {"first_name": "A" * 101, "last_name": "Nowak", "email": "a@example.com"},
        {"first_name": "Anna", "last_name": "N" * 101, "email": "a@example.com"},
        {"first_name": "Anna", "last_name": "Nowak", "email": "not-an-email"},
        {"last_name": "Nowak", "email": "a@example.com"},
        {"first_name": "Anna", "email": "a@example.com"},
        {"first_name": "Anna", "last_name": "Nowak"},
    ],
    ids=[
        "empty-first-name",
        "whitespace-first-name",
        "empty-last-name",
        "first-name-too-long",
        "last-name-too-long",
        "invalid-email",
        "missing-first-name",
        "missing-last-name",
        "missing-email",
    ],
)
async def test_create_caregiver_invalid_payload_returns_422(client, payload):
    response = await client.post(URL, json=payload)

    assert response.status_code == 422


# ============================================================
# GET
# ============================================================

async def test_get_caregiver(client, make_caregiver):
    caregiver = await make_caregiver()

    response = await client.get(f"{URL}{caregiver['id']}")

    assert response.status_code == 200
    assert response.json() == caregiver


async def test_get_caregiver_not_found_returns_404(client):
    response = await client.get(f"{URL}{uuid4()}")

    assert response.status_code == 404


async def test_get_caregiver_invalid_id_returns_422(client):
    response = await client.get(f"{URL}not-a-uuid")

    assert response.status_code == 422


# ============================================================
# LIST
# ============================================================

async def test_list_caregivers_empty(client):
    response = await client.get(URL)

    assert response.status_code == 200
    assert response.json() == {
        "items": [],
        "total": 0,
        "page": 1,
        "limit": 20,
        "total_pages": 0,
    }


async def test_list_caregivers_sorted_by_last_then_first_name(client, make_caregiver):
    await make_caregiver(first_name="Zofia", last_name="Nowak")
    await make_caregiver(first_name="Adam", last_name="Nowak")
    await make_caregiver(first_name="Ewa", last_name="Kowalska")

    response = await client.get(URL)

    assert response.status_code == 200
    names = [(c["last_name"], c["first_name"]) for c in response.json()["items"]]
    assert names == [("Kowalska", "Ewa"), ("Nowak", "Adam"), ("Nowak", "Zofia")]


async def test_list_caregivers_pagination(client, make_caregiver):
    for last_name in ["A", "B", "C"]:
        await make_caregiver(last_name=last_name)

    first_page = (await client.get(URL, params={"page": 1, "limit": 2})).json()
    second_page = (await client.get(URL, params={"page": 2, "limit": 2})).json()
    past_end = (await client.get(URL, params={"page": 3, "limit": 2})).json()

    assert [c["last_name"] for c in first_page["items"]] == ["A", "B"]
    assert [c["last_name"] for c in second_page["items"]] == ["C"]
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
async def test_list_caregivers_invalid_pagination_returns_422(client, params):
    response = await client.get(URL, params=params)

    assert response.status_code == 422


# ============================================================
# UPDATE
# ============================================================

async def test_update_caregiver_changes_only_sent_fields(client, make_caregiver):
    caregiver = await make_caregiver(first_name="Anna", last_name="Nowak")

    response = await client.patch(f"{URL}{caregiver['id']}", json={"first_name": "Maria"})

    assert response.status_code == 200
    body = response.json()
    assert body["first_name"] == "Maria"
    assert body["last_name"] == "Nowak"
    assert body["email"] == caregiver["email"]

    # Change is persisted
    stored = (await client.get(f"{URL}{caregiver['id']}")).json()
    assert stored["first_name"] == "Maria"


async def test_update_caregiver_email_is_lowercased(client, make_caregiver):
    caregiver = await make_caregiver()

    response = await client.patch(
        f"{URL}{caregiver['id']}", json={"email": "New.Email@Example.COM"}
    )

    assert response.status_code == 200
    assert response.json()["email"] == "new.email@example.com"


async def test_update_caregiver_to_own_email_is_allowed(client, make_caregiver):
    caregiver = await make_caregiver(email="anna@example.com")

    response = await client.patch(f"{URL}{caregiver['id']}", json={"email": "anna@example.com"})

    assert response.status_code == 200


async def test_update_caregiver_to_taken_email_returns_409(client, make_caregiver):
    await make_caregiver(email="taken@example.com")
    caregiver = await make_caregiver(email="anna@example.com")

    response = await client.patch(f"{URL}{caregiver['id']}", json={"email": "TAKEN@example.com"})

    assert response.status_code == 409
    stored = (await client.get(f"{URL}{caregiver['id']}")).json()
    assert stored["email"] == "anna@example.com"


@pytest.mark.parametrize(
    "payload",
    [
        {},
        {"first_name": None},
        {"last_name": None},
        {"email": None},
        {"first_name": ""},
        {"first_name": "   "},
        {"last_name": "N" * 101},
        {"email": "not-an-email"},
    ],
    ids=[
        "empty-body",
        "null-first-name",
        "null-last-name",
        "null-email",
        "empty-first-name",
        "whitespace-first-name",
        "last-name-too-long",
        "invalid-email",
    ],
)
async def test_update_caregiver_invalid_payload_returns_422(client, make_caregiver, payload):
    caregiver = await make_caregiver()

    response = await client.patch(f"{URL}{caregiver['id']}", json=payload)

    assert response.status_code == 422
    stored = (await client.get(f"{URL}{caregiver['id']}")).json()
    assert stored == caregiver


async def test_update_caregiver_not_found_returns_404(client):
    response = await client.patch(f"{URL}{uuid4()}", json={"first_name": "Maria"})

    assert response.status_code == 404


# ============================================================
# DELETE
# ============================================================

async def test_delete_caregiver(client, make_caregiver):
    caregiver = await make_caregiver()

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204
    assert response.content == b""
    assert (await client.get(f"{URL}{caregiver['id']}")).status_code == 404


async def test_delete_caregiver_not_found_returns_404(client):
    response = await client.delete(f"{URL}{uuid4()}")

    assert response.status_code == 404


async def test_delete_caregiver_also_deletes_their_seniors(client, make_caregiver, make_senior):
    # Documents current behaviour (cascade delete) - update if the team decides otherwise
    caregiver = await make_caregiver()
    senior = await make_senior(caregiver_id=caregiver["id"])
    other_senior = await make_senior()

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204
    assert (await client.get(f"/api/v1/seniors/{senior['id']}")).status_code == 404
    assert (await client.get(f"/api/v1/seniors/{other_senior['id']}")).status_code == 200


async def test_delete_caregiver_also_deletes_seniors_reminder_history(
    client, make_caregiver, make_senior, make_reminder_with_history
):
    caregiver = await make_caregiver()
    senior = await make_senior(caregiver_id=caregiver["id"])
    other_senior = await make_senior()
    count_remaining = await make_reminder_with_history(senior["id"])
    count_other = await make_reminder_with_history(other_senior["id"])

    response = await client.delete(f"{URL}{caregiver['id']}")

    assert response.status_code == 204
    assert await count_remaining() == {"reminders": 0, "occurrences": 0, "alerts": 0}
    assert await count_other() == {"reminders": 1, "occurrences": 1, "alerts": 1}
