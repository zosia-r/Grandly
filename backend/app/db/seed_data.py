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
        "show_in_calendar": False,
        "is_system": False,
    },
    {
        "code": "MEASUREMENT",
        "requires_confirmation": True,
        "grace_minutes": 60,
        "notify_caregiver_on_miss": True,
        "all_day": False,
        "notify_minutes_before": [],
        "show_in_calendar": False,
        "is_system": False,
    },
    {
        "code": "DOCTOR",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": False,
        "notify_minutes_before": [1440, 60],
        "show_in_calendar": True,
        "is_system": False,
    },
    {
        "code": "BIRTHDAY",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": True,
        "notify_minutes_before": [1440],
        "show_in_calendar": True,
        "is_system": False,
    },
    {
        "code": "EVENT",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": False,
        "notify_minutes_before": [60],
        "show_in_calendar": True,
        "is_system": False,
    },
    {
        "code": "OTHER",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": False,
        "notify_minutes_before": [],
        "show_in_calendar": True,
        "is_system": False,
    },
    {
        # The weekly voice exercise, created by the backend when the senior agrees to it
        "code": "VOICE_EXERCISE",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": False,
        "notify_minutes_before": [],
        "show_in_calendar": True,
        "is_system": True,
    },
]
