from datetime import date, datetime, timedelta, timezone
from uuid import UUID, uuid4
from zoneinfo import ZoneInfo

import pytest
from sqlalchemy import func, select

from app.models import WakeUp

URL = "/api/v1/wake-ups/"


def history_url(senior_id: str) -> str:
    return f"/api/v1/seniors/{senior_id}/wake-ups"


@pytest.fixture
async def caregiver(sign_in, make_caregiver) -> dict:
    """The registered caregiver the test's requests are sent as."""
    user = sign_in()
    return await make_caregiver(firebase_uid=user.uid)


@pytest.fixture
async def senior(caregiver, make_senior) -> dict:
    return await make_senior(caregiver["id"])


@pytest.fixture
def make_wake_up(db):
    """Insert a check-in directly in the database, at 7:00 UTC of the given day."""

    async def _make(senior_id: str, local_date: date) -> str:
        wake_up = WakeUp(
            senior_id=UUID(senior_id),
            local_date=local_date,
            woke_up_at=datetime.combine(local_date, datetime.min.time(), timezone.utc) + timedelta(hours=7),
        )
        db.add(wake_up)
        await db.commit()
        return str(wake_up.id)

    return _make


async def count_wake_ups(db) -> int:
    return await db.scalar(select(func.count()).select_from(WakeUp))


def today_in_warsaw() -> str:
    return datetime.now(ZoneInfo("Europe/Warsaw")).date().isoformat()


# ============================================================
# CHECK IN
# ============================================================

async def test_check_in(client, db, senior, sign_in_senior):
    sign_in_senior(senior["id"])

    response = await client.post(URL)

    assert response.status_code == 201
    body = response.json()
    assert body["senior_id"] == senior["id"]
    assert body["local_date"] == today_in_warsaw()
    stored = await db.get(WakeUp, UUID(body["id"]))
    assert str(stored.senior_id) == senior["id"]


async def test_check_in_with_empty_body(client, senior, sign_in_senior):
    sign_in_senior(senior["id"])

    response = await client.post(URL, json={})

    assert response.status_code == 201


async def test_check_in_again_returns_first_check_in(client, db, senior, sign_in_senior):
    sign_in_senior(senior["id"])
    first = await client.post(URL)

    second = await client.post(URL)

    assert second.status_code == 200
    assert second.json() == first.json()
    assert await count_wake_ups(db) == 1


async def test_check_in_made_offline_keeps_phone_time(client, senior, sign_in_senior):
    sign_in_senior(senior["id"])
    woke_up_at = datetime.now(timezone.utc) - timedelta(minutes=30)

    response = await client.post(URL, json={"woke_up_at": woke_up_at.isoformat()})

    assert response.status_code == 201
    assert datetime.fromisoformat(response.json()["woke_up_at"]) == woke_up_at


async def test_check_in_from_yesterday_is_saved_for_yesterday(client, db, senior, sign_in_senior):
    sign_in_senior(senior["id"])
    yesterday = datetime.now(timezone.utc) - timedelta(days=1)

    offline = await client.post(URL, json={"woke_up_at": yesterday.isoformat()})
    today = await client.post(URL)

    assert offline.status_code == 201
    assert today.status_code == 201
    assert offline.json()["local_date"] != today.json()["local_date"]
    assert await count_wake_ups(db) == 2


async def test_check_in_day_is_taken_in_seniors_timezone(client, senior, sign_in_senior):
    sign_in_senior(senior["id"])

    # 22:30 UTC is already 0:30 of the next day in Warsaw (UTC+2 in summer)
    response = await client.post(URL, json={"woke_up_at": "2026-06-10T22:30:00Z"})

    assert response.json()["local_date"] == "2026-06-11"


async def test_check_in_from_the_future_is_capped_to_now(client, senior, sign_in_senior):
    sign_in_senior(senior["id"])
    before = datetime.now(timezone.utc)

    response = await client.post(
        URL, json={"woke_up_at": (before + timedelta(hours=3)).isoformat()}
    )

    woke_up_at = datetime.fromisoformat(response.json()["woke_up_at"])
    assert before <= woke_up_at <= datetime.now(timezone.utc)


@pytest.mark.parametrize(
    "body",
    [
        {"woke_up_at": "2026-10-20T07:00:00"},
        {"woke_up_at": "not-a-date"},
        {"senior_id": str(uuid4())},
    ],
)
async def test_check_in_invalid_body_returns_422(client, db, senior, sign_in_senior, body):
    sign_in_senior(senior["id"])

    response = await client.post(URL, json=body)

    assert response.status_code == 422
    assert await count_wake_ups(db) == 0


async def test_check_in_from_caregiver_returns_403(client, db, senior):
    response = await client.post(URL)

    assert response.status_code == 403
    assert await count_wake_ups(db) == 0


async def test_check_in_without_token_returns_401(client, db):
    response = await client.post(URL)

    assert response.status_code == 401


async def test_check_in_of_deleted_senior_returns_401(client, db, sign_in_senior):
    sign_in_senior(str(uuid4()))

    response = await client.post(URL)

    assert response.status_code == 401
    assert await count_wake_ups(db) == 0


# ============================================================
# HISTORY
# ============================================================

async def test_list_wake_ups_in_range(client, senior, make_wake_up):
    await make_wake_up(senior["id"], date(2026, 10, 9))
    inside = [
        await make_wake_up(senior["id"], date(2026, 10, 12)),
        await make_wake_up(senior["id"], date(2026, 10, 10)),
    ]
    await make_wake_up(senior["id"], date(2026, 10, 13))

    response = await client.get(history_url(senior["id"]), params={"from": "2026-10-10", "to": "2026-10-12"})

    assert response.status_code == 200
    body = response.json()
    # Oldest first, both ends included
    assert [item["id"] for item in body] == [inside[1], inside[0]]
    assert [item["local_date"] for item in body] == ["2026-10-10", "2026-10-12"]


async def test_list_wake_ups_without_check_ins(client, senior):
    response = await client.get(history_url(senior["id"]), params={"from": "2026-10-01", "to": "2026-10-31"})

    assert response.status_code == 200
    assert response.json() == []


async def test_list_wake_ups_skips_other_seniors(client, caregiver, make_senior, make_wake_up):
    first = await make_senior(caregiver["id"])
    second = await make_senior(caregiver["id"])
    own = await make_wake_up(first["id"], date(2026, 10, 10))
    await make_wake_up(second["id"], date(2026, 10, 10))

    response = await client.get(history_url(first["id"]), params={"from": "2026-10-10", "to": "2026-10-10"})

    assert [item["id"] for item in response.json()] == [own]


async def test_list_wake_ups_from_seniors_own_phone(client, senior, make_wake_up, sign_in_senior):
    wake_up_id = await make_wake_up(senior["id"], date(2026, 10, 10))
    sign_in_senior(senior["id"])

    response = await client.get(history_url(senior["id"]), params={"from": "2026-10-10", "to": "2026-10-10"})

    assert response.status_code == 200
    assert [item["id"] for item in response.json()] == [wake_up_id]


async def test_list_wake_ups_of_other_senior_from_phone_returns_404(
    client, caregiver, make_senior, sign_in_senior
):
    own = await make_senior(caregiver["id"])
    other = await make_senior(caregiver["id"])
    sign_in_senior(own["id"])

    response = await client.get(history_url(other["id"]), params={"from": "2026-10-10", "to": "2026-10-10"})

    assert response.status_code == 404


async def test_list_wake_ups_of_other_caregivers_senior_returns_404(client, caregiver, make_senior, make_wake_up):
    someone_elses = await make_senior()
    await make_wake_up(someone_elses["id"], date(2026, 10, 10))

    response = await client.get(
        history_url(someone_elses["id"]), params={"from": "2026-10-10", "to": "2026-10-10"}
    )

    assert response.status_code == 404
    assert response.json()["detail"] == "Senior not found"


async def test_list_wake_ups_of_missing_senior_returns_404(client, caregiver):
    response = await client.get(history_url(str(uuid4())), params={"from": "2026-10-10", "to": "2026-10-10"})

    assert response.status_code == 404


async def test_list_wake_ups_longest_range(client, senior):
    # 93 days, both ends included
    response = await client.get(history_url(senior["id"]), params={"from": "2026-10-01", "to": "2027-01-01"})

    assert response.status_code == 200


@pytest.mark.parametrize(
    "params",
    [
        {"from": "2026-10-01", "to": "2027-01-02"},  # 94 days
        {"from": "2026-10-12", "to": "2026-10-11"},
        {"from": "2026-10-10"},
        {"to": "2026-10-10"},
        {"from": "2026-10-10T07:30:00Z", "to": "2026-10-11"},
        {"from": "yesterday", "to": "2026-10-11"},
    ],
)
async def test_list_wake_ups_invalid_range_returns_422(client, senior, params):
    response = await client.get(history_url(senior["id"]), params=params)

    assert response.status_code == 422


async def test_list_wake_ups_without_token_returns_401(client):
    response = await client.get(history_url(str(uuid4())), params={"from": "2026-10-10", "to": "2026-10-10"})

    assert response.status_code == 401
