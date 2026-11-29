from datetime import datetime, timezone

from sqlalchemy import func, select

from app.models import ImageGeneration, StandaloneSenior

URL = "/api/v1/standalone-seniors/"


async def count_standalone_seniors(db) -> int:
    return await db.scalar(select(func.count()).select_from(StandaloneSenior))


async def test_register_creates_the_account(client, db, sign_in_anonymous):
    sign_in_anonymous(uid="phone-1")

    response = await client.post(URL, json={"timezone": "Europe/London"})

    assert response.status_code == 201
    body = response.json()
    assert body["timezone"] == "Europe/London"
    stored = await db.scalar(select(StandaloneSenior).where(StandaloneSenior.firebase_uid == "phone-1"))
    assert str(stored.id) == body["id"]


async def test_register_defaults_to_warsaw(client, sign_in_anonymous):
    sign_in_anonymous()

    response = await client.post(URL, json={})

    assert response.json()["timezone"] == "Europe/Warsaw"


async def test_register_again_returns_the_same_account_with_new_timezone(client, db, sign_in_anonymous):
    sign_in_anonymous()
    first = (await client.post(URL, json={})).json()

    response = await client.post(URL, json={"timezone": "America/New_York"})

    assert response.status_code == 200
    assert response.json()["id"] == first["id"]
    assert response.json()["timezone"] == "America/New_York"
    assert await count_standalone_seniors(db) == 1


async def test_register_unknown_timezone_returns_422(client, sign_in_anonymous):
    sign_in_anonymous()

    response = await client.post(URL, json={"timezone": "Mars/Olympus"})

    assert response.status_code == 422


async def test_caregiver_cannot_register(client, db, sign_in):
    sign_in()

    response = await client.post(URL, json={})

    assert response.status_code == 403
    assert await count_standalone_seniors(db) == 0


async def test_paired_senior_cannot_register(client, db, make_senior, sign_in_senior):
    senior = await make_senior()
    sign_in_senior(senior["id"])

    response = await client.post(URL, json={})

    assert response.status_code == 403


async def test_register_without_token_returns_401(client):
    response = await client.post(URL, json={})

    assert response.status_code == 401


async def test_get_own_account(client, make_standalone_senior, sign_in_anonymous):
    standalone_senior = await make_standalone_senior(firebase_uid="phone-1")
    sign_in_anonymous(uid="phone-1")

    response = await client.get(f"{URL}me")

    assert response.status_code == 200
    assert response.json()["id"] == str(standalone_senior.id)


async def test_get_without_registering_returns_403(client, sign_in_anonymous):
    sign_in_anonymous()

    response = await client.get(f"{URL}me")

    assert response.status_code == 403
    assert response.json()["detail"] == "Standalone senior not registered"


async def test_blocked_account_returns_403(client, make_standalone_senior, sign_in_anonymous):
    await make_standalone_senior(firebase_uid="phone-1", blocked_at=datetime.now(timezone.utc))
    sign_in_anonymous(uid="phone-1")

    response = await client.get(f"{URL}me")

    assert response.status_code == 403
    assert response.json()["detail"] == "Account is blocked"


async def test_delete_removes_the_account_and_its_images(client, db, make_standalone_senior, sign_in_anonymous):
    standalone_senior = await make_standalone_senior(firebase_uid="phone-1")
    db.add(ImageGeneration(standalone_senior_id=standalone_senior.id))
    await db.commit()
    sign_in_anonymous(uid="phone-1")

    response = await client.delete(f"{URL}me")

    assert response.status_code == 204
    assert await count_standalone_seniors(db) == 0
    assert await db.scalar(select(func.count()).select_from(ImageGeneration)) == 0


async def test_delete_leaves_other_accounts(client, db, make_standalone_senior, sign_in_anonymous):
    await make_standalone_senior(firebase_uid="phone-1")
    await make_standalone_senior(firebase_uid="phone-2")
    sign_in_anonymous(uid="phone-1")

    await client.delete(f"{URL}me")

    assert await count_standalone_seniors(db) == 1


async def test_anonymous_user_cannot_use_other_endpoints(
    client, make_standalone_senior, make_senior, sign_in_anonymous
):
    senior = await make_senior()
    await make_standalone_senior(firebase_uid="phone-1")
    sign_in_anonymous(uid="phone-1")

    responses = [
        await client.get("/api/v1/seniors/"),
        await client.get(f"/api/v1/seniors/{senior['id']}"),
        await client.get(f"/api/v1/seniors/{senior['id']}/reminders"),
        await client.post("/api/v1/wake-ups/", json={}),
    ]

    assert [response.status_code for response in responses] == [403] * len(responses)
