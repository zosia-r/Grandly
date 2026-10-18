import pytest

from app.db.seed_data import DEFAULT_CATEGORIES

URL = "/api/v1/categories/"


async def test_list_categories_returns_all_built_in_categories(client):
    response = await client.get(URL)

    assert response.status_code == 200
    codes = [c["code"] for c in response.json()]
    assert codes == sorted(c["code"] for c in DEFAULT_CATEGORIES)


async def test_list_categories_returns_behaviour_settings(client):
    response = await client.get(URL)

    categories = {c["code"]: c for c in response.json()}
    for expected in DEFAULT_CATEGORIES:
        category = categories[expected["code"]]
        assert {key: category[key] for key in expected} == expected
        assert "id" in category


async def test_list_categories_medication_requires_confirmation(client):
    response = await client.get(URL)

    medication = next(c for c in response.json() if c["code"] == "MEDICATION")
    assert medication["requires_confirmation"] is True
    assert medication["grace_minutes"] == 30
    assert medication["notify_caregiver_on_miss"] is True
    assert medication["notify_minutes_before"] == []


@pytest.mark.parametrize(
    ("code", "show_in_calendar"),
    [
        ("MEDICATION", False),
        ("MEASUREMENT", False),
        ("DOCTOR", True),
        ("BIRTHDAY", True),
        ("EVENT", True),
        ("OTHER", True),
    ],
)
async def test_list_categories_show_in_calendar(client, code, show_in_calendar):
    response = await client.get(URL)

    category = next(c for c in response.json() if c["code"] == code)
    assert category["show_in_calendar"] is show_in_calendar


async def test_list_categories_birthday_is_all_day_with_early_notification(client):
    response = await client.get(URL)

    birthday = next(c for c in response.json() if c["code"] == "BIRTHDAY")
    assert birthday["all_day"] is True
    assert birthday["requires_confirmation"] is False
    assert birthday["notify_minutes_before"] == [1440]
