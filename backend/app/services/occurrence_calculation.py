"""Calculates when a reminder happens.

A reminder is stored in the senior's local time (starts_at_local + rrule), so that
"8:00 every day" stays at 8:00 when daylight saving time changes. Calculated times
are returned in UTC.
"""

from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

from dateutil.rrule import rrulestr

# A UTC range can start or end on a different local day, so the local search range is
# widened and the results are filtered back to the exact UTC range
LOCAL_RANGE_MARGIN = timedelta(days=1)


def local_to_utc(local_time: datetime, tz: ZoneInfo) -> datetime:
    # A local time skipped by a DST change (e.g. 2:30 in spring) moves forward by an hour
    return local_time.replace(tzinfo=tz).astimezone(timezone.utc)


def calculate_occurrences(
    starts_at_local: datetime,
    rrule: str | None,
    tz: ZoneInfo,
    range_start: datetime,
    range_end: datetime,
) -> list[datetime]:
    """UTC times of the reminder in [range_start, range_end), both given in UTC."""
    local_start = range_start.astimezone(tz).replace(tzinfo=None) - LOCAL_RANGE_MARGIN
    local_end = range_end.astimezone(tz).replace(tzinfo=None) + LOCAL_RANGE_MARGIN

    if rrule is None:
        local_times = [starts_at_local] if local_start <= starts_at_local <= local_end else []
    else:
        recurrence = rrulestr(rrule, dtstart=starts_at_local)
        local_times = recurrence.between(local_start, local_end, inc=True)

    utc_times = (local_to_utc(local_time, tz) for local_time in local_times)
    return [time for time in utc_times if range_start <= time < range_end]


def is_occurrence_time(
    starts_at_local: datetime,
    rrule: str | None,
    tz: ZoneInfo,
    time: datetime,
) -> bool:
    """Whether the reminder's rule produces exactly this UTC time."""
    return time in calculate_occurrences(
        starts_at_local, rrule, tz, time, time + timedelta(seconds=1)
    )
