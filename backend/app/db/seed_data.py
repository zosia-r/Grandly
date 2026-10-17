"""Built-in reminder categories.

Used by tests to seed the test database. The migrations contain their own copy
of this data on purpose: a migration must keep producing the same result even
if this file changes later.
"""

DEFAULT_CATEGORIES = [
    {
        "code": "MEDICATION",
        "requires_confirmation": True,
        "grace_minutes": 30,
        "notify_caregiver_on_miss": True,
        "all_day": False,
        "notify_minutes_before": [],
    },
    {
        "code": "MEASUREMENT",
        "requires_confirmation": True,
        "grace_minutes": 60,
        "notify_caregiver_on_miss": True,
        "all_day": False,
        "notify_minutes_before": [],
    },
    {
        "code": "DOCTOR",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": False,
        "notify_minutes_before": [1440, 60],
    },
    {
        "code": "BIRTHDAY",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": True,
        "notify_minutes_before": [1440],
    },
    {
        "code": "EVENT",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": False,
        "notify_minutes_before": [60],
    },
    {
        "code": "OTHER",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": False,
        "notify_minutes_before": [],
    },
]
