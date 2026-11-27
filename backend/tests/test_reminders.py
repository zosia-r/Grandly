from datetime import datetime, timedelta, timezone
from uuid import UUID, uuid4
from zoneinfo import ZoneInfo

import pytest
from sqlalchemy import func, select

from app.core.security import get_verified_token
from app.main import app
from app.models import Alert, AlertType, Occurrence, OccurrenceStatus, Reminder

URL = "/api/v1/reminders/"


def senior_reminders_url(senior_id: str) -> str:
    return f"/api/v1/seniors/{senior_id}/reminders"


@pytest.fixture(autouse=True)
async def caregiver(sign_in, make_caregiver) -> dict:
    """The registered caregiver the test's requests are sent as."""
    user = sign_in()
    return await make_caregiver(firebase_uid=user.uid)


@pytest.fixture
def make_senior(make_senior, caregiver):
    """Seniors belong to the signed-in caregiver unless another caregiver is given."""

    async def _make(caregiver_id: str | None = None, **overrides) -> dict:
        return await make_senior(caregiver_id or caregiver["id"], **overrides)

    return _make


async def add_occurrence(
    db,
    reminder_id: str,
    hours_from_now: int,
    status: OccurrenceStatus = OccurrenceStatus.PENDING,
    moved: bool = False,
) -> UUID:
    """Insert an occurrence directly, at any time relative to now, and return its id."""
    original = datetime.now(timezone.utc).replace(microsecond=0) + timedelta(hours=hours_from_now)
    occurrence = Occurrence(
        reminder_id=UUID(reminder_id),
        original_scheduled_at=original,
        scheduled_at=original + timedelta(hours=1) if moved else original,
        status=status,
    )
    db.add(occurrence)
    await db.commit()
    return occurrence.id


async def remaining_occurrence_ids(db, reminder_id: str) -> set[UUID]:
    result = await db.scalars(
        select(Occurrence.id).where(Occurrence.reminder_id == UUID(reminder_id))
    )
    return set(result.all())


# ============================================================
# CREATE
# ============================================================

async def test_create_one_time_reminder(client, make_senior, category_ids):
    senior = await make_senior()

    response = await client.post(
        URL,
        json={
            "senior_id": senior["id"],
            "category_id": category_ids["DOCTOR"],
            "title": "Cardiologist",
            "description": "Bring the test results",
            "starts_at_local": "2026-11-05T10:30:00",
        },
    )

    assert response.status_code == 201
    body = response.json()
    assert body["senior_id"] == senior["id"]
    assert body["category_id"] == category_ids["DOCTOR"]
    assert body["title"] == "Cardiologist"
    assert body["description"] == "Bring the test results"
    assert body["starts_at_local"] == "2026-11-05T10:30:00"
    assert body["rrule"] is None
    assert body["is_active"] is True
    assert "id" in body
    assert "created_at" in body
    assert "updated_at" in body


async def test_create_recurring_reminder_normalizes_rule(client, make_senior, category_ids):
    senior = await make_senior()

    response = await client.post(
        URL,
        json={
            "senior_id": senior["id"],
            "category_id": category_ids["MEDICATION"],
            "title": "Pills",
            "starts_at_local": "2026-10-20T08:00:00",
            "rrule": "freq=weekly;byday=mo,we,fr",
        },
    )

    assert response.status_code == 201
    assert response.json()["rrule"] == "FREQ=WEEKLY;BYDAY=MO,WE,FR"


async def test_create_reminder_blank_description_becomes_null(client, make_reminder):
    reminder = await make_reminder(description="   ")

    assert reminder["description"] is None


async def test_create_reminder_unknown_senior_returns_404(client, category_ids):
    response = await client.post(
        URL,
        json={
            "senior_id": str(uuid4()),
            "category_id": category_ids["MEDICATION"],
            "title": "Pills",
            "starts_at_local": "2026-10-20T08:00:00",
        },
    )

    assert response.status_code == 404
    assert response.json()["detail"] == "Senior not found"


async def test_create_reminder_unknown_category_returns_404(client, make_senior):
    senior = await make_senior()

    response = await client.post(
        URL,
        json={
            "senior_id": senior["id"],
            "category_id": str(uuid4()),
            "title": "Pills",
            "starts_at_local": "2026-10-20T08:00:00",
        },
    )

    assert response.status_code == 404
    assert response.json()["detail"] == "Category not found"


@pytest.mark.parametrize(
    "overrides",
    [
        {"title": ""},
        {"title": "   "},
        {"title": "T" * 256},
        {"description": "D" * 2001},
        {"starts_at_local": "2026-10-20T08:00:00Z"},
        {"starts_at_local": "2026-10-20T08:00:00+02:00"},
        {"starts_at_local": "tomorrow"},
        {"rrule": "FREQ=HOURLY"},
        {"rrule": "FREQ=DAILY;UNTIL=20261001"},
        {"category_id": "not-a-uuid"},
    ],
    ids=[
        "empty-title",
        "whitespace-title",
        "title-too-long",
        "description-too-long",
        "utc-start",
        "offset-start",
        "invalid-start",
        "unsupported-rule",
        "rule-ends-before-start",
        "invalid-category-id",
    ],
)
async def test_create_reminder_invalid_payload_returns_422(
    client, make_senior, category_ids, overrides
):
    senior = await make_senior()
    payload = {
        "senior_id": senior["id"],
        "category_id": category_ids["MEDICATION"],
        "title": "Pills",
        "starts_at_local": "2026-10-20T08:00:00",
        **overrides,
    }

    response = await client.post(URL, json=payload)

    assert response.status_code == 422


@pytest.mark.parametrize("missing", ["senior_id", "category_id", "title", "starts_at_local"])
async def test_create_reminder_missing_field_returns_422(
    client, make_senior, category_ids, missing
):
    senior = await make_senior()
    payload = {
        "senior_id": senior["id"],
        "category_id": category_ids["MEDICATION"],
        "title": "Pills",
        "starts_at_local": "2026-10-20T08:00:00",
    }
    del payload[missing]

    response = await client.post(URL, json=payload)

    assert response.status_code == 422


# ============================================================
# GET
# ============================================================

async def test_get_reminder(client, make_reminder):
    reminder = await make_reminder()

    response = await client.get(f"{URL}{reminder['id']}")

    assert response.status_code == 200
    assert response.json() == reminder


async def test_get_reminder_not_found_returns_404(client):
    response = await client.get(f"{URL}{uuid4()}")

    assert response.status_code == 404


async def test_get_reminder_invalid_id_returns_422(client):
    response = await client.get(f"{URL}not-a-uuid")

    assert response.status_code == 422


# ============================================================
# LIST FOR SENIOR
# ============================================================

async def test_list_senior_reminders_only_returns_that_senior(client, make_senior, make_reminder):
    senior = await make_senior()
    other_senior = await make_senior()
    await make_reminder(senior["id"], title="Morning pills")
    await make_reminder(other_senior["id"], title="Other senior's pills")

    response = await client.get(senior_reminders_url(senior["id"]))

    assert response.status_code == 200
    body = response.json()
    assert body["total"] == 1
    assert [r["title"] for r in body["items"]] == ["Morning pills"]


async def test_list_senior_reminders_sorted_by_start_then_title(client, make_senior, make_reminder):
    senior = await make_senior()
    await make_reminder(senior["id"], title="Evening", starts_at_local="2026-10-20T20:00:00")
    await make_reminder(senior["id"], title="B morning", starts_at_local="2026-10-20T08:00:00")
    await make_reminder(senior["id"], title="A morning", starts_at_local="2026-10-20T08:00:00")

    response = await client.get(senior_reminders_url(senior["id"]))

    titles = [r["title"] for r in response.json()["items"]]
    assert titles == ["A morning", "B morning", "Evening"]


async def test_list_senior_reminders_hides_deleted_unless_requested(
    client, make_senior, make_reminder
):
    senior = await make_senior()
    await make_reminder(senior["id"], title="Active")
    deleted = await make_reminder(senior["id"], title="Deleted")
    await client.delete(f"{URL}{deleted['id']}")

    default = (await client.get(senior_reminders_url(senior["id"]))).json()
    with_inactive = (
        await client.get(senior_reminders_url(senior["id"]), params={"include_inactive": True})
    ).json()

    assert [r["title"] for r in default["items"]] == ["Active"]
    assert default["total"] == 1
    assert {r["title"] for r in with_inactive["items"]} == {"Active", "Deleted"}
    assert with_inactive["total"] == 2


async def test_list_senior_reminders_pagination(client, make_senior, make_reminder):
    senior = await make_senior()
    for title in ["A", "B", "C"]:
        await make_reminder(senior["id"], title=title)

    first_page = (
        await client.get(senior_reminders_url(senior["id"]), params={"page": 1, "limit": 2})
    ).json()
    second_page = (
        await client.get(senior_reminders_url(senior["id"]), params={"page": 2, "limit": 2})
    ).json()

    assert [r["title"] for r in first_page["items"]] == ["A", "B"]
    assert [r["title"] for r in second_page["items"]] == ["C"]
    assert first_page["total"] == 3
    assert first_page["total_pages"] == 2


async def test_list_senior_reminders_empty(client, make_senior):
    senior = await make_senior()

    response = await client.get(senior_reminders_url(senior["id"]))

    assert response.status_code == 200
    assert response.json() == {
        "items": [],
        "total": 0,
        "page": 1,
        "limit": 20,
        "total_pages": 0,
    }


async def test_list_senior_reminders_unknown_senior_returns_404(client):
    response = await client.get(senior_reminders_url(str(uuid4())))

    assert response.status_code == 404


# ============================================================
# UPDATE
# ============================================================

async def test_update_reminder_changes_only_sent_fields(client, make_reminder):
    reminder = await make_reminder(title="Pills", description="After breakfast")

    response = await client.patch(f"{URL}{reminder['id']}", json={"title": "Vitamin D"})

    assert response.status_code == 200
    body = response.json()
    assert body["title"] == "Vitamin D"
    assert body["description"] == "After breakfast"
    assert body["rrule"] == reminder["rrule"]
    assert body["starts_at_local"] == reminder["starts_at_local"]

    stored = (await client.get(f"{URL}{reminder['id']}")).json()
    assert stored["title"] == "Vitamin D"


async def test_update_reminder_category(client, make_reminder, category_ids):
    reminder = await make_reminder()

    response = await client.patch(
        f"{URL}{reminder['id']}", json={"category_id": category_ids["MEASUREMENT"]}
    )

    assert response.status_code == 200
    assert response.json()["category_id"] == category_ids["MEASUREMENT"]


async def test_update_reminder_rrule_to_null_makes_it_one_time(client, make_reminder):
    reminder = await make_reminder(rrule="FREQ=DAILY")

    response = await client.patch(f"{URL}{reminder['id']}", json={"rrule": None})

    assert response.status_code == 200
    assert response.json()["rrule"] is None


async def test_update_reminder_clear_description(client, make_reminder):
    reminder = await make_reminder(description="After breakfast")

    response = await client.patch(f"{URL}{reminder['id']}", json={"description": None})

    assert response.status_code == 200
    assert response.json()["description"] is None


async def test_update_reminder_rule_checked_against_new_start(client, make_reminder):
    # The rule ends in December, moving the start to next year leaves no dates
    reminder = await make_reminder(
        starts_at_local="2026-10-20T08:00:00", rrule="FREQ=DAILY;UNTIL=20261231"
    )

    response = await client.patch(
        f"{URL}{reminder['id']}", json={"starts_at_local": "2027-01-10T08:00:00"}
    )

    assert response.status_code == 422
    assert "does not produce any dates" in response.json()["detail"]


@pytest.mark.parametrize(
    "payload",
    [
        {},
        {"title": None},
        {"category_id": None},
        {"starts_at_local": None},
        {"title": ""},
        {"title": "T" * 256},
        {"starts_at_local": "2026-10-20T08:00:00Z"},
        {"rrule": "FREQ=HOURLY"},
        {"rrule": ""},
    ],
    ids=[
        "empty-body",
        "null-title",
        "null-category",
        "null-start",
        "empty-title",
        "title-too-long",
        "utc-start",
        "unsupported-rule",
        "empty-rule",
    ],
)
async def test_update_reminder_invalid_payload_returns_422(client, make_reminder, payload):
    reminder = await make_reminder()

    response = await client.patch(f"{URL}{reminder['id']}", json=payload)

    assert response.status_code == 422
    stored = (await client.get(f"{URL}{reminder['id']}")).json()
    assert stored == reminder


async def test_update_reminder_unknown_category_returns_404(client, make_reminder):
    reminder = await make_reminder()

    response = await client.patch(f"{URL}{reminder['id']}", json={"category_id": str(uuid4())})

    assert response.status_code == 404
    assert response.json()["detail"] == "Category not found"


async def test_update_reminder_not_found_returns_404(client):
    response = await client.patch(f"{URL}{uuid4()}", json={"title": "Pills"})

    assert response.status_code == 404


async def test_update_deleted_reminder_returns_409(client, make_reminder):
    reminder = await make_reminder()
    await client.delete(f"{URL}{reminder['id']}")

    response = await client.patch(f"{URL}{reminder['id']}", json={"title": "Pills"})

    assert response.status_code == 409


@pytest.mark.parametrize(
    "payload",
    [
        {"starts_at_local": "2026-10-20T09:00:00"},
        {"rrule": "FREQ=WEEKLY"},
        {"rrule": None},
    ],
    ids=["new-start", "new-rule", "rule-removed"],
)
async def test_update_reminder_schedule_removes_future_pending_occurrences(
    client, db, make_reminder, payload
):
    reminder = await make_reminder()
    future_pending = await add_occurrence(db, reminder["id"], hours_from_now=5)
    future_moved = await add_occurrence(db, reminder["id"], hours_from_now=6, moved=True)
    future_cancelled = await add_occurrence(
        db, reminder["id"], hours_from_now=7, status=OccurrenceStatus.CANCELLED
    )

    response = await client.patch(f"{URL}{reminder['id']}", json=payload)

    assert response.status_code == 200
    remaining = await remaining_occurrence_ids(db, reminder["id"])
    assert future_pending not in remaining
    assert remaining == {future_moved, future_cancelled}


@pytest.mark.parametrize(
    "payload",
    [{"starts_at_local": "2026-10-20T09:00:00"}, {"rrule": "FREQ=WEEKLY"}],
    ids=["new-start", "new-rule"],
)
async def test_update_reminder_schedule_with_history(client, db, make_reminder, payload):
    reminder = await make_reminder()
    future_pending = await add_occurrence(db, reminder["id"], hours_from_now=5)
    future_moved = await add_occurrence(db, reminder["id"], hours_from_now=6, moved=True)
    past_pending = await add_occurrence(db, reminder["id"], hours_from_now=-5)
    past_done = await add_occurrence(
        db, reminder["id"], hours_from_now=-4, status=OccurrenceStatus.DONE
    )

    response = await client.patch(f"{URL}{reminder['id']}", json=payload)

    assert response.status_code == 200
    new_id = response.json()["id"]
    assert await remaining_occurrence_ids(db, reminder["id"]) == {past_pending, past_done}
    remaining_new = await remaining_occurrence_ids(db, new_id)
    assert future_pending not in remaining_new
    assert remaining_new == {future_moved}


async def test_update_reminder_title_keeps_occurrences(client, db, make_reminder):
    reminder = await make_reminder()
    future_pending = await add_occurrence(db, reminder["id"], hours_from_now=5)

    response = await client.patch(f"{URL}{reminder['id']}", json={"title": "Vitamin D"})

    assert response.status_code == 200
    assert await remaining_occurrence_ids(db, reminder["id"]) == {future_pending}


# ============================================================
# VERSIONS: an edit of a reminder with history makes a new one
# ============================================================
# The default reminder starts on 20 October 2026, daily at 8:00 in Warsaw (6:00 UTC then)

def occurrences_url(senior_id: str) -> str:
    return f"/api/v1/seniors/{senior_id}/occurrences"


async def add_occurrence_at(
    db, reminder_id: str, original_scheduled_at: datetime, status: OccurrenceStatus
) -> UUID:
    occurrence = Occurrence(
        reminder_id=UUID(reminder_id),
        original_scheduled_at=original_scheduled_at,
        scheduled_at=original_scheduled_at,
        status=status,
    )
    db.add(occurrence)
    await db.commit()
    return occurrence.id


async def load_reminder(db, reminder_id: str) -> Reminder:
    db.expire_all()
    return await db.get(Reminder, UUID(reminder_id))


async def test_update_reminder_with_history_makes_new_version(client, db, make_reminder):
    reminder = await make_reminder()
    await add_occurrence(db, reminder["id"], hours_from_now=-4, status=OccurrenceStatus.DONE)

    response = await client.patch(f"{URL}{reminder['id']}", json={"title": "Vitamin D"})

    assert response.status_code == 200
    body = response.json()
    assert body["id"] != reminder["id"]
    assert body["title"] == "Vitamin D"
    assert body["is_active"] is True
    assert {key: body[key] for key in ("senior_id", "category_id", "starts_at_local", "rrule")} == {
        key: reminder[key] for key in ("senior_id", "category_id", "starts_at_local", "rrule")
    }
    old = await load_reminder(db, reminder["id"])
    assert old.title == reminder["title"]
    assert old.is_active is False
    assert str(old.replaced_by_id) == body["id"]


async def test_update_reminder_without_history_changes_it_in_place(client, db, make_reminder):
    reminder = await make_reminder()

    response = await client.patch(f"{URL}{reminder['id']}", json={"title": "Vitamin D"})

    assert response.json()["id"] == reminder["id"]
    assert await db.scalar(select(func.count()).select_from(Reminder)) == 1


async def test_update_reminder_with_unchanged_values_makes_no_version(client, db, make_reminder):
    reminder = await make_reminder()
    await add_occurrence(db, reminder["id"], hours_from_now=-4, status=OccurrenceStatus.DONE)

    response = await client.patch(
        f"{URL}{reminder['id']}", json={"title": reminder["title"], "rrule": reminder["rrule"]}
    )

    assert response.status_code == 200
    assert response.json() == reminder


async def test_history_keeps_values_from_before_the_edit(client, db, make_reminder, category_ids):
    reminder = await make_reminder()
    await add_occurrence_at(
        db, reminder["id"], datetime(2026, 10, 22, 6, 0, tzinfo=timezone.utc), OccurrenceStatus.DONE
    )

    response = await client.patch(
        f"{URL}{reminder['id']}",
        json={"title": "Vitamin D", "category_id": category_ids["MEASUREMENT"], "starts_at_local": "2026-10-20T09:00:00"},
    )

    new_id = response.json()["id"]
    past = (
        await client.get(
            occurrences_url(reminder["senior_id"]),
            params={"from": "2026-10-22T00:00:00Z", "to": "2026-10-23T00:00:00Z"},
        )
    ).json()
    assert [(o["reminder_id"], o["title"], o["category"]["code"], o["scheduled_at"], o["status"]) for o in past] == [
        (reminder["id"], "Blood pressure pills", "MEDICATION", "2026-10-22T06:00:00Z", "DONE"),
    ]
    future = (
        await client.get(
            occurrences_url(reminder["senior_id"]),
            params={"from": "2027-01-10T00:00:00Z", "to": "2027-01-11T00:00:00Z"},
        )
    ).json()
    # 9:00 in Warsaw in winter is 8:00 UTC
    assert [(o["reminder_id"], o["title"], o["scheduled_at"]) for o in future] == [
        (new_id, "Vitamin D", "2027-01-10T08:00:00Z"),
    ]


async def test_edit_stores_occurrences_the_worker_has_not_reached(client, db, make_reminder):
    reminder = await make_reminder()
    # Made two days ago, the worker has never run
    stored = await load_reminder(db, reminder["id"])
    stored.created_at = datetime.now(timezone.utc) - timedelta(days=2)
    await db.commit()

    response = await client.patch(f"{URL}{reminder['id']}", json={"title": "Vitamin D"})

    assert response.json()["id"] != reminder["id"]
    rows = (
        await db.scalars(select(Occurrence).where(Occurrence.reminder_id == UUID(reminder["id"])))
    ).all()
    assert len(rows) == 2
    assert {row.status for row in rows} == {OccurrenceStatus.PENDING}


async def test_second_edit_points_every_old_version_to_newest(client, db, make_reminder):
    reminder = await make_reminder()
    await add_occurrence(db, reminder["id"], hours_from_now=-4, status=OccurrenceStatus.DONE)
    second = (await client.patch(f"{URL}{reminder['id']}", json={"title": "Vitamin D"})).json()
    await add_occurrence(db, second["id"], hours_from_now=-3, status=OccurrenceStatus.DONE)

    third = (await client.patch(f"{URL}{second['id']}", json={"title": "Vitamin D3"})).json()

    assert third["id"] not in (reminder["id"], second["id"])
    assert str((await load_reminder(db, reminder["id"])).replaced_by_id) == third["id"]
    assert str((await load_reminder(db, second["id"])).replaced_by_id) == third["id"]


async def test_old_id_leads_to_newest_version(client, db, make_reminder):
    reminder = await make_reminder()
    await add_occurrence(db, reminder["id"], hours_from_now=-4, status=OccurrenceStatus.DONE)
    newest = (await client.patch(f"{URL}{reminder['id']}", json={"title": "Vitamin D"})).json()

    read = await client.get(f"{URL}{reminder['id']}")
    edited = await client.patch(f"{URL}{reminder['id']}", json={"description": "After lunch"})
    deleted = await client.delete(f"{URL}{reminder['id']}")

    assert read.json()["id"] == newest["id"]
    assert edited.json()["id"] == newest["id"]
    assert edited.json()["description"] == "After lunch"
    assert deleted.status_code == 204
    assert (await load_reminder(db, newest["id"])).is_active is False


async def test_list_senior_reminders_shows_only_newest_version(client, db, make_reminder):
    reminder = await make_reminder()
    await add_occurrence(db, reminder["id"], hours_from_now=-4, status=OccurrenceStatus.DONE)
    newest = (await client.patch(f"{URL}{reminder['id']}", json={"title": "Vitamin D"})).json()

    for params in ({}, {"include_inactive": True}):
        listed = (await client.get(senior_reminders_url(reminder["senior_id"]), params=params)).json()
        assert [r["id"] for r in listed["items"]] == [newest["id"]]


# ============================================================
# DELETE
# ============================================================

async def test_delete_reminder_deactivates_it(client, make_reminder):
    reminder = await make_reminder()

    response = await client.delete(f"{URL}{reminder['id']}")

    assert response.status_code == 204
    assert response.content == b""
    stored = (await client.get(f"{URL}{reminder['id']}")).json()
    assert stored["is_active"] is False


async def test_delete_reminder_twice_returns_204(client, make_reminder):
    reminder = await make_reminder()
    await client.delete(f"{URL}{reminder['id']}")

    response = await client.delete(f"{URL}{reminder['id']}")

    assert response.status_code == 204


async def test_delete_reminder_not_found_returns_404(client):
    response = await client.delete(f"{URL}{uuid4()}")

    assert response.status_code == 404


def start_of_local_today(timezone_name: str) -> datetime:
    local_now = datetime.now(ZoneInfo(timezone_name))
    return local_now.replace(hour=0, minute=0, second=0, microsecond=0).astimezone(timezone.utc)


async def test_delete_reminder_removes_todays_unfinished_and_keeps_history(
    client, db, make_senior, make_reminder
):
    senior = await make_senior()
    reminder = await make_reminder(senior["id"])
    today = start_of_local_today(senior["timezone"])

    async def add(at: datetime, status: OccurrenceStatus) -> UUID:
        return await add_occurrence_at(db, reminder["id"], at, status)

    yesterday_missed = await add(today - timedelta(hours=3), OccurrenceStatus.MISSED)
    yesterday_pending = await add(today - timedelta(hours=2), OccurrenceStatus.PENDING)
    today_done = await add(today + timedelta(minutes=1), OccurrenceStatus.DONE)
    today_skipped = await add(today + timedelta(minutes=2), OccurrenceStatus.SKIPPED)
    await add(today + timedelta(minutes=3), OccurrenceStatus.MISSED)
    await add(today + timedelta(minutes=4), OccurrenceStatus.PENDING)
    await add(today + timedelta(days=1, hours=1), OccurrenceStatus.PENDING)
    await add_occurrence(db, reminder["id"], hours_from_now=30, moved=True)

    response = await client.delete(f"{URL}{reminder['id']}")

    assert response.status_code == 204
    remaining = await remaining_occurrence_ids(db, reminder["id"])
    assert remaining == {yesterday_missed, yesterday_pending, today_done, today_skipped}


async def test_delete_reminder_removes_alerts_of_todays_missed_occurrences(
    client, db, make_senior, make_reminder
):
    senior = await make_senior()
    reminder = await make_reminder(senior["id"])
    today = start_of_local_today(senior["timezone"])
    yesterday_missed = await add_occurrence_at(
        db, reminder["id"], today - timedelta(hours=3), OccurrenceStatus.MISSED
    )
    today_missed = await add_occurrence_at(
        db, reminder["id"], today + timedelta(minutes=1), OccurrenceStatus.MISSED
    )
    for occurrence_id in (yesterday_missed, today_missed):
        db.add(Alert(senior_id=UUID(senior["id"]), occurrence_id=occurrence_id, type=AlertType.MISSED_TASK))
    await db.commit()

    await client.delete(f"{URL}{reminder['id']}")

    db.expire_all()
    alerted = await db.scalars(select(Alert.occurrence_id).where(Alert.senior_id == UUID(senior["id"])))
    assert alerted.all() == [yesterday_missed]


# ============================================================
# ACCESS
# ============================================================

@pytest.fixture
async def someone_elses_senior(make_caregiver, make_senior) -> dict:
    """A senior of another caregiver than the signed-in one."""
    other_caregiver = await make_caregiver()
    return await make_senior(other_caregiver["id"])


def reminder_payload(senior_id: str, category_ids: dict[str, str]) -> dict:
    return {
        "senior_id": senior_id,
        "category_id": category_ids["EVENT"],
        "title": "Coffee with Ewa",
        "starts_at_local": "2026-11-05T15:00:00",
    }


async def test_create_reminder_for_other_caregivers_senior_returns_404(
    client, db, someone_elses_senior, category_ids
):
    response = await client.post(URL, json=reminder_payload(someone_elses_senior["id"], category_ids))

    assert response.status_code == 404
    assert response.json()["detail"] == "Senior not found"
    assert await db.scalar(select(func.count()).select_from(Reminder)) == 0


async def test_create_reminder_from_seniors_own_phone(client, make_senior, category_ids, sign_in_senior):
    senior = await make_senior()
    sign_in_senior(senior["id"])

    response = await client.post(URL, json=reminder_payload(senior["id"], category_ids))

    assert response.status_code == 201
    assert response.json()["senior_id"] == senior["id"]


async def test_create_reminder_for_another_senior_from_phone_returns_404(
    client, make_senior, category_ids, sign_in_senior
):
    own = await make_senior()
    other = await make_senior()
    sign_in_senior(own["id"])

    response = await client.post(URL, json=reminder_payload(other["id"], category_ids))

    assert response.status_code == 404


@pytest.mark.parametrize(
    "method, body",
    [("GET", None), ("PATCH", {"title": "Changed"}), ("DELETE", None)],
)
async def test_other_caregivers_reminder_returns_404(
    client, db, someone_elses_senior, make_reminder, method, body
):
    reminder = await make_reminder(someone_elses_senior["id"])

    response = await client.request(method, f"{URL}{reminder['id']}", json=body)

    assert response.status_code == 404
    assert response.json()["detail"] == "Reminder not found"
    stored = await db.get(Reminder, UUID(reminder["id"]))
    await db.refresh(stored)
    assert stored.title == reminder["title"]
    assert stored.is_active is True


@pytest.mark.parametrize(
    "method, body, expected_status",
    [("GET", None, 200), ("PATCH", {"title": "Changed"}, 200), ("DELETE", None, 204)],
)
async def test_reminder_from_seniors_own_phone(
    client, make_reminder, sign_in_senior, method, body, expected_status
):
    reminder = await make_reminder()
    sign_in_senior(reminder["senior_id"])

    response = await client.request(method, f"{URL}{reminder['id']}", json=body)

    assert response.status_code == expected_status


async def test_another_seniors_reminder_from_phone_returns_404(client, make_senior, make_reminder, sign_in_senior):
    own = await make_senior()
    reminder = await make_reminder()
    sign_in_senior(own["id"])

    response = await client.get(f"{URL}{reminder['id']}")

    assert response.status_code == 404


async def test_list_other_caregivers_senior_reminders_returns_404(client, someone_elses_senior, make_reminder):
    await make_reminder(someone_elses_senior["id"])

    response = await client.get(senior_reminders_url(someone_elses_senior["id"]))

    assert response.status_code == 404


async def test_list_senior_reminders_from_seniors_own_phone(client, make_reminder, sign_in_senior):
    reminder = await make_reminder()
    sign_in_senior(reminder["senior_id"])

    response = await client.get(senior_reminders_url(reminder["senior_id"]))

    assert response.status_code == 200
    assert [item["id"] for item in response.json()["items"]] == [reminder["id"]]


@pytest.mark.parametrize(
    "method, path, body",
    [
        ("POST", "", {}),
        ("GET", "{id}", None),
        ("PATCH", "{id}", {"title": "Changed"}),
        ("DELETE", "{id}", None),
    ],
)
async def test_reminder_endpoints_without_token_return_401(client, make_reminder, method, path, body):
    reminder = await make_reminder()
    app.dependency_overrides.pop(get_verified_token)

    response = await client.request(method, URL + path.format(id=reminder["id"]), json=body)

    assert response.status_code == 401


async def test_list_senior_reminders_without_token_returns_401(client, make_senior):
    senior = await make_senior()
    app.dependency_overrides.pop(get_verified_token)

    response = await client.get(senior_reminders_url(senior["id"]))

    assert response.status_code == 401
