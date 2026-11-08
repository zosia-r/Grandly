from datetime import datetime, timedelta, timezone
from uuid import UUID
from zoneinfo import ZoneInfo

import pytest
from sqlalchemy import select, update

from app.models import Occurrence, OccurrenceStatus, VoiceConsent, VoiceRecording, VoiceSession, VoiceTaskVariant
from app.models.voice import VoiceTask
from app.worker.jobs import close_abandoned_voice_sessions

CONSENT_URL = "/api/v1/voice/consent"
AVAILABILITY_URL = "/api/v1/voice/availability"
SESSIONS_URL = "/api/v1/voice/sessions"
REMINDERS_URL = "/api/v1/reminders/"

WARSAW = ZoneInfo("Europe/Warsaw")


@pytest.fixture
async def senior(make_senior, sign_in_senior) -> dict:
    """A senior whose phone sends the test's requests."""
    senior = await make_senior()
    sign_in_senior(senior["id"])
    return senior


@pytest.fixture
async def variants(db) -> None:
    db.add_all(
        VoiceTaskVariant(task=task, position=1, code=f"{task.value}_1", instruction_text=task.value, params={})
        for task in VoiceTask
    )
    await db.commit()


async def give_consent(client) -> None:
    response = await client.post(CONSENT_URL, json={"consent_text_version": "1"})
    assert response.status_code == 201, response.text


async def reminders(client, senior: dict, include_inactive: bool = False) -> list[dict]:
    response = await client.get(
        f"/api/v1/seniors/{senior['id']}/reminders", params={"include_inactive": include_inactive}
    )
    assert response.status_code == 200, response.text
    return response.json()["items"]


async def weekly_reminder(client, senior: dict) -> dict:
    (reminder,) = await reminders(client, senior)
    return reminder


async def availability(client) -> dict:
    response = await client.get(AVAILABILITY_URL)
    assert response.status_code == 200, response.text
    return response.json()


async def do_exercise(client, db) -> dict:
    """Start a session, upload one recording and complete it."""
    session = (await client.post(SESSIONS_URL)).json()
    await db.execute(
        update(VoiceRecording)
        .where(VoiceRecording.id == UUID(session["recordings"][0]["id"]))
        .values(uploaded_at=datetime.now(timezone.utc))
    )
    await db.commit()
    response = await client.post(f"{SESSIONS_URL}/{session['id']}/complete")
    assert response.status_code == 200, response.text
    return session


async def a_week_later(db) -> None:
    """Move the sessions so far a week back, as if a week had passed."""
    await db.execute(update(VoiceSession).values(created_at=VoiceSession.created_at - timedelta(days=7)))
    await db.commit()


def utc_of(local: str) -> datetime:
    return datetime.fromisoformat(local).replace(tzinfo=WARSAW).astimezone(timezone.utc)


def parse(value: str) -> datetime:
    return datetime.fromisoformat(value)


# ============================================================
# THE WEEKLY REMINDER
# ============================================================

async def test_consent_adds_weekly_reminder_at_its_time(client, senior, category_ids):
    before = datetime.now(timezone.utc).replace(second=0, microsecond=0)

    await give_consent(client)

    reminder = await weekly_reminder(client, senior)
    assert reminder["category_id"] == category_ids["VOICE_EXERCISE"]
    assert reminder["title"] == "Ćwiczenie głosowe"
    assert reminder["rrule"] == "FREQ=WEEKLY"
    # The weekday and time of the consent, in the senior's timezone, to the minute
    starts_at = utc_of(reminder["starts_at_local"])
    assert before <= starts_at <= datetime.now(timezone.utc)
    assert starts_at.second == 0


async def test_consent_again_keeps_one_reminder(client, db, senior):
    await give_consent(client)
    # The consent expired and was given again; the reminder stayed all the time
    await db.execute(update(VoiceConsent).values(expires_at=datetime(2026, 1, 1, tzinfo=timezone.utc)))
    await db.commit()

    await give_consent(client)

    assert len(await reminders(client, senior)) == 1


async def test_withdrawal_stops_the_reminder(client, senior):
    await give_consent(client)
    reminder_id = (await weekly_reminder(client, senior))["id"]

    await client.delete(CONSENT_URL)

    assert await reminders(client, senior) == []
    (stopped,) = await reminders(client, senior, include_inactive=True)
    assert (stopped["id"], stopped["is_active"]) == (reminder_id, False)


async def test_consent_after_withdrawal_adds_new_reminder(client, senior):
    await give_consent(client)
    await client.delete(CONSENT_URL)

    await give_consent(client)

    assert len(await reminders(client, senior)) == 1
    assert len(await reminders(client, senior, include_inactive=True)) == 2


# ============================================================
# PROTECTION OF THE REMINDER
# ============================================================

@pytest.mark.parametrize("by", ["senior", "caregiver"])
async def test_weekly_reminder_can_be_moved(client, db, senior, as_caregiver, by):
    await give_consent(client)
    reminder = await weekly_reminder(client, senior)
    caregiver_id = str(senior["caregiver_id"])

    async def patch():
        return await client.patch(f"{REMINDERS_URL}{reminder['id']}", json={"starts_at_local": "2026-11-12T17:30:00"})

    if by == "caregiver":
        async with as_caregiver(caregiver_id):
            response = await patch()
    else:
        response = await patch()

    assert response.status_code == 200, response.text
    assert response.json()["starts_at_local"] == "2026-11-12T17:30:00"
    assert response.json()["rrule"] == "FREQ=WEEKLY"


@pytest.mark.parametrize(
    "change",
    [
        {"title": "Coś innego"},
        {"description": "Inny opis"},
        {"rrule": "FREQ=DAILY"},
        {"rrule": None},
        {"starts_at_local": "2026-11-12T17:30:00", "rrule": "FREQ=DAILY"},
    ],
    ids=["title", "description", "rrule", "one-time", "time-and-rrule"],
)
async def test_weekly_reminder_only_time_can_change(client, senior, change):
    await give_consent(client)
    reminder = await weekly_reminder(client, senior)

    response = await client.patch(f"{REMINDERS_URL}{reminder['id']}", json=change)

    assert response.status_code == 409
    assert await weekly_reminder(client, senior) == reminder


async def test_weekly_reminder_category_cannot_change(client, senior, category_ids):
    await give_consent(client)
    reminder = await weekly_reminder(client, senior)

    response = await client.patch(f"{REMINDERS_URL}{reminder['id']}", json={"category_id": category_ids["EVENT"]})

    assert response.status_code == 409


async def test_weekly_reminder_cannot_be_deleted(client, senior):
    await give_consent(client)
    reminder = await weekly_reminder(client, senior)

    response = await client.delete(f"{REMINDERS_URL}{reminder['id']}")

    assert response.status_code == 409
    assert (await weekly_reminder(client, senior))["is_active"] is True


async def test_reminder_of_system_category_cannot_be_added(client, senior, category_ids):
    response = await client.post(
        REMINDERS_URL,
        json={
            "senior_id": senior["id"],
            "category_id": category_ids["VOICE_EXERCISE"],
            "title": "Ćwiczenie",
            "starts_at_local": "2026-11-12T10:00:00",
            "rrule": "FREQ=WEEKLY",
        },
    )

    assert response.status_code == 422


async def test_reminder_cannot_change_to_system_category(client, senior, category_ids, make_reminder):
    reminder = await make_reminder(senior["id"], category_id=category_ids["EVENT"], rrule=None)

    response = await client.patch(
        f"{REMINDERS_URL}{reminder['id']}", json={"category_id": category_ids["VOICE_EXERCISE"]}
    )

    assert response.status_code == 422


async def test_categories_tell_which_one_is_system(client, senior):
    categories = (await client.get("/api/v1/categories/")).json()

    assert {category["code"]: category["is_system"] for category in categories} == {
        "MEDICATION": False,
        "MEASUREMENT": False,
        "DOCTOR": False,
        "BIRTHDAY": False,
        "EVENT": False,
        "OTHER": False,
        "VOICE_EXERCISE": True,
    }


# ============================================================
# AVAILABILITY
# ============================================================

async def test_not_available_without_consent(client, senior, variants):
    assert await availability(client) == {
        "available": False,
        "reason": "NO_CONSENT",
        "current_window_start": None,
        "next_window_start": None,
        "open_session_id": None,
    }
    assert (await client.post(SESSIONS_URL)).status_code == 409


async def test_available_right_after_consent_for_a_week(client, senior, variants):
    await give_consent(client)
    starts_at = utc_of((await weekly_reminder(client, senior))["starts_at_local"])

    result = await availability(client)

    assert (result["available"], result["reason"], result["open_session_id"]) == (True, None, None)
    assert parse(result["current_window_start"]) == starts_at
    assert parse(result["next_window_start"]) == starts_at + timedelta(days=7)


async def test_open_session_can_be_continued(client, senior, variants):
    await give_consent(client)
    session = (await client.post(SESSIONS_URL)).json()

    result = await availability(client)

    assert (result["available"], result["open_session_id"]) == (True, session["id"])


async def test_done_for_this_week_after_a_session(client, db, senior, variants):
    await give_consent(client)
    await do_exercise(client, db)

    result = await availability(client)
    started = await client.post(SESSIONS_URL)

    assert (result["available"], result["reason"]) == (False, "DONE")
    assert started.status_code == 409


async def test_available_again_the_next_week(client, db, senior, variants):
    await give_consent(client)
    await do_exercise(client, db)
    await a_week_later(db)

    assert (await availability(client))["available"] is True
    assert (await client.post(SESSIONS_URL)).status_code == 201


async def test_expired_session_does_not_use_up_the_week(client, db, senior, variants):
    await give_consent(client)
    await client.post(SESSIONS_URL)
    await close_abandoned_voice_sessions(db, datetime.now(timezone.utc) + timedelta(days=2))

    assert (await availability(client))["available"] is True


async def test_not_yet_when_moved_ahead(client, senior, variants):
    await give_consent(client)
    reminder = await weekly_reminder(client, senior)
    ahead = (datetime.now(WARSAW) + timedelta(days=2)).replace(tzinfo=None, second=0, microsecond=0)
    await client.patch(f"{REMINDERS_URL}{reminder['id']}", json={"starts_at_local": ahead.isoformat()})

    result = await availability(client)
    started = await client.post(SESSIONS_URL)

    assert (result["available"], result["reason"]) == (False, "NOT_YET")
    assert result["current_window_start"] is None
    assert parse(result["next_window_start"]) == utc_of(ahead.isoformat())
    assert started.status_code == 409


# ============================================================
# THE CALENDAR SHOWS THE EXERCISE DONE
# ============================================================

async def weekly_occurrences(db, reminder_id: str) -> dict[datetime, OccurrenceStatus]:
    db.expire_all()
    rows = await db.scalars(select(Occurrence).where(Occurrence.reminder_id == UUID(reminder_id)))
    return {row.original_scheduled_at: row.status for row in rows}


async def test_completed_session_marks_the_week_done(client, db, senior, variants):
    await give_consent(client)
    reminder = await weekly_reminder(client, senior)

    await do_exercise(client, db)

    assert await weekly_occurrences(db, reminder["id"]) == {
        utc_of(reminder["starts_at_local"]): OccurrenceStatus.DONE,
    }


async def test_session_closed_by_the_worker_marks_the_week_done(client, db, senior, variants):
    await give_consent(client)
    reminder = await weekly_reminder(client, senior)
    session = (await client.post(SESSIONS_URL)).json()
    await db.execute(
        update(VoiceRecording)
        .where(VoiceRecording.id == UUID(session["recordings"][0]["id"]))
        .values(uploaded_at=datetime.now(timezone.utc))
    )
    await db.commit()

    await close_abandoned_voice_sessions(db, datetime.now(timezone.utc) + timedelta(days=2))

    assert await weekly_occurrences(db, reminder["id"]) == {
        utc_of(reminder["starts_at_local"]): OccurrenceStatus.DONE,
    }


async def test_expired_session_does_not_mark_the_week(client, db, senior, variants):
    await give_consent(client)
    reminder = await weekly_reminder(client, senior)
    await client.post(SESSIONS_URL)

    await close_abandoned_voice_sessions(db, datetime.now(timezone.utc) + timedelta(days=2))

    assert await weekly_occurrences(db, reminder["id"]) == {}
