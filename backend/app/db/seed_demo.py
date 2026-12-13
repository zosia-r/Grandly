"""Fills the database with demo data for one caregiver account, for presentations and manual testing.

Run from the backend folder (virtualenv activated, Postgres running):

    python -m app.db.seed_demo                                # the shared demo account
    python -m app.db.seed_demo --caregiver-email you@gmail.com
    python -m app.db.seed_demo --replace                      # remove the account's seniors first

The caregiver must exist already: sign in to the web panel with the account once.
The seniors are marked as paired, but no phone is signed in for them: to use a real phone,
pair it to a senior from the panel with a QR code.
All dates are relative to today, so the data looks fresh whenever the script is run.
"""

import argparse
import asyncio
import sys
from dataclasses import dataclass
from datetime import date, datetime, time, timedelta, timezone
from zoneinfo import ZoneInfo

from sqlalchemy import delete, func, select
from sqlalchemy.ext.asyncio import AsyncSession

import app.models  # noqa: F401  (registers all models on Base.metadata)
from app.db.session import AsyncSessionLocal
from app.models import (
    Alert,
    AlertType,
    Caregiver,
    Category,
    Occurrence,
    OccurrenceStatus,
    Reminder,
    Senior,
    WakeUp,
)
from app.models.senior import DEFAULT_TIMEZONE, Sex
from app.services.occurrence_calculation import calculate_occurrences, local_to_utc

DEMO_CAREGIVER_EMAIL = "senior.zpi@gmail.com"

# How long ago the recurring reminders start, so there is some history to show
HISTORY_DAYS = 14


@dataclass
class SeedSummary:
    seniors: int = 0
    reminders: int = 0
    occurrences: int = 0
    alerts: int = 0
    wake_ups: int = 0


class _Seeder:
    """Adds one senior's data, keeping times in the senior's timezone like the app does."""

    def __init__(self, db: AsyncSession, categories: dict[str, Category], now: datetime) -> None:
        self.db = db
        self.categories = categories
        self.now = now
        self.tz = ZoneInfo(DEFAULT_TIMEZONE)
        self.today = now.astimezone(self.tz).date()
        self.summary = SeedSummary()
        self.reminders: list[Reminder] = []
        # (reminder, UTC time) of the occurrences already added
        self.stored: set[tuple[Reminder, datetime]] = set()

    def at(self, days: int, hour: int, minute: int = 0) -> datetime:
        """Local time `days` from today (negative = in the past), without timezone."""
        return datetime.combine(self.today + timedelta(days=days), time(hour, minute))

    def utc(self, local_time: datetime) -> datetime:
        return local_to_utc(local_time, self.tz)

    def senior(
        self, caregiver: Caregiver, first_name: str, last_name: str, sex: Sex, wake_up_alert_time: time | None
    ) -> Senior:
        senior = Senior(
            caregiver=caregiver,
            first_name=first_name,
            last_name=last_name,
            sex=sex,
            timezone=DEFAULT_TIMEZONE,
            wake_up_alert_time=wake_up_alert_time,
            # Seniors are paired right after being added; this only marks them as paired,
            # no phone holds a token until a real one scans a QR code from the panel
            paired_at=self.utc(self.at(-HISTORY_DAYS, 10)),
        )
        self.db.add(senior)
        self.summary.seniors += 1
        return senior

    def reminder(
        self,
        senior: Senior,
        category: str,
        title: str,
        starts_at_local: datetime,
        rrule: str | None = None,
        description: str | None = None,
    ) -> Reminder:
        reminder = Reminder(
            senior=senior,
            category=self.categories[category],
            title=title,
            description=description,
            starts_at_local=starts_at_local,
            rrule=rrule,
        )
        self.db.add(reminder)
        self.reminders.append(reminder)
        self.summary.reminders += 1
        return reminder

    def occurrence(
        self,
        reminder: Reminder,
        local_time: datetime,
        status: OccurrenceStatus,
        completed_after: timedelta | None = None,
    ) -> Occurrence:
        scheduled_at = self.utc(local_time)
        occurrence = Occurrence(
            reminder=reminder,
            original_scheduled_at=scheduled_at,
            scheduled_at=scheduled_at,
            status=status,
            completed_at=min(scheduled_at + completed_after, self.now) if completed_after is not None else None,
        )
        self.db.add(occurrence)
        self.stored.add((reminder, scheduled_at))
        self.summary.occurrences += 1
        return occurrence

    def fill_history(self) -> None:
        """Store the past occurrences not added on purpose, like the worker stores every
        occurrence whose time has come: tasks to confirm as done on time, the rest PENDING.
        """
        for reminder in self.reminders:
            past = calculate_occurrences(
                reminder.starts_at_local, reminder.rrule, self.tz, self.utc(reminder.starts_at_local), self.now
            )
            for scheduled_at in past:
                if (reminder, scheduled_at) in self.stored:
                    continue
                local_time = scheduled_at.astimezone(self.tz).replace(tzinfo=None)
                if reminder.category.requires_confirmation:
                    self.occurrence(reminder, local_time, OccurrenceStatus.DONE, completed_after=timedelta(minutes=5))
                else:
                    self.occurrence(reminder, local_time, OccurrenceStatus.PENDING)

    def alert(
        self,
        senior: Senior,
        type: AlertType,
        created_at: datetime,
        occurrence: Occurrence | None = None,
        read: bool = False,
    ) -> None:
        self.db.add(
            Alert(
                senior=senior,
                occurrence=occurrence,
                type=type,
                created_at=created_at,
                read_at=created_at + timedelta(minutes=20) if read else None,
            )
        )
        self.summary.alerts += 1

    def wake_ups(self, senior: Senior, days_ago: range, skip: set[int], hour: int, minute: int) -> None:
        for days in days_ago:
            if days in skip:
                continue
            self.db.add(
                WakeUp(
                    senior=senior,
                    local_date=self.today - timedelta(days=days),
                    woke_up_at=self.utc(self.at(-days, hour, minute + days % 15)),
                )
            )
            self.summary.wake_ups += 1


def _add_jan(seeder: _Seeder, caregiver: Caregiver) -> None:
    """A senior with a bit of everything: missed pills, a late confirmation, a missing check-in, an SOS."""
    s = seeder
    jan = s.senior(caregiver, "Jan", "Kowalski", Sex.MALE, wake_up_alert_time=time(9, 0))
    start = -HISTORY_DAYS

    pills = s.reminder(
        jan, "MEDICATION", "Leki na ciśnienie", s.at(start, 8), "FREQ=DAILY",
        description="1 tabletka po śniadaniu, popić wodą",
    )
    vitamin = s.reminder(jan, "MEDICATION", "Witamina D", s.at(start, 20), "FREQ=DAILY")
    s.reminder(
        jan, "MEASUREMENT", "Pomiar ciśnienia", s.at(start, 9), "FREQ=WEEKLY;BYDAY=MO,TH",
        description="Zapisz wynik w zeszycie",
    )
    s.reminder(
        jan, "DOCTOR", "Wizyta u kardiologa", s.at(3, 11, 30),
        description="Przychodnia przy ul. Kwiatowej 5, gabinet 12. Zabrać wyniki badań.",
    )
    s.reminder(jan, "BIRTHDAY", "Urodziny wnuczka Tomka", s.at(10, 0), "FREQ=YEARLY")
    s.reminder(jan, "EVENT", "Klub seniora", s.at(start, 17), "FREQ=WEEKLY;BYDAY=WE")

    # The last week of morning pills: on time, except two days
    for days in range(7, 0, -1):
        local_time = s.at(-days, 8)
        if days == 3:
            missed = s.occurrence(pills, local_time, OccurrenceStatus.MISSED)
            s.alert(jan, AlertType.MISSED_TASK, s.utc(local_time) + timedelta(minutes=30), missed, read=True)
        elif days == 1:
            # Missed first, confirmed two hours late
            late = s.occurrence(pills, local_time, OccurrenceStatus.DONE, completed_after=timedelta(hours=2))
            s.alert(jan, AlertType.MISSED_TASK, s.utc(local_time) + timedelta(minutes=30), late, read=True)
            s.alert(jan, AlertType.LATE_COMPLETION, late.completed_at, late)
        else:
            s.occurrence(pills, local_time, OccurrenceStatus.DONE, completed_after=timedelta(minutes=5 + days))

    for days in range(7, 1, -1):
        s.occurrence(vitamin, s.at(-days, 20), OccurrenceStatus.DONE, completed_after=timedelta(minutes=10))
    missed_vitamin = s.occurrence(vitamin, s.at(-1, 20), OccurrenceStatus.MISSED)
    s.alert(jan, AlertType.MISSED_TASK, s.utc(s.at(-1, 20, 30)), missed_vitamin)

    # No check-in four days ago
    s.wake_ups(jan, range(7, 0, -1), skip={4}, hour=7, minute=10)
    s.alert(jan, AlertType.NO_WAKE_UP, s.utc(s.at(-4, 9)), read=True)

    s.alert(jan, AlertType.SOS, s.utc(s.at(-5, 15, 42)), read=True)


def _add_maria(seeder: _Seeder, caregiver: Caregiver) -> None:
    """A senior who handles everything on time, to contrast with Jan."""
    s = seeder
    maria = s.senior(caregiver, "Maria", "Nowak", Sex.FEMALE, wake_up_alert_time=time(8, 30))
    start = -HISTORY_DAYS

    insulin = s.reminder(
        maria, "MEDICATION", "Insulina", s.at(start, 7, 30), "FREQ=DAILY",
        description="10 jednostek przed śniadaniem",
    )
    sugar = s.reminder(maria, "MEASUREMENT", "Pomiar cukru", s.at(start, 7), "FREQ=DAILY")
    s.reminder(maria, "DOCTOR", "Okulista", s.at(12, 10), description="Nie zapomnieć okularów")
    s.reminder(maria, "OTHER", "Spacer z sąsiadką", s.at(start, 16), "FREQ=WEEKLY;BYDAY=TU,FR")
    s.reminder(maria, "BIRTHDAY", "Urodziny córki Ani", s.at(25, 0), "FREQ=YEARLY")

    for days in range(7, 0, -1):
        s.occurrence(sugar, s.at(-days, 7), OccurrenceStatus.DONE, completed_after=timedelta(minutes=3))
        s.occurrence(insulin, s.at(-days, 7, 30), OccurrenceStatus.DONE, completed_after=timedelta(minutes=4))

    s.wake_ups(maria, range(7, 0, -1), skip=set(), hour=6, minute=40)


async def seed_demo(db: AsyncSession, caregiver: Caregiver, now: datetime | None = None) -> SeedSummary:
    """Add two demo seniors with reminders, history, alerts and check-ins to the caregiver."""
    seeder = _Seeder(
        db,
        categories={category.code: category for category in await db.scalars(select(Category))},
        now=now or datetime.now(timezone.utc),
    )

    _add_jan(seeder, caregiver)
    _add_maria(seeder, caregiver)
    seeder.fill_history()

    await db.commit()
    return seeder.summary


async def _main(email: str, replace: bool) -> int:
    async with AsyncSessionLocal() as db:
        caregiver = await db.scalar(select(Caregiver).where(Caregiver.email == email))
        if caregiver is None:
            print(f"No caregiver with email {email}. Sign in to the web panel with this account first.")
            return 1

        senior_count = await db.scalar(
            select(func.count()).select_from(Senior).where(Senior.caregiver_id == caregiver.id)
        )
        if senior_count and not replace:
            print(
                f"{email} already has {senior_count} senior(s). "
                "Run with --replace to remove them (with all their data) and seed again."
            )
            return 1

        if senior_count:
            # Reminders, history, alerts, check-ins and pairing codes go too (ON DELETE CASCADE).
            # Phones paired to these seniors stop working and have to be paired again.
            await db.execute(delete(Senior).where(Senior.caregiver_id == caregiver.id))
            print(f"Removed {senior_count} senior(s) of {email}.")

        summary = await seed_demo(db, caregiver)

    print(
        f"Seeded {email}: {summary.seniors} seniors, {summary.reminders} reminders, "
        f"{summary.occurrences} occurrence records, {summary.alerts} alerts, {summary.wake_ups} check-ins."
    )
    return 0


def main() -> None:
    parser = argparse.ArgumentParser(description="Fill the database with demo data for one caregiver.")
    parser.add_argument(
        "--caregiver-email",
        default=DEMO_CAREGIVER_EMAIL,
        help=f"account to fill (default: {DEMO_CAREGIVER_EMAIL})",
    )
    parser.add_argument(
        "--replace",
        action="store_true",
        help="remove the account's existing seniors with all their data first",
    )
    args = parser.parse_args()

    sys.exit(asyncio.run(_main(args.caregiver_email, args.replace)))


if __name__ == "__main__":
    main()
