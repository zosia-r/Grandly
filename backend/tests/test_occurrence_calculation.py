from datetime import datetime, timezone
from zoneinfo import ZoneInfo

from app.services.occurrence_calculation import calculate_occurrences, is_occurrence_time

WARSAW = ZoneInfo("Europe/Warsaw")
NEW_YORK = ZoneInfo("America/New_York")


def utc(*args) -> datetime:
    return datetime(*args, tzinfo=timezone.utc)


def test_one_time_reminder_inside_range():
    times = calculate_occurrences(
        datetime(2026, 11, 5, 10, 30), None, WARSAW, utc(2026, 11, 1), utc(2026, 12, 1)
    )

    # Warsaw is UTC+1 in winter
    assert times == [utc(2026, 11, 5, 9, 30)]


def test_one_time_reminder_outside_range():
    times = calculate_occurrences(
        datetime(2026, 11, 5, 10, 30), None, WARSAW, utc(2026, 12, 1), utc(2027, 1, 1)
    )

    assert times == []


def test_daily_reminder_keeps_local_time_across_dst_change():
    # Warsaw switches from UTC+2 to UTC+1 on 25 October 2026
    times = calculate_occurrences(
        datetime(2026, 10, 23, 8, 0), "FREQ=DAILY", WARSAW, utc(2026, 10, 23), utc(2026, 10, 27)
    )

    assert times == [
        utc(2026, 10, 23, 6, 0),
        utc(2026, 10, 24, 6, 0),
        utc(2026, 10, 25, 7, 0),
        utc(2026, 10, 26, 7, 0),
    ]


def test_local_time_skipped_by_dst_change_moves_forward():
    # 2:30 does not exist in Warsaw on 28 March 2027 (clocks jump from 2:00 to 3:00)
    times = calculate_occurrences(
        datetime(2027, 3, 27, 2, 30), "FREQ=DAILY", WARSAW, utc(2027, 3, 28), utc(2027, 3, 29)
    )

    assert times == [utc(2027, 3, 28, 1, 30)]


def test_weekly_reminder_on_chosen_days():
    # 19 October 2026 is a Monday
    times = calculate_occurrences(
        datetime(2026, 10, 19, 17, 0),
        "FREQ=WEEKLY;BYDAY=MO,WE,FR",
        WARSAW,
        utc(2026, 10, 19),
        utc(2026, 10, 24),
    )

    assert [time.day for time in times] == [19, 21, 23]


def test_reminder_with_count_stops():
    times = calculate_occurrences(
        datetime(2026, 11, 2, 12, 0), "FREQ=DAILY;COUNT=3", WARSAW, utc(2026, 11, 1), utc(2026, 12, 1)
    )

    assert [time.day for time in times] == [2, 3, 4]


def test_reminder_with_until_stops():
    times = calculate_occurrences(
        datetime(2026, 11, 2, 12, 0),
        "FREQ=DAILY;UNTIL=20261104T235959",
        WARSAW,
        utc(2026, 11, 1),
        utc(2026, 12, 1),
    )

    assert [time.day for time in times] == [2, 3, 4]


def test_yearly_reminder_in_later_years():
    times = calculate_occurrences(
        datetime(2026, 12, 3, 9, 0), "FREQ=YEARLY", WARSAW, utc(2030, 1, 1), utc(2031, 1, 1)
    )

    assert times == [utc(2030, 12, 3, 8, 0)]


def test_nothing_before_the_reminder_starts():
    times = calculate_occurrences(
        datetime(2026, 11, 10, 8, 0), "FREQ=DAILY", WARSAW, utc(2026, 11, 1), utc(2026, 11, 12)
    )

    assert [time.day for time in times] == [10, 11]


def test_range_start_is_inclusive_and_end_is_exclusive():
    # 8:00 in Warsaw in November is 7:00 UTC
    times = calculate_occurrences(
        datetime(2026, 11, 1, 8, 0), "FREQ=DAILY", WARSAW, utc(2026, 11, 2, 7, 0), utc(2026, 11, 4, 7, 0)
    )

    assert times == [utc(2026, 11, 2, 7, 0), utc(2026, 11, 3, 7, 0)]


def test_utc_range_covering_a_different_local_day():
    # 23:30 in New York (UTC-5 in November) is already the next day in UTC
    times = calculate_occurrences(
        datetime(2026, 11, 2, 23, 30), "FREQ=DAILY", NEW_YORK, utc(2026, 11, 3), utc(2026, 11, 4)
    )

    assert times == [utc(2026, 11, 3, 4, 30)]


def test_is_occurrence_time():
    starts_at_local = datetime(2026, 11, 2, 8, 0)

    assert is_occurrence_time(starts_at_local, "FREQ=DAILY", WARSAW, utc(2026, 11, 5, 7, 0))
    assert not is_occurrence_time(starts_at_local, "FREQ=DAILY", WARSAW, utc(2026, 11, 5, 7, 30))
    assert not is_occurrence_time(starts_at_local, "FREQ=DAILY", WARSAW, utc(2026, 11, 1, 7, 0))
    assert is_occurrence_time(starts_at_local, None, WARSAW, utc(2026, 11, 2, 7, 0))
