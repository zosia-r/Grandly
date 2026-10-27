import pytest

from app.core.security import get_verified_token
from app.db.seed_data import DEFAULT_CATEGORIES
from app.main import app

URL = "/api/v1/categories/"


@pytest.fixture(autouse=True)
async def caregiver(sign_in, make_caregiver) -> dict:
    """The registered caregiver the test's requests are sent as."""
    user = sign_in()
    return await make_caregiver(firebase_uid=user.uid)


async def test_list_categories_from_seniors_phone(client, make_senior, sign_in_senior):
    senior = await make_senior()
    sign_in_senior(senior["id"])

    response = await client.get(URL)

    assert response.status_code == 200
    assert len(response.json()) == len(DEFAULT_CATEGORIES)


async def test_list_categories_without_token_returns_401(client):
    app.dependency_overrides.pop(get_verified_token)

    response = await client.get(URL)

    assert response.status_code == 401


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
