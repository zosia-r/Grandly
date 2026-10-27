from datetime import datetime, timedelta, timezone
from uuid import UUID, uuid4

import pytest
from sqlalchemy import func, select

from app.core.security import get_verified_token
from app.main import app
from app.models import Alert, AlertType, Category, Occurrence, OccurrenceStatus, Reminder

URL = "/api/v1/alerts/"

NOW = datetime(2026, 10, 20, 12, 0, tzinfo=timezone.utc)


@pytest.fixture
async def caregiver(sign_in, make_caregiver) -> dict:
    """The registered caregiver the test's requests are sent as."""
    user = sign_in()
    return await make_caregiver(firebase_uid=user.uid)


@pytest.fixture
async def senior(caregiver, make_senior) -> dict:
    return await make_senior(caregiver["id"])


@pytest.fixture
def make_alert(db):
    """Insert an alert directly in the database; created_at goes back a minute per alert
    unless given.
    """
    counter = 0

    async def _make(
        senior_id: str,
        type: AlertType = AlertType.SOS,
        occurrence_id: UUID | None = None,
        read_at: datetime | None = None,
        created_at: datetime | None = None,
    ) -> str:
        nonlocal counter
        counter += 1
        alert = Alert(
            senior_id=UUID(senior_id),
            type=type,
            occurrence_id=occurrence_id,
            created_at=created_at or NOW - timedelta(minutes=counter),
            read_at=read_at,
        )
        db.add(alert)
        await db.commit()
        return str(alert.id)

    return _make


@pytest.fixture
def make_missed_occurrence(db):
    """Insert a daily medication reminder with one MISSED occurrence."""

    async def _make(senior_id: str) -> Occurrence:
        category_id = await db.scalar(select(Category.id).where(Category.code == "MEDICATION"))
        scheduled_at = datetime(2026, 10, 20, 6, 0, tzinfo=timezone.utc)
        reminder = Reminder(
            senior_id=UUID(senior_id),
            category_id=category_id,
            title="Blood pressure pills",
            starts_at_local=datetime(2026, 10, 20, 8, 0),
            rrule="FREQ=DAILY",
        )
        occurrence = Occurrence(
            reminder=reminder,
            original_scheduled_at=scheduled_at,
            scheduled_at=scheduled_at,
            status=OccurrenceStatus.MISSED,
        )
        db.add_all([reminder, occurrence])
        await db.commit()
        return occurrence

    return _make


def sign_out() -> None:
    """Send the next requests without a token."""
    app.dependency_overrides.pop(get_verified_token, None)


async def load_read_at(db, alert_id: str) -> datetime | None:
    db.expire_all()
    return await db.scalar(select(Alert.read_at).where(Alert.id == UUID(alert_id)))


# ============================================================
# LIST
# ============================================================

async def test_list_alerts_newest_first(client, senior, make_alert):
    # make_alert moves created_at back for every next alert
    newer = await make_alert(senior["id"])
    older = await make_alert(senior["id"])

    response = await client.get(URL)

    assert response.status_code == 200
    body = response.json()
    assert [item["id"] for item in body["items"]] == [newer, older]
    assert body["total"] == 2
    assert body["unread_count"] == 2
    assert body["total_pages"] == 1


async def test_list_alerts_includes_senior_and_no_occurrence_for_sos(client, senior, make_alert):
    alert_id = await make_alert(senior["id"], type=AlertType.SOS)

    response = await client.get(URL)

    item = response.json()["items"][0]
    assert item == {
        "id": alert_id,
        "type": "SOS",
        "created_at": item["created_at"],
        "read_at": None,
        "senior": {"id": senior["id"], "first_name": "Jan", "last_name": "Kowalski"},
        "occurrence": None,
    }


async def test_list_alerts_includes_occurrence(client, senior, make_alert, make_missed_occurrence):
    occurrence = await make_missed_occurrence(senior["id"])
    await make_alert(senior["id"], type=AlertType.MISSED_TASK, occurrence_id=occurrence.id)

    response = await client.get(URL)

    assert response.json()["items"][0]["occurrence"] == {
        "id": str(occurrence.id),
        "reminder_id": str(occurrence.reminder_id),
        "title": "Blood pressure pills",
        "scheduled_at": "2026-10-20T06:00:00Z",
        "status": "MISSED",
        "completed_at": None,
    }


async def test_list_alerts_of_all_own_seniors(client, caregiver, make_senior, make_alert):
    first = await make_senior(caregiver["id"])
    second = await make_senior(caregiver["id"], first_name="Maria")
    await make_alert(first["id"])
    await make_alert(second["id"])

    response = await client.get(URL)

    assert {item["senior"]["id"] for item in response.json()["items"]} == {first["id"], second["id"]}


async def test_list_alerts_skips_other_caregivers_seniors(client, senior, make_senior, make_alert):
    someone_elses = await make_senior()
    own_alert = await make_alert(senior["id"])
    await make_alert(someone_elses["id"])

    response = await client.get(URL)

    body = response.json()
    assert [item["id"] for item in body["items"]] == [own_alert]
    assert body["unread_count"] == 1


async def test_list_alerts_without_alerts(client, caregiver):
    response = await client.get(URL)

    assert response.status_code == 200
    assert response.json() == {
        "items": [],
        "total": 0,
        "page": 1,
        "limit": 20,
        "total_pages": 0,
        "unread_count": 0,
    }


async def test_list_alerts_filtered_by_senior(client, caregiver, make_senior, make_alert):
    first = await make_senior(caregiver["id"])
    second = await make_senior(caregiver["id"])
    first_alert = await make_alert(first["id"])
    await make_alert(second["id"])

    response = await client.get(URL, params={"senior_id": first["id"]})

    body = response.json()
    assert [item["id"] for item in body["items"]] == [first_alert]
    assert body["unread_count"] == 1


async def test_list_alerts_of_other_caregivers_senior_returns_404(client, caregiver, make_senior, make_alert):
    someone_elses = await make_senior()
    await make_alert(someone_elses["id"])

    response = await client.get(URL, params={"senior_id": someone_elses["id"]})

    assert response.status_code == 404
    assert response.json()["detail"] == "Senior not found"


async def test_list_alerts_of_missing_senior_returns_404(client, caregiver):
    response = await client.get(URL, params={"senior_id": str(uuid4())})

    assert response.status_code == 404


async def test_list_unread_alerts_only(client, senior, make_alert):
    unread = await make_alert(senior["id"])
    await make_alert(senior["id"], read_at=NOW)

    response = await client.get(URL, params={"unread_only": True})

    body = response.json()
    assert [item["id"] for item in body["items"]] == [unread]
    assert body["total"] == 1
    assert body["unread_count"] == 1


async def test_unread_count_ignores_unread_only_filter(client, senior, make_alert):
    await make_alert(senior["id"])
    await make_alert(senior["id"])
    await make_alert(senior["id"], read_at=NOW)

    response = await client.get(URL)

    body = response.json()
    assert body["total"] == 3
    assert body["unread_count"] == 2


async def test_list_alerts_pagination(client, senior, make_alert):
    ids = [await make_alert(senior["id"]) for _ in range(5)]

    response = await client.get(URL, params={"page": 2, "limit": 2})

    body = response.json()
    # Every next alert is older, so the creation order is the newest-first order
    assert [item["id"] for item in body["items"]] == ids[2:4]
    assert body["total"] == 5
    assert body["total_pages"] == 3


@pytest.mark.parametrize("params", [{"page": 0}, {"limit": 0}, {"limit": 101}, {"senior_id": "abc"}])
async def test_list_alerts_invalid_query_returns_422(client, caregiver, params):
    response = await client.get(URL, params=params)

    assert response.status_code == 422


async def test_list_alerts_without_token_returns_401(client):
    response = await client.get(URL)

    assert response.status_code == 401


async def test_list_alerts_without_caregiver_account_returns_403(client, sign_in):
    sign_in(uid="not-registered")

    response = await client.get(URL)

    assert response.status_code == 403


async def test_list_alerts_from_senior_phone_returns_403(client, senior, sign_in_senior):
    sign_in_senior(senior["id"])

    response = await client.get(URL)

    assert response.status_code == 403


# ============================================================
# SOS
# ============================================================

SOS_URL = f"{URL}sos"


async def count_alerts(db) -> int:
    return await db.scalar(select(func.count()).select_from(Alert))


async def test_sos_creates_alert(client, db, senior, sign_in_senior):
    sign_in_senior(senior["id"])

    response = await client.post(SOS_URL)

    assert response.status_code == 201
    body = response.json()
    assert body["type"] == "SOS"
    assert body["read_at"] is None
    assert body["occurrence"] is None
    assert body["senior"] == {"id": senior["id"], "first_name": "Jan", "last_name": "Kowalski"}
    stored = await db.get(Alert, UUID(body["id"]))
    assert str(stored.senior_id) == senior["id"]


async def test_sos_shows_up_in_caregivers_alerts(client, senior, sign_in, sign_in_senior):
    sign_in_senior(senior["id"])
    alert_id = (await client.post(SOS_URL)).json()["id"]

    sign_in()
    response = await client.get(URL)

    body = response.json()
    assert [item["id"] for item in body["items"]] == [alert_id]
    assert body["unread_count"] == 1


async def test_sos_pressed_again_returns_the_same_alert(client, db, senior, sign_in_senior):
    sign_in_senior(senior["id"])
    first = await client.post(SOS_URL)

    second = await client.post(SOS_URL)

    assert second.status_code == 200
    assert second.json() == first.json()
    assert await count_alerts(db) == 1


async def test_sos_after_repeat_window_creates_new_alert(client, db, senior, make_alert, sign_in_senior):
    old = await make_alert(
        senior["id"], created_at=datetime.now(timezone.utc) - timedelta(minutes=6)
    )
    sign_in_senior(senior["id"])

    response = await client.post(SOS_URL)

    assert response.status_code == 201
    assert response.json()["id"] != old
    assert await count_alerts(db) == 2


async def test_sos_after_caregiver_read_it_creates_new_alert(client, db, senior, make_alert, sign_in_senior):
    now = datetime.now(timezone.utc)
    read = await make_alert(senior["id"], created_at=now - timedelta(minutes=1), read_at=now)
    sign_in_senior(senior["id"])

    response = await client.post(SOS_URL)

    assert response.status_code == 201
    assert response.json()["id"] != read


async def test_sos_ignores_recent_alerts_of_other_types(client, db, senior, make_alert, sign_in_senior):
    await make_alert(
        senior["id"],
        type=AlertType.NO_WAKE_UP,
        created_at=datetime.now(timezone.utc) - timedelta(minutes=1),
    )
    sign_in_senior(senior["id"])

    response = await client.post(SOS_URL)

    assert response.status_code == 201
    assert response.json()["type"] == "SOS"


async def test_sos_ignores_recent_sos_of_other_seniors(client, db, caregiver, make_senior, make_alert, sign_in_senior):
    first = await make_senior(caregiver["id"])
    second = await make_senior(caregiver["id"])
    await make_alert(second["id"], created_at=datetime.now(timezone.utc) - timedelta(minutes=1))
    sign_in_senior(first["id"])

    response = await client.post(SOS_URL)

    assert response.status_code == 201
    assert response.json()["senior"]["id"] == first["id"]


async def test_sos_from_caregiver_returns_403(client, db, caregiver):
    response = await client.post(SOS_URL)

    assert response.status_code == 403
    assert await count_alerts(db) == 0


async def test_sos_without_token_returns_401(client, db):
    response = await client.post(SOS_URL)

    assert response.status_code == 401
    assert await count_alerts(db) == 0


async def test_sos_of_deleted_senior_returns_401(client, db, sign_in_senior):
    sign_in_senior(str(uuid4()))

    response = await client.post(SOS_URL)

    assert response.status_code == 401
    assert await count_alerts(db) == 0


# ============================================================
# MARK ONE AS READ
# ============================================================

async def test_mark_alert_read(client, db, senior, make_alert):
    alert_id = await make_alert(senior["id"])

    response = await client.post(f"{URL}{alert_id}/read")

    assert response.status_code == 200
    body = response.json()
    assert body["id"] == alert_id
    assert body["read_at"] is not None
    assert await load_read_at(db, alert_id) is not None


async def test_mark_alert_read_again_keeps_first_read_time(client, db, senior, make_alert):
    alert_id = await make_alert(senior["id"], read_at=NOW)

    response = await client.post(f"{URL}{alert_id}/read")

    assert response.status_code == 200
    assert response.json()["read_at"] == "2026-10-20T12:00:00Z"
    assert await load_read_at(db, alert_id) == NOW


async def test_mark_alert_read_lowers_unread_count(client, senior, make_alert):
    alert_id = await make_alert(senior["id"])
    await make_alert(senior["id"])

    await client.post(f"{URL}{alert_id}/read")
    response = await client.get(URL)

    assert response.json()["unread_count"] == 1


async def test_mark_other_caregivers_alert_read_returns_404(client, db, caregiver, make_senior, make_alert):
    someone_elses = await make_senior()
    alert_id = await make_alert(someone_elses["id"])

    response = await client.post(f"{URL}{alert_id}/read")

    assert response.status_code == 404
    assert response.json()["detail"] == "Alert not found"
    assert await load_read_at(db, alert_id) is None


async def test_mark_missing_alert_read_returns_404(client, caregiver):
    response = await client.post(f"{URL}{uuid4()}/read")

    assert response.status_code == 404


async def test_mark_alert_read_without_token_returns_401(client, db, senior, make_alert):
    alert_id = await make_alert(senior["id"])
    sign_out()

    response = await client.post(f"{URL}{alert_id}/read")

    assert response.status_code == 401
    assert await load_read_at(db, alert_id) is None


async def test_mark_alert_read_from_senior_phone_returns_403(client, db, senior, make_alert, sign_in_senior):
    alert_id = await make_alert(senior["id"])
    sign_in_senior(senior["id"])

    response = await client.post(f"{URL}{alert_id}/read")

    assert response.status_code == 403
    assert await load_read_at(db, alert_id) is None


# ============================================================
# MARK ALL AS READ
# ============================================================

async def test_mark_all_alerts_read(client, db, caregiver, make_senior, make_alert):
    first = await make_senior(caregiver["id"])
    second = await make_senior(caregiver["id"])
    ids = [await make_alert(first["id"]), await make_alert(second["id"])]

    response = await client.post(f"{URL}read-all")

    assert response.status_code == 204
    for alert_id in ids:
        assert await load_read_at(db, alert_id) is not None


async def test_mark_all_alerts_read_keeps_earlier_read_times(client, db, senior, make_alert):
    alert_id = await make_alert(senior["id"], read_at=NOW)

    await client.post(f"{URL}read-all")

    assert await load_read_at(db, alert_id) == NOW


async def test_mark_all_alerts_read_skips_other_caregivers_seniors(client, db, senior, make_senior, make_alert):
    someone_elses = await make_senior()
    alert_id = await make_alert(someone_elses["id"])

    await client.post(f"{URL}read-all")

    assert await load_read_at(db, alert_id) is None


async def test_mark_all_alerts_read_of_one_senior(client, db, caregiver, make_senior, make_alert):
    first = await make_senior(caregiver["id"])
    second = await make_senior(caregiver["id"])
    first_alert = await make_alert(first["id"])
    second_alert = await make_alert(second["id"])

    response = await client.post(f"{URL}read-all", params={"senior_id": first["id"]})

    assert response.status_code == 204
    assert await load_read_at(db, first_alert) is not None
    assert await load_read_at(db, second_alert) is None


async def test_mark_all_alerts_read_of_other_caregivers_senior_returns_404(
    client, db, caregiver, make_senior, make_alert
):
    someone_elses = await make_senior()
    alert_id = await make_alert(someone_elses["id"])

    response = await client.post(f"{URL}read-all", params={"senior_id": someone_elses["id"]})

    assert response.status_code == 404
    assert await load_read_at(db, alert_id) is None


async def test_mark_all_alerts_read_without_token_returns_401(client):
    response = await client.post(f"{URL}read-all")

    assert response.status_code == 401


# ============================================================
# ALERTS CREATED BY OTHER MODULES
# ============================================================

async def test_late_completion_shows_up_in_alerts(
    client, senior, make_missed_occurrence, sign_in, sign_in_senior
):
    occurrence = await make_missed_occurrence(senior["id"])

    sign_in_senior(senior["id"])
    completed = await client.post(
        f"/api/v1/reminders/{occurrence.reminder_id}/occurrences/complete",
        json={"original_scheduled_at": "2026-10-20T06:00:00Z"},
    )
    sign_in()
    response = await client.get(URL)

    assert completed.status_code == 200
    [item] = response.json()["items"]
    assert item["type"] == "LATE_COMPLETION"
    assert item["occurrence"]["id"] == str(occurrence.id)
    assert item["occurrence"]["status"] == "DONE"
