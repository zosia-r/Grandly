"""Raises a test alert for one of a caregiver's seniors and pushes it right away, to check
Web Push notifications in the web panel without the senior's phone or waiting for the worker.

Run from the repository root with the backend's virtualenv, while the database is up
(docker compose up or npm run dev:phone):

    backend\\venv\\Scripts\\python scripts\\simulate_alert.py                  # SOS for the first senior of the account that turned notifications on last
    backend\\venv\\Scripts\\python scripts\\simulate_alert.py NO_WAKE_UP --senior Eliza
    backend\\venv\\Scripts\\python scripts\\simulate_alert.py MISSED_TASK --caregiver-email you@gmail.com

Needs the VAPID keys in .env and notifications turned on in the panel ("Włącz powiadomienia").
MISSED_TASK and LATE_COMPLETION use the senior's latest stored occurrence (e.g. from seed_demo).
"""

import argparse
import asyncio
import os
import sys
from datetime import datetime, timezone
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "backend"))

try:
    import certifi

    os.environ.setdefault("SSL_CERT_FILE", certifi.where())
except ImportError:
    pass

from sqlalchemy import func, select

import app.models  # noqa: F401  (registers all models on Base.metadata)
from app.db.session import AsyncSessionLocal
from app.models import Alert, AlertType, Caregiver, Occurrence, PushSubscription, Reminder, Senior
from app.services.push_service import push_enabled, send_alerts

OCCURRENCE_TYPES = (AlertType.MISSED_TASK, AlertType.LATE_COMPLETION)


async def _main(alert_type: AlertType, email: str | None, senior_name: str | None) -> int:
    if not push_enabled():
        print("Push is off: set VAPID_PRIVATE_KEY and VAPID_SUBJECT in .env and restart the backend.")
        return 1

    async with AsyncSessionLocal() as db:
        if email is None:
            caregiver = await db.scalar(
                select(Caregiver)
                .join(PushSubscription, PushSubscription.caregiver_id == Caregiver.id)
                .order_by(PushSubscription.created_at.desc())
                .limit(1)
            )
            if caregiver is None:
                print("No browser is subscribed yet. Click 'Włącz powiadomienia' in the panel first.")
                return 1
            email = caregiver.email
        else:
            caregiver = await db.scalar(select(Caregiver).where(Caregiver.email == email))
            if caregiver is None:
                print(f"No caregiver with email {email}. Sign in to the web panel with this account first.")
                return 1

        query = select(Senior).where(Senior.caregiver_id == caregiver.id).order_by(Senior.first_name)
        if senior_name:
            query = query.where(Senior.first_name.ilike(senior_name))
        senior = (await db.scalars(query)).first()
        if senior is None:
            print(f"{email} has no senior" + (f" named {senior_name}." if senior_name else "s."))
            return 1

        subscriptions = await db.scalar(
            select(func.count()).select_from(PushSubscription).where(PushSubscription.caregiver_id == caregiver.id)
        )
        if not subscriptions:
            print(f"{email} has no browser subscribed. Click 'Włącz powiadomienia' in the panel first.")
            return 1

        occurrence_id = None
        if alert_type in OCCURRENCE_TYPES:
            occurrence_id = await db.scalar(
                select(Occurrence.id)
                .join(Reminder, Reminder.id == Occurrence.reminder_id)
                .where(Reminder.senior_id == senior.id)
                .order_by(Occurrence.scheduled_at.desc())
                .limit(1)
            )
            if occurrence_id is None:
                print(f"{senior.first_name} has no stored occurrences. Use SOS or NO_WAKE_UP instead.")
                return 1

        alert = Alert(senior_id=senior.id, occurrence_id=occurrence_id, type=alert_type)
        db.add(alert)
        await db.commit()
        print(f"Raised {alert_type.value} for {senior.first_name} {senior.last_name}.")

        sent = await send_alerts(db, datetime.now(timezone.utc), Alert.id == alert.id)

    if sent:
        print(f"Pushed to {subscriptions} browser(s).")
    else:
        print("No browser could be reached (see the backend logs); the worker tries again within a minute.")
    return 0


def main() -> None:
    parser = argparse.ArgumentParser(description="Raise a test alert and push it to the caregiver's browsers.")
    parser.add_argument(
        "type",
        nargs="?",
        default=AlertType.SOS.value,
        choices=[alert_type.value for alert_type in AlertType],
        help="alert type (default: SOS)",
    )
    parser.add_argument(
        "--caregiver-email",
        help="account whose senior raises the alert (default: the one that turned notifications on last)",
    )
    parser.add_argument("--senior", help="first name of the senior (default: the first one alphabetically)")
    args = parser.parse_args()

    sys.exit(asyncio.run(_main(AlertType(args.type), args.caregiver_email, args.senior)))


if __name__ == "__main__":
    main()
