from datetime import datetime, time, timezone
from uuid import UUID

import pytest
from sqlalchemy import select

from app.models import (
    Alert,
    AlertType,
    Category,
    Occurrence,
    OccurrenceStatus,
    Reminder,
    Senior,
    WakeUp,
    WorkerState,
)
from app.models.senior import Sex
from app.worker.jobs import alert_missing_wake_ups, mark_missed, save_due_occurrences

# Dates in January 2027: Warsaw is UTC+1, 8:00 local = 7:00 UTC


def utc(*args) -> datetime:
    return datetime(*args, tzinfo=timezone.utc)


@pytest.fixture
async def caregiver(sign_in, make_caregiver) -> dict:
    """The registered caregiver the test's requests are sent as."""
    user = sign_in()
    return await make_caregiver(firebase_uid=user.uid)


@pytest.fixture
def add_senior(db, caregiver):
    """Insert a paired senior directly, so the check-in time and pairing can be set."""

    async def _add(**overrides) -> Senior:
        senior = Senior(
            **{
                "caregiver_id": UUID(caregiver["id"]),
                "first_name": "Jan",
                "last_name": "Kowalski",
                "sex": Sex.FEMALE,
                "paired_at": utc(2027, 1, 1, 10, 0),
                **overrides,
            }
        )
        db.add(senior)
        await db.commit()
        return senior

    return _add


@pytest.fixture
def add_reminder(db, add_senior):
    """Insert a reminder directly, created at a chosen time: daily medication at 8:00 by default."""

    async def _add(senior: Senior | None = None, category: str = "MEDICATION", **overrides) -> Reminder:
        senior = senior or await add_senior()
        reminder = Reminder(
            **{
                "senior_id": senior.id,
                "category_id": await db.scalar(select(Category.id).where(Category.code == category)),
                "title": "Blood pressure pills",
                "starts_at_local": datetime(2027, 1, 1, 8, 0),
                "rrule": "FREQ=DAILY",
                "created_at": utc(2027, 1, 10, 0, 0),
                **overrides,
            }
        )
        db.add(reminder)
        await db.commit()
        return reminder

    return _add


async def add_row(db, reminder: Reminder, original: datetime, **values) -> Occurrence:
    row = Occurrence(
        **{"reminder_id": reminder.id, "original_scheduled_at": original, "scheduled_at": original, **values}
    )
    db.add(row)
    await db.commit()
    return row


async def rows_of(db, reminder: Reminder) -> dict[datetime, OccurrenceStatus]:
    # Read the id before expiring: an expired object would be loaded again outside await
    reminder_id = reminder.id
    db.expire_all()
    rows = await db.scalars(select(Occurrence).where(Occurrence.reminder_id == reminder_id))
    return {row.original_scheduled_at: row.status for row in rows}


async def alerts(db) -> list[tuple[AlertType, UUID | None]]:
    db.expire_all()
    return [(alert.type, alert.occurrence_id) for alert in await db.scalars(select(Alert))]


# ============================================================
# STORING OCCURRENCES
# ============================================================

async def test_save_stores_occurrences_since_reminder_was_made(db, add_reminder):
    reminder = await add_reminder()

    created = await save_due_occurrences(db, utc(2027, 1, 12, 12, 0))

    assert created == 3
    assert await rows_of(db, reminder) == {
        utc(2027, 1, 10, 7, 0): OccurrenceStatus.PENDING,
        utc(2027, 1, 11, 7, 0): OccurrenceStatus.PENDING,
        utc(2027, 1, 12, 7, 0): OccurrenceStatus.PENDING,
    }
    assert await db.scalar(select(WorkerState.occurrences_saved_until)) == utc(2027, 1, 12, 12, 0)


async def test_save_continues_where_it_stopped(db, add_reminder):
    reminder = await add_reminder()
    await save_due_occurrences(db, utc(2027, 1, 12, 12, 0))

    again = await save_due_occurrences(db, utc(2027, 1, 12, 12, 0))
    next_day = await save_due_occurrences(db, utc(2027, 1, 13, 12, 0))

    assert again == 0
    assert next_day == 1
    assert len(await rows_of(db, reminder)) == 4


async def test_save_keeps_existing_rows(db, add_reminder):
    reminder = await add_reminder()
    await add_row(db, reminder, utc(2027, 1, 11, 7, 0), status=OccurrenceStatus.DONE)

    created = await save_due_occurrences(db, utc(2027, 1, 12, 12, 0))

    assert created == 2
    assert (await rows_of(db, reminder))[utc(2027, 1, 11, 7, 0)] == OccurrenceStatus.DONE


async def test_save_skips_deleted_reminders(db, add_reminder):
    reminder = await add_reminder(is_active=False)

    assert await save_due_occurrences(db, utc(2027, 1, 12, 12, 0)) == 0
    assert await rows_of(db, reminder) == {}


async def test_list_does_not_calculate_times_already_saved(client, db, caregiver, add_reminder):
    reminder = await add_reminder()
    await save_due_occurrences(db, utc(2027, 1, 12, 12, 0))

    response = await client.get(
        f"/api/v1/seniors/{reminder.senior_id}/occurrences",
        params={"from": "2027-01-08T00:00:00Z", "to": "2027-01-14T00:00:00Z"},
    )

    # Nothing before the reminder was made; saved rows, then calculated times after the worker
    items = [(item["scheduled_at"], item["id"] is not None) for item in response.json()]
    assert items == [
        ("2027-01-10T07:00:00Z", True),
        ("2027-01-11T07:00:00Z", True),
        ("2027-01-12T07:00:00Z", True),
        ("2027-01-13T07:00:00Z", False),
    ]


# ============================================================
# MISSED TASKS
# ============================================================

async def test_mark_missed_after_grace_time_with_alert(db, add_reminder):
    reminder = await add_reminder()
    row_id = (await add_row(db, reminder, utc(2027, 1, 10, 7, 0))).id

    before = await mark_missed(db, utc(2027, 1, 10, 7, 29))
    after = await mark_missed(db, utc(2027, 1, 10, 7, 30))
    again = await mark_missed(db, utc(2027, 1, 10, 7, 31))

    assert (before, after, again) == (0, 1, 0)
    assert await rows_of(db, reminder) == {utc(2027, 1, 10, 7, 0): OccurrenceStatus.MISSED}
    assert await alerts(db) == [(AlertType.MISSED_TASK, row_id)]


async def test_mark_missed_counts_from_moved_time(db, add_reminder):
    reminder = await add_reminder()
    await add_row(db, reminder, utc(2027, 1, 10, 7, 0), scheduled_at=utc(2027, 1, 10, 12, 0))

    assert await mark_missed(db, utc(2027, 1, 10, 8, 0)) == 0
    assert await mark_missed(db, utc(2027, 1, 10, 12, 30)) == 1


@pytest.mark.parametrize(
    "status",
    [OccurrenceStatus.DONE, OccurrenceStatus.SKIPPED, OccurrenceStatus.CANCELLED],
)
async def test_mark_missed_leaves_other_statuses(db, add_reminder, status):
    reminder = await add_reminder()
    await add_row(db, reminder, utc(2027, 1, 10, 7, 0), status=status)

    assert await mark_missed(db, utc(2027, 1, 11, 7, 0)) == 0


async def test_mark_missed_only_for_categories_to_confirm(db, add_reminder):
    reminder = await add_reminder(category="EVENT")
    await add_row(db, reminder, utc(2027, 1, 10, 7, 0))

    assert await mark_missed(db, utc(2027, 1, 11, 7, 0)) == 0


async def test_mark_missed_long_ago_without_alert(db, add_reminder):
    # E.g. the worker was stopped for days
    reminder = await add_reminder()
    await add_row(db, reminder, utc(2027, 1, 10, 7, 0))

    assert await mark_missed(db, utc(2027, 1, 12, 7, 31)) == 1
    assert await alerts(db) == []


async def test_mark_missed_skips_deleted_reminders(db, add_reminder):
    reminder = await add_reminder(is_active=False)
    await add_row(db, reminder, utc(2027, 1, 10, 7, 0))

    assert await mark_missed(db, utc(2027, 1, 11, 7, 0)) == 0


async def test_mark_missed_in_history_of_edited_reminder(db, add_reminder):
    newest = await add_reminder()
    old = await add_reminder(is_active=False, replaced_by_id=newest.id)
    await add_row(db, old, utc(2027, 1, 10, 7, 0))

    assert await mark_missed(db, utc(2027, 1, 10, 7, 30)) == 1


# ============================================================
# NO MORNING CHECK-IN
# ============================================================
# Check-in expected by 9:00 in Warsaw = 8:00 UTC

async def test_no_wake_up_alert_after_check_in_time(db, add_senior):
    await add_senior(wake_up_alert_time=time(9, 0))

    before = await alert_missing_wake_ups(db, utc(2027, 1, 10, 7, 59))
    after = await alert_missing_wake_ups(db, utc(2027, 1, 10, 8, 0))
    again = await alert_missing_wake_ups(db, utc(2027, 1, 10, 12, 0))
    next_day = await alert_missing_wake_ups(db, utc(2027, 1, 11, 8, 0))

    assert (before, after, again, next_day) == (0, 1, 0, 1)
    assert await alerts(db) == [(AlertType.NO_WAKE_UP, None)] * 2


async def test_no_wake_up_alert_when_checked_in(db, add_senior):
    senior = await add_senior(wake_up_alert_time=time(9, 0))
    db.add(WakeUp(senior_id=senior.id, local_date=datetime(2027, 1, 10).date(), woke_up_at=utc(2027, 1, 10, 6, 30)))
    await db.commit()

    assert await alert_missing_wake_ups(db, utc(2027, 1, 10, 8, 0)) == 0


@pytest.mark.parametrize(
    "overrides",
    [{"wake_up_alert_time": None}, {"wake_up_alert_time": time(9, 0), "paired_at": None}],
    ids=["no-check-in-time", "not-paired"],
)
async def test_no_wake_up_alert_not_expected(db, add_senior, overrides):
    await add_senior(**overrides)

    assert await alert_missing_wake_ups(db, utc(2027, 1, 10, 12, 0)) == 0


async def test_no_wake_up_alert_uses_senior_timezone(db, add_senior):
    # 9:00 in New York in winter is 14:00 UTC
    await add_senior(wake_up_alert_time=time(9, 0), timezone="America/New_York")

    assert await alert_missing_wake_ups(db, utc(2027, 1, 10, 13, 59)) == 0
    assert await alert_missing_wake_ups(db, utc(2027, 1, 10, 14, 0)) == 1


async def test_no_wake_up_alert_for_yesterday_does_not_count_today(db, add_senior):
    senior = await add_senior(wake_up_alert_time=time(9, 0))
    db.add(Alert(senior_id=senior.id, type=AlertType.NO_WAKE_UP, created_at=utc(2027, 1, 9, 8, 0)))
    await db.commit()

    assert await alert_missing_wake_ups(db, utc(2027, 1, 10, 8, 0)) == 1
