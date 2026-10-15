from app.db.seed_data import DEFAULT_CATEGORIES

URL = "/api/v1/categories/"


async def test_list_categories_returns_all_built_in_categories(client):
    response = await client.get(URL)

    assert response.status_code == 200
    names = [c["name"] for c in response.json()]
    assert names == sorted(c["name"] for c in DEFAULT_CATEGORIES)


async def test_list_categories_returns_behaviour_settings(client):
    response = await client.get(URL)

    categories = {c["name"]: c for c in response.json()}
    for expected in DEFAULT_CATEGORIES:
        category = categories[expected["name"]]
        assert {key: category[key] for key in expected} == expected
        assert "id" in category


async def test_list_categories_medication_requires_confirmation(client):
    response = await client.get(URL)

    medication = next(c for c in response.json() if c["name"] == "Medication")
    assert medication["requires_confirmation"] is True
    assert medication["grace_minutes"] == 30
    assert medication["notify_caregiver_on_miss"] is True
    assert medication["notify_minutes_before"] == []


async def test_list_categories_birthday_is_all_day_with_early_notification(client):
    response = await client.get(URL)

    birthday = next(c for c in response.json() if c["name"] == "Birthday")
    assert birthday["all_day"] is True
    assert birthday["requires_confirmation"] is False
    assert birthday["notify_minutes_before"] == [1440]
