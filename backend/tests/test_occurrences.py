from datetime import datetime, timezone
from uuid import UUID, uuid4

import pytest
from sqlalchemy import select

from app.core.security import get_verified_token
from app.main import app
from app.models import Alert, AlertType, Occurrence, OccurrenceStatus

# Dates in January 2027: Warsaw is UTC+1, and far enough from today that no
# occurrences are stored automatically for them


def occurrences_url(senior_id: str) -> str:
    return f"/api/v1/seniors/{senior_id}/occurrences"


def utc(*args) -> datetime:
    return datetime(*args, tzinfo=timezone.utc)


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


async def add_stored(
    db,
    reminder_id: str,
    original_scheduled_at: datetime,
    scheduled_at: datetime | None = None,
    status: OccurrenceStatus = OccurrenceStatus.PENDING,
    completed_at: datetime | None = None,
) -> str:
    """Insert an occurrence row directly and return its id."""
    occurrence = Occurrence(
        reminder_id=UUID(reminder_id),
        original_scheduled_at=original_scheduled_at,
        scheduled_at=scheduled_at or original_scheduled_at,
        status=status,
        completed_at=completed_at,
    )
    db.add(occurrence)
    await db.commit()
    return str(occurrence.id)


async def get_occurrences(client, senior_id: str, range_start: str, range_end: str) -> list[dict]:
    response = await client.get(
        occurrences_url(senior_id), params={"from": range_start, "to": range_end}
    )
    assert response.status_code == 200, response.text
    return response.json()


# ============================================================
# CALCULATED FROM RULES
# ============================================================

async def test_daily_reminder_produces_calculated_occurrences(client, make_senior, make_reminder):
    senior = await make_senior()
    reminder = await make_reminder(
        senior["id"],
        title="Blood pressure pills",
        description="After breakfast",
        starts_at_local="2027-01-01T08:00:00",
        rrule="FREQ=DAILY",
    )

    items = await get_occurrences(client, senior["id"], "2027-01-10T00:00:00Z", "2027-01-13T00:00:00Z")

    assert [item["scheduled_at"] for item in items] == [
        "2027-01-10T07:00:00Z",
        "2027-01-11T07:00:00Z",
        "2027-01-12T07:00:00Z",
    ]
    first = items[0]
    assert first["id"] is None
    assert first["reminder_id"] == reminder["id"]
    assert first["original_scheduled_at"] == first["scheduled_at"]
    assert first["status"] == "PENDING"
    assert first["completed_at"] is None
    assert first["title"] == "Blood pressure pills"
    assert first["description"] == "After breakfast"
    assert first["category"]["code"] == "MEDICATION"
    assert first["category"]["requires_confirmation"] is True
    assert first["category"]["show_in_calendar"] is False


async def test_occurrences_use_senior_timezone(client, make_senior, make_reminder):
    senior = await make_senior(timezone="America/New_York")
    await make_reminder(senior["id"], starts_at_local="2027-01-01T08:00:00", rrule="FREQ=DAILY")

    items = await get_occurrences(client, senior["id"], "2027-01-10T00:00:00Z", "2027-01-11T00:00:00Z")

    # 8:00 in New York in winter is 13:00 UTC
    assert [item["scheduled_at"] for item in items] == ["2027-01-10T13:00:00Z"]


async def test_occurrences_sorted_by_time_then_title(client, make_senior, make_reminder):
    senior = await make_senior()
    await make_reminder(senior["id"], title="Evening", starts_at_local="2027-01-10T20:00:00", rrule=None)
    await make_reminder(senior["id"], title="B morning", starts_at_local="2027-01-10T08:00:00", rrule=None)
    await make_reminder(senior["id"], title="A morning", starts_at_local="2027-01-10T08:00:00", rrule=None)

    items = await get_occurrences(client, senior["id"], "2027-01-10T00:00:00Z", "2027-01-11T00:00:00Z")

    assert [item["title"] for item in items] == ["A morning", "B morning", "Evening"]


async def test_occurrences_only_for_that_senior(client, make_senior, make_reminder):
    senior = await make_senior()
    other_senior = await make_senior()
    await make_reminder(senior["id"], title="Mine", starts_at_local="2027-01-10T08:00:00", rrule=None)
    await make_reminder(other_senior["id"], title="Other", starts_at_local="2027-01-10T08:00:00", rrule=None)

    items = await get_occurrences(client, senior["id"], "2027-01-10T00:00:00Z", "2027-01-11T00:00:00Z")

    assert [item["title"] for item in items] == ["Mine"]


async def test_no_occurrences_returns_empty_list(client, make_senior):
    senior = await make_senior()

    items = await get_occurrences(client, senior["id"], "2027-01-10T00:00:00Z", "2027-01-11T00:00:00Z")

    assert items == []


# ============================================================
# COMBINED WITH STORED ROWS
# ============================================================

async def test_stored_row_replaces_calculated_occurrence(client, db, make_senior, make_reminder):
    senior = await make_senior()
    reminder = await make_reminder(senior["id"], starts_at_local="2027-01-01T08:00:00", rrule="FREQ=DAILY")
    stored_id = await add_stored(
        db,
        reminder["id"],
        utc(2027, 1, 10, 7, 0),
        status=OccurrenceStatus.DONE,
        completed_at=utc(2027, 1, 10, 7, 5),
    )

    items = await get_occurrences(client, senior["id"], "2027-01-10T00:00:00Z", "2027-01-12T00:00:00Z")

    assert len(items) == 2
    assert items[0]["id"] == stored_id
    assert items[0]["status"] == "DONE"
    assert items[0]["completed_at"] == "2027-01-10T07:05:00Z"
    assert items[1]["id"] is None
    assert items[1]["status"] == "PENDING"


async def test_moved_occurrence_shown_at_new_time(client, db, make_senior, make_reminder):
    senior = await make_senior()
    reminder = await make_reminder(senior["id"], starts_at_local="2027-01-10T08:00:00", rrule=None)
    await add_stored(db, reminder["id"], utc(2027, 1, 10, 7, 0), scheduled_at=utc(2027, 1, 10, 9, 0))

    items = await get_occurrences(client, senior["id"], "2027-01-10T00:00:00Z", "2027-01-11T00:00:00Z")

    assert len(items) == 1
    assert items[0]["original_scheduled_at"] == "2027-01-10T07:00:00Z"
    assert items[0]["scheduled_at"] == "2027-01-10T09:00:00Z"


async def test_occurrence_moved_out_of_range_not_shown(client, db, make_senior, make_reminder):
    senior = await make_senior()
    reminder = await make_reminder(senior["id"], starts_at_local="2027-01-10T08:00:00", rrule=None)
    await add_stored(db, reminder["id"], utc(2027, 1, 10, 7, 0), scheduled_at=utc(2027, 1, 12, 7, 0))

    original_day = await get_occurrences(
        client, senior["id"], "2027-01-10T00:00:00Z", "2027-01-11T00:00:00Z"
    )
    new_day = await get_occurrences(
        client, senior["id"], "2027-01-12T00:00:00Z", "2027-01-13T00:00:00Z"
    )

    assert original_day == []
    assert [item["scheduled_at"] for item in new_day] == ["2027-01-12T07:00:00Z"]


async def test_cancelled_occurrence_returned_with_status(client, db, make_senior, make_reminder):
    senior = await make_senior()
    reminder = await make_reminder(senior["id"], starts_at_local="2027-01-10T08:00:00", rrule=None)
    await add_stored(db, reminder["id"], utc(2027, 1, 10, 7, 0), status=OccurrenceStatus.CANCELLED)

    items = await get_occurrences(client, senior["id"], "2027-01-10T00:00:00Z", "2027-01-11T00:00:00Z")

    assert [item["status"] for item in items] == ["CANCELLED"]


async def test_deleted_reminder_keeps_history_but_no_new_occurrences(
    client, db, make_senior, make_reminder
):
    senior = await make_senior()
    reminder = await make_reminder(senior["id"], starts_at_local="2027-01-01T08:00:00", rrule="FREQ=DAILY")
    await add_stored(db, reminder["id"], utc(2027, 1, 10, 7, 0), status=OccurrenceStatus.DONE)
    await client.delete(f"/api/v1/reminders/{reminder['id']}")

    items = await get_occurrences(client, senior["id"], "2027-01-10T00:00:00Z", "2027-01-13T00:00:00Z")

    assert [(item["scheduled_at"], item["status"]) for item in items] == [
        ("2027-01-10T07:00:00Z", "DONE"),
    ]


# ============================================================
# VALIDATION
# ============================================================

@pytest.mark.parametrize(
    "params",
    [
        {"from": "2027-01-10T00:00:00", "to": "2027-01-11T00:00:00Z"},
        {"from": "2027-01-10T00:00:00Z", "to": "2027-01-11T00:00:00"},
        {"from": "2027-01-11T00:00:00Z", "to": "2027-01-10T00:00:00Z"},
        {"from": "2027-01-10T00:00:00Z", "to": "2027-01-10T00:00:00Z"},
        {"from": "2027-01-01T00:00:00Z", "to": "2027-05-01T00:00:00Z"},
        {"from": "2027-01-10T00:00:00Z"},
        {"to": "2027-01-10T00:00:00Z"},
        {"from": "tomorrow", "to": "2027-01-10T00:00:00Z"},
    ],
    ids=[
        "from-without-timezone",
        "to-without-timezone",
        "to-before-from",
        "empty-range",
        "range-too-long",
        "missing-to",
        "missing-from",
        "invalid-from",
    ],
)
async def test_list_occurrences_invalid_range_returns_422(client, make_senior, params):
    senior = await make_senior()

    response = await client.get(occurrences_url(senior["id"]), params=params)

    assert response.status_code == 422


async def test_list_occurrences_unknown_senior_returns_404(client):
    response = await client.get(
        occurrences_url(str(uuid4())),
        params={"from": "2027-01-10T00:00:00Z", "to": "2027-01-11T00:00:00Z"},
    )

    assert response.status_code == 404


# ============================================================
# COMPLETE
# ============================================================
# Dates in September 2026: in the past, so completed_at is not capped to "now".
# Warsaw is UTC+2 then, 8:00 local = 6:00 UTC


def complete_url(reminder_id: str) -> str:
    return f"/api/v1/reminders/{reminder_id}/occurrences/complete"


@pytest.fixture
async def daily_pills(make_senior, make_reminder, sign_in_senior) -> dict:
    """A daily reminder; the test's requests are sent from its senior's phone."""
    senior = await make_senior()
    reminder = await make_reminder(senior["id"], starts_at_local="2026-09-01T08:00:00", rrule="FREQ=DAILY")
    sign_in_senior(senior["id"])
    return reminder


async def test_complete_calculated_occurrence(client, daily_pills):
    response = await client.post(
        complete_url(daily_pills["id"]),
        json={
            "original_scheduled_at": "2026-09-10T06:00:00Z",
            "completed_at": "2026-09-10T06:05:00Z",
        },
    )

    assert response.status_code == 200
    body = response.json()
    assert body["id"] is not None
    assert body["status"] == "DONE"
    assert body["original_scheduled_at"] == "2026-09-10T06:00:00Z"
    assert body["scheduled_at"] == "2026-09-10T06:00:00Z"
    assert body["completed_at"] == "2026-09-10T06:05:00Z"
    assert body["title"] == daily_pills["title"]

    items = await get_occurrences(
        client, daily_pills["senior_id"], "2026-09-10T00:00:00Z", "2026-09-11T00:00:00Z"
    )
    assert [(item["id"], item["status"]) for item in items] == [(body["id"], "DONE")]


async def test_complete_without_completed_at_uses_server_time(client, daily_pills):
    before = datetime.now(timezone.utc)

    response = await client.post(
        complete_url(daily_pills["id"]), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )

    completed_at = datetime.fromisoformat(response.json()["completed_at"])
    assert before <= completed_at <= datetime.now(timezone.utc)


async def test_complete_with_completed_at_in_future_is_capped_to_now(client, daily_pills):
    response = await client.post(
        complete_url(daily_pills["id"]),
        json={
            "original_scheduled_at": "2026-09-10T06:00:00Z",
            "completed_at": "2099-01-01T00:00:00Z",
        },
    )

    assert response.status_code == 200
    completed_at = datetime.fromisoformat(response.json()["completed_at"])
    assert completed_at <= datetime.now(timezone.utc)


async def test_complete_twice_returns_same_occurrence(client, daily_pills):
    payload = {
        "original_scheduled_at": "2026-09-10T06:00:00Z",
        "completed_at": "2026-09-10T06:05:00Z",
    }
    first = (await client.post(complete_url(daily_pills["id"]), json=payload)).json()

    response = await client.post(
        complete_url(daily_pills["id"]),
        json={**payload, "completed_at": "2026-09-10T07:00:00Z"},
    )

    assert response.status_code == 200
    assert response.json()["id"] == first["id"]
    assert response.json()["completed_at"] == "2026-09-10T06:05:00Z"


async def test_complete_one_time_reminder(client, make_reminder, sign_in_senior):
    reminder = await make_reminder(starts_at_local="2026-09-15T10:30:00", rrule=None)
    sign_in_senior(reminder["senior_id"])

    response = await client.post(
        complete_url(reminder["id"]), json={"original_scheduled_at": "2026-09-15T08:30:00Z"}
    )

    assert response.status_code == 200
    assert response.json()["status"] == "DONE"


async def test_complete_moved_occurrence(client, db, daily_pills):
    stored_id = await add_stored(
        db, daily_pills["id"], utc(2026, 9, 10, 6, 0), scheduled_at=utc(2026, 9, 10, 9, 0)
    )

    response = await client.post(
        complete_url(daily_pills["id"]), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )

    assert response.status_code == 200
    assert response.json()["id"] == stored_id
    assert response.json()["scheduled_at"] == "2026-09-10T09:00:00Z"
    assert response.json()["status"] == "DONE"


async def test_complete_missed_occurrence_creates_late_completion_alert(client, db, daily_pills):
    stored_id = await add_stored(
        db, daily_pills["id"], utc(2026, 9, 10, 6, 0), status=OccurrenceStatus.MISSED
    )

    response = await client.post(
        complete_url(daily_pills["id"]),
        json={
            "original_scheduled_at": "2026-09-10T06:00:00Z",
            "completed_at": "2026-09-10T06:50:00Z",
        },
    )

    assert response.status_code == 200
    assert response.json()["status"] == "DONE"
    alerts = (await db.scalars(select(Alert))).all()
    assert [(str(a.senior_id), str(a.occurrence_id), a.type) for a in alerts] == [
        (daily_pills["senior_id"], stored_id, AlertType.LATE_COMPLETION),
    ]


async def test_complete_on_time_creates_no_alert(client, db, daily_pills):
    await client.post(
        complete_url(daily_pills["id"]), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )

    assert (await db.scalars(select(Alert))).all() == []


@pytest.mark.parametrize("status", [OccurrenceStatus.SKIPPED, OccurrenceStatus.CANCELLED])
async def test_complete_skipped_or_cancelled_returns_409(client, db, daily_pills, status):
    await add_stored(db, daily_pills["id"], utc(2026, 9, 10, 6, 0), status=status)

    response = await client.post(
        complete_url(daily_pills["id"]), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )

    assert response.status_code == 409


@pytest.mark.parametrize(
    "original_scheduled_at",
    ["2026-09-10T06:30:00Z", "2026-08-31T06:00:00Z"],
    ids=["not-a-rule-time", "before-reminder-start"],
)
async def test_complete_time_without_occurrence_returns_404(
    client, daily_pills, original_scheduled_at
):
    response = await client.post(
        complete_url(daily_pills["id"]), json={"original_scheduled_at": original_scheduled_at}
    )

    assert response.status_code == 404
    assert response.json()["detail"] == "The reminder has no occurrence at this time"


async def test_complete_unknown_reminder_returns_404(client, daily_pills):
    response = await client.post(
        complete_url(str(uuid4())), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )

    assert response.status_code == 404
    assert response.json()["detail"] == "Reminder not found"


async def test_complete_deleted_reminder_returns_409(client, daily_pills):
    await client.delete(f"/api/v1/reminders/{daily_pills['id']}")

    response = await client.post(
        complete_url(daily_pills["id"]), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )

    assert response.status_code == 409


async def test_complete_history_of_edited_reminder_with_old_id(client, db, daily_pills):
    # A phone that has not loaded the new version yet confirms an occurrence from before the edit
    stored_id = await add_stored(db, daily_pills["id"], utc(2026, 9, 10, 6, 0))
    await client.patch(f"/api/v1/reminders/{daily_pills['id']}", json={"title": "Vitamin D"})

    response = await client.post(
        complete_url(daily_pills["id"]), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )
    without_row = await client.post(
        complete_url(daily_pills["id"]), json={"original_scheduled_at": "2026-09-11T06:00:00Z"}
    )

    assert response.status_code == 200
    body = response.json()
    assert (body["id"], body["reminder_id"], body["title"], body["status"]) == (
        stored_id, daily_pills["id"], daily_pills["title"], "DONE"
    )
    # Later occurrences are the new version's
    assert without_row.status_code == 404


@pytest.mark.parametrize(
    "payload",
    [
        {},
        {"original_scheduled_at": "2026-09-10T06:00:00"},
        {"original_scheduled_at": "2026-09-10T06:00:00Z", "completed_at": "2026-09-10T06:05:00"},
        {"original_scheduled_at": "yesterday"},
    ],
    ids=["missing-time", "time-without-timezone", "completed-at-without-timezone", "invalid-time"],
)
async def test_complete_invalid_payload_returns_422(client, daily_pills, payload):
    response = await client.post(complete_url(daily_pills["id"]), json=payload)

    assert response.status_code == 422


# ============================================================
# CAREGIVER CHANGES (PATCH)
# ============================================================
# The same September 2026 dates as above: 8:00 in Warsaw = 6:00 UTC

def occurrences_patch_url(reminder_id: str) -> str:
    return f"/api/v1/reminders/{reminder_id}/occurrences"


@pytest.fixture
async def caregivers_pills(make_reminder) -> dict:
    """A daily reminder of the signed-in caregiver's senior."""
    return await make_reminder(starts_at_local="2026-09-01T08:00:00", rrule="FREQ=DAILY")


async def patch_occurrence(client, reminder_id: str, **changes):
    return await client.patch(
        occurrences_patch_url(reminder_id),
        json={"original_scheduled_at": "2026-09-10T06:00:00Z", **changes},
    )


@pytest.mark.parametrize("new_status", ["SKIPPED", "CANCELLED"])
async def test_caregiver_skips_or_cancels_calculated_occurrence(client, caregivers_pills, new_status):
    response = await patch_occurrence(client, caregivers_pills["id"], status=new_status)

    assert response.status_code == 200
    body = response.json()
    assert body["id"] is not None
    assert body["status"] == new_status
    assert body["scheduled_at"] == "2026-09-10T06:00:00Z"

    items = await get_occurrences(
        client, caregivers_pills["senior_id"], "2026-09-10T00:00:00Z", "2026-09-11T00:00:00Z"
    )
    assert [(item["id"], item["status"]) for item in items] == [(body["id"], new_status)]


async def test_caregiver_moves_occurrence(client, caregivers_pills):
    response = await patch_occurrence(client, caregivers_pills["id"], scheduled_at="2026-09-10T09:30:00Z")

    assert response.status_code == 200
    body = response.json()
    assert body["original_scheduled_at"] == "2026-09-10T06:00:00Z"
    assert body["scheduled_at"] == "2026-09-10T09:30:00Z"
    assert body["status"] == "PENDING"


async def test_caregiver_restores_skipped_occurrence_at_new_time(client, db, caregivers_pills):
    await add_stored(db, caregivers_pills["id"], utc(2026, 9, 10, 6, 0), status=OccurrenceStatus.SKIPPED)

    response = await patch_occurrence(
        client, caregivers_pills["id"], status="PENDING", scheduled_at="2026-09-10T15:00:00Z"
    )

    assert response.status_code == 200
    assert response.json()["status"] == "PENDING"
    assert response.json()["scheduled_at"] == "2026-09-10T15:00:00Z"


async def test_caregiver_marks_done_now(client, db, caregivers_pills):
    before = datetime.now(timezone.utc)

    response = await patch_occurrence(client, caregivers_pills["id"], status="DONE")

    assert response.status_code == 200
    assert response.json()["status"] == "DONE"
    completed_at = datetime.fromisoformat(response.json()["completed_at"])
    assert before <= completed_at <= datetime.now(timezone.utc)
    assert (await db.scalars(select(Alert))).all() == []


async def test_caregiver_marks_done_with_given_time(client, caregivers_pills):
    response = await patch_occurrence(
        client, caregivers_pills["id"], status="DONE", completed_at="2026-09-10T06:15:00Z"
    )

    assert response.json()["completed_at"] == "2026-09-10T06:15:00Z"


async def test_caregiver_marks_done_time_in_future_is_capped_to_now(client, caregivers_pills):
    response = await patch_occurrence(
        client, caregivers_pills["id"], status="DONE", completed_at="2099-01-01T00:00:00Z"
    )

    assert datetime.fromisoformat(response.json()["completed_at"]) <= datetime.now(timezone.utc)


async def test_caregiver_marks_missed_occurrence_done_without_alert(client, db, caregivers_pills):
    stored_id = await add_stored(db, caregivers_pills["id"], utc(2026, 9, 10, 6, 0), status=OccurrenceStatus.MISSED)

    response = await patch_occurrence(client, caregivers_pills["id"], status="DONE")

    assert response.json()["id"] == stored_id
    assert response.json()["status"] == "DONE"
    assert (await db.scalars(select(Alert))).all() == []


async def test_caregiver_marks_done_again_keeps_completed_at(client, db, caregivers_pills):
    await add_stored(
        db,
        caregivers_pills["id"],
        utc(2026, 9, 10, 6, 0),
        status=OccurrenceStatus.DONE,
        completed_at=utc(2026, 9, 10, 6, 5),
    )

    response = await patch_occurrence(client, caregivers_pills["id"], status="DONE")

    assert response.json()["completed_at"] == "2026-09-10T06:05:00Z"


async def test_caregiver_undoes_done(client, db, caregivers_pills):
    await add_stored(
        db,
        caregivers_pills["id"],
        utc(2026, 9, 10, 6, 0),
        status=OccurrenceStatus.DONE,
        completed_at=utc(2026, 9, 10, 6, 5),
    )

    response = await patch_occurrence(client, caregivers_pills["id"], status="PENDING")

    assert response.json()["status"] == "PENDING"
    assert response.json()["completed_at"] is None


async def test_moving_done_occurrence_returns_409(client, db, caregivers_pills):
    await add_stored(db, caregivers_pills["id"], utc(2026, 9, 10, 6, 0), status=OccurrenceStatus.DONE)

    response = await patch_occurrence(client, caregivers_pills["id"], scheduled_at="2026-09-10T09:00:00Z")

    assert response.status_code == 409
    assert response.json()["detail"] == "A done occurrence cannot be moved"


async def test_moving_and_marking_done_at_once_returns_409(client, caregivers_pills):
    response = await patch_occurrence(
        client, caregivers_pills["id"], status="DONE", scheduled_at="2026-09-10T09:00:00Z"
    )

    assert response.status_code == 409


async def test_moving_done_occurrence_with_status_pending(client, db, caregivers_pills):
    await add_stored(db, caregivers_pills["id"], utc(2026, 9, 10, 6, 0), status=OccurrenceStatus.DONE)

    response = await patch_occurrence(
        client, caregivers_pills["id"], status="PENDING", scheduled_at="2026-09-10T09:00:00Z"
    )

    assert response.status_code == 200
    assert response.json()["scheduled_at"] == "2026-09-10T09:00:00Z"


async def test_senior_cannot_complete_occurrence_skipped_by_caregiver(
    client, caregivers_pills, sign_in_senior
):
    await patch_occurrence(client, caregivers_pills["id"], status="SKIPPED")
    sign_in_senior(caregivers_pills["senior_id"])

    response = await client.post(
        complete_url(caregivers_pills["id"]), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )

    assert response.status_code == 409


@pytest.mark.parametrize(
    "changes",
    [
        {},
        {"status": "MISSED"},
        {"status": "SKIPPED", "completed_at": "2026-09-10T06:05:00Z"},
        {"completed_at": "2026-09-10T06:05:00Z"},
        {"scheduled_at": "2026-09-10T09:00:00"},
        {"status": "LATER"},
        {"title": "Changed"},
    ],
    ids=[
        "no-change",
        "missed",
        "completed-at-without-done",
        "only-completed-at",
        "time-without-timezone",
        "unknown-status",
        "unknown-field",
    ],
)
async def test_patch_occurrence_invalid_payload_returns_422(client, caregivers_pills, changes):
    response = await patch_occurrence(client, caregivers_pills["id"], **changes)

    assert response.status_code == 422


async def test_patch_occurrence_time_without_occurrence_returns_404(client, caregivers_pills):
    response = await client.patch(
        occurrences_patch_url(caregivers_pills["id"]),
        json={"original_scheduled_at": "2026-09-10T06:30:00Z", "status": "SKIPPED"},
    )

    assert response.status_code == 404
    assert response.json()["detail"] == "The reminder has no occurrence at this time"


async def test_patch_occurrence_unknown_reminder_returns_404(client, caregiver):
    response = await patch_occurrence(client, str(uuid4()), status="SKIPPED")

    assert response.status_code == 404
    assert response.json()["detail"] == "Reminder not found"


async def test_patch_occurrence_of_deleted_reminder_returns_409(client, caregivers_pills):
    await client.delete(f"/api/v1/reminders/{caregivers_pills['id']}")

    response = await patch_occurrence(client, caregivers_pills["id"], status="SKIPPED")

    assert response.status_code == 409


async def test_patch_other_caregivers_occurrence_returns_404(client, db, make_caregiver, make_senior, make_reminder):
    other_caregiver = await make_caregiver()
    someone_elses = await make_senior(other_caregiver["id"])
    reminder = await make_reminder(someone_elses["id"], starts_at_local="2026-09-01T08:00:00", rrule="FREQ=DAILY")

    response = await patch_occurrence(client, reminder["id"], status="SKIPPED")

    assert response.status_code == 404
    assert (await db.scalars(select(Occurrence))).all() == []


async def test_patch_occurrence_from_senior_phone_returns_403(client, caregivers_pills, sign_in_senior):
    sign_in_senior(caregivers_pills["senior_id"])

    response = await patch_occurrence(client, caregivers_pills["id"], status="SKIPPED")

    assert response.status_code == 403


async def test_patch_occurrence_without_token_returns_401(client, caregivers_pills):
    app.dependency_overrides.pop(get_verified_token)

    response = await patch_occurrence(client, caregivers_pills["id"], status="SKIPPED")

    assert response.status_code == 401


# ============================================================
# ACCESS
# ============================================================

RANGE ={"from": "2027-01-10T00:00:00Z", "to": "2027-01-11T00:00:00Z"}


async def test_list_occurrences_of_other_caregivers_senior_returns_404(client, make_caregiver, make_senior):
    other_caregiver = await make_caregiver()
    someone_elses = await make_senior(other_caregiver["id"])

    response = await client.get(occurrences_url(someone_elses["id"]), params=RANGE)

    assert response.status_code == 404


async def test_list_occurrences_from_seniors_own_phone(client, make_senior, make_reminder, sign_in_senior):
    senior = await make_senior()
    await make_reminder(senior["id"], starts_at_local="2027-01-10T08:00:00", rrule=None)
    sign_in_senior(senior["id"])

    items = await get_occurrences(client, senior["id"], RANGE["from"], RANGE["to"])

    assert len(items) == 1


async def test_list_occurrences_of_another_senior_from_phone_returns_404(client, make_senior, sign_in_senior):
    own = await make_senior()
    other = await make_senior()
    sign_in_senior(own["id"])

    response = await client.get(occurrences_url(other["id"]), params=RANGE)

    assert response.status_code == 404


async def test_list_occurrences_without_token_returns_401(client, make_senior):
    senior = await make_senior()
    app.dependency_overrides.pop(get_verified_token)

    response = await client.get(occurrences_url(senior["id"]), params=RANGE)

    assert response.status_code == 401


async def test_complete_from_caregiver_returns_403(client, db, make_reminder):
    # Caregivers change occurrences with PATCH, the confirmation is the senior's
    reminder = await make_reminder(starts_at_local="2026-09-01T08:00:00", rrule="FREQ=DAILY")

    response = await client.post(
        complete_url(reminder["id"]), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )

    assert response.status_code == 403
    assert (await db.scalars(select(Occurrence))).all() == []


async def test_complete_another_seniors_reminder_returns_404(client, db, make_senior, make_reminder, sign_in_senior):
    reminder = await make_reminder(starts_at_local="2026-09-01T08:00:00", rrule="FREQ=DAILY")
    other = await make_senior()
    sign_in_senior(other["id"])

    response = await client.post(
        complete_url(reminder["id"]), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )

    assert response.status_code == 404
    assert response.json()["detail"] == "Reminder not found"
    assert (await db.scalars(select(Occurrence))).all() == []


async def test_complete_without_token_returns_401(client, make_reminder):
    reminder = await make_reminder(starts_at_local="2026-09-01T08:00:00", rrule="FREQ=DAILY")
    app.dependency_overrides.pop(get_verified_token)

    response = await client.post(
        complete_url(reminder["id"]), json={"original_scheduled_at": "2026-09-10T06:00:00Z"}
    )

    assert response.status_code == 401
