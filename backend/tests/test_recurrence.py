from datetime import datetime

import pytest

from app.services.recurrence import validate_rrule

START = datetime(2026, 10, 20, 8, 0)


@pytest.mark.parametrize(
    "rule",
    [
        "FREQ=DAILY",
        "FREQ=WEEKLY",
        "FREQ=WEEKLY;BYDAY=MO,WE,FR",
        "FREQ=WEEKLY;INTERVAL=2;BYDAY=TU",
        "FREQ=MONTHLY",
        "FREQ=YEARLY",
        "FREQ=DAILY;COUNT=10",
        "FREQ=DAILY;UNTIL=20261231T235959",
        "FREQ=DAILY;UNTIL=20261231",
    ],
)
def test_validate_rrule_accepts_supported_rules(rule):
    assert validate_rrule(rule, START) == rule


def test_validate_rrule_normalizes_case_and_whitespace():
    assert validate_rrule("  freq=weekly;byday=mo,we ", START) == "FREQ=WEEKLY;BYDAY=MO,WE"


@pytest.mark.parametrize(
    ("rule", "message"),
    [
        ("", "expected NAME=VALUE"),
        ("FREQ", "expected NAME=VALUE"),
        ("FREQ=", "expected NAME=VALUE"),
        ("INTERVAL=2", "FREQ must be one of"),
        ("FREQ=HOURLY", "FREQ must be one of"),
        ("FREQ=SOMETIMES", "FREQ must be one of"),
        ("FREQ=DAILY;BYHOUR=8,14", "BYHOUR is not supported"),
        ("FREQ=DAILY;FREQ=WEEKLY", "FREQ is given more than once"),
        ("FREQ=DAILY;BYDAY=MO", "BYDAY is only allowed with FREQ=WEEKLY"),
        ("FREQ=WEEKLY;BYDAY=XX", "Invalid recurrence rule"),
        ("FREQ=DAILY;COUNT=3;UNTIL=20261231", "either UNTIL or COUNT"),
        ("FREQ=DAILY;COUNT=0", "COUNT must be a positive number"),
        ("FREQ=DAILY;INTERVAL=-1", "INTERVAL must be a positive number"),
        ("FREQ=DAILY;INTERVAL=two", "INTERVAL must be a positive number"),
        ("FREQ=DAILY;UNTIL=20261231T235959Z", "without 'Z'"),
        ("FREQ=DAILY;UNTIL=20261001", "does not produce any dates"),
    ],
)
def test_validate_rrule_rejects_invalid_rules(rule, message):
    with pytest.raises(ValueError, match=message):
        validate_rrule(rule, START)
