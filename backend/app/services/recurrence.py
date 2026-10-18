"""Recurrence rules (iCalendar RRULE) for reminders.

Only a subset of RRULE is supported, so the web and mobile apps only have
to handle these cases:

- FREQ=DAILY | WEEKLY | MONTHLY | YEARLY (required)
- INTERVAL=n, e.g. every 2 weeks
- BYDAY=MO,WE,FR (only with FREQ=WEEKLY)
- UNTIL=20261231T235959 (local time, no "Z") or COUNT=n, not both
"""

from datetime import datetime

from dateutil.rrule import rrulestr

ALLOWED_FREQUENCIES = {"DAILY", "WEEKLY", "MONTHLY", "YEARLY"}
ALLOWED_PARTS = {"FREQ", "INTERVAL", "BYDAY", "UNTIL", "COUNT"}


def validate_rrule(rule: str, starts_at_local: datetime) -> str:
    """Return the normalized rule or raise ValueError with a readable message."""
    rule = rule.strip().upper()
    parts = _split_parts(rule)

    if parts.get("FREQ") not in ALLOWED_FREQUENCIES:
        raise ValueError("FREQ must be one of: DAILY, WEEKLY, MONTHLY, YEARLY")

    if "BYDAY" in parts and parts["FREQ"] != "WEEKLY":
        raise ValueError("BYDAY is only allowed with FREQ=WEEKLY")

    if "UNTIL" in parts and "COUNT" in parts:
        raise ValueError("Use either UNTIL or COUNT, not both")

    for name in ("INTERVAL", "COUNT"):
        if name in parts and not (parts[name].isdigit() and int(parts[name]) >= 1):
            raise ValueError(f"{name} must be a positive number")

    if parts.get("UNTIL", "").endswith("Z"):
        raise ValueError("UNTIL must be in the senior's local time, without 'Z'")

    try:
        recurrence = rrulestr(rule, dtstart=starts_at_local)
    except ValueError as error:
        raise ValueError(f"Invalid recurrence rule: {error}") from None

    if recurrence.after(starts_at_local, inc=True) is None:
        raise ValueError("Recurrence rule does not produce any dates")

    return rule


def _split_parts(rule: str) -> dict[str, str]:
    parts: dict[str, str] = {}

    for part in rule.split(";"):
        name, separator, value = part.partition("=")

        if not separator or not value:
            raise ValueError(f"Invalid part '{part}', expected NAME=VALUE")
        if name not in ALLOWED_PARTS:
            raise ValueError(f"{name} is not supported, allowed: {', '.join(sorted(ALLOWED_PARTS))}")
        if name in parts:
            raise ValueError(f"{name} is given more than once")

        parts[name] = value

    return parts
