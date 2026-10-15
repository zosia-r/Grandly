"""Built-in reminder categories.

Used by tests to seed the test database. The migration that creates the
categories table contains its own copy of this list on purpose: a migration
must keep producing the same result even if this file changes later.
"""

DEFAULT_CATEGORIES = [
    {
        "name": "Medication",
        "icon": "pill",
        "color": "#E25C5C",
        "requires_confirmation": True,
        "grace_minutes": 30,
        "notify_caregiver_on_miss": True,
        "all_day": False,
        "notify_minutes_before": [],
    },
    {
        "name": "Measurement",
        "icon": "heart-pulse",
        "color": "#E28A3C",
        "requires_confirmation": True,
        "grace_minutes": 60,
        "notify_caregiver_on_miss": True,
        "all_day": False,
        "notify_minutes_before": [],
    },
    {
        "name": "Doctor",
        "icon": "stethoscope",
        "color": "#3C7BE2",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": False,
        "notify_minutes_before": [1440, 60],
    },
    {
        "name": "Birthday",
        "icon": "cake",
        "color": "#C45CE2",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": True,
        "notify_minutes_before": [1440],
    },
    {
        "name": "Event",
        "icon": "calendar",
        "color": "#3CB371",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": False,
        "notify_minutes_before": [60],
    },
    {
        "name": "Other",
        "icon": "bell",
        "color": "#8A8A8A",
        "requires_confirmation": False,
        "grace_minutes": None,
        "notify_caregiver_on_miss": False,
        "all_day": False,
        "notify_minutes_before": [],
    },
]
