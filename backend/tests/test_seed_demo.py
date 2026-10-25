from datetime import datetime, timezone
from uuid import UUID
from zoneinfo import ZoneInfo

from sqlalchemy import select
from sqlalchemy.orm import selectinload

from app.db.seed_demo import seed_demo
from app.models import Caregiver, Occurrence, Reminder, Senior
from app.services.occurrence_calculation import is_occurrence_time


async def test_seed_demo_runs(db, make_caregiver):
    caregiver = await db.get(Caregiver, UUID((await make_caregiver())["id"]))

    summary = await seed_demo(db, caregiver, now=datetime(2026, 10, 20, 12, 0, tzinfo=timezone.utc))

    assert summary.seniors > 0
    assert await db.scalar(select(Senior).where(Senior.paired_at.is_(None))) is None
    # A stored occurrence off its reminder's rule would show up twice in the calendar
    occurrences = (
        await db.scalars(
            select(Occurrence).options(selectinload(Occurrence.reminder).selectinload(Reminder.senior))
        )
    ).all()
    assert occurrences
    for occurrence in occurrences:
        reminder = occurrence.reminder
        assert is_occurrence_time(
            reminder.starts_at_local,
            reminder.rrule,
            ZoneInfo(reminder.senior.timezone),
            occurrence.original_scheduled_at,
        ), (reminder.title, occurrence.original_scheduled_at)
