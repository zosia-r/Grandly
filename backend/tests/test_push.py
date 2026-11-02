from datetime import datetime, timedelta, timezone
from uuid import UUID

import pytest
from sqlalchemy import select

from app.core.config import settings
from app.models import Alert, AlertType, PushSubscription
from app.worker.jobs import push_alerts

URL = "/api/v1/push-subscriptions/"


def browser(name: str = "laptop", host: str = "fcm.googleapis.com", **keys) -> dict:
    """A PushSubscription as the panel sends it (JSON.stringify of the browser's object)."""
    return {
        "endpoint": f"https://{host}/fcm/send/{name}",
        "expirationTime": None,
        "keys": {"p256dh": "BNcRdreALRFXTkOOUHK1EtK2wtaz5Ry4YfYCA", "auth": "tBHItJI5svbpez7KI4CCXg", **keys},
    }


@pytest.fixture
async def caregiver(sign_in, make_caregiver) -> dict:
    """The registered caregiver the test's requests are sent as."""
    user = sign_in()
    return await make_caregiver(firebase_uid=user.uid)


@pytest.fixture
async def senior(caregiver, make_senior) -> dict:
    return await make_senior(caregiver["id"])


@pytest.fixture
def add_alert(db):
    """Insert an alert directly in the database, a minute old unless created_at is given."""

    async def _add(senior_id: str, type: AlertType = AlertType.SOS, created_at: datetime | None = None) -> str:
        alert = Alert(
            senior_id=UUID(senior_id),
            type=type,
            created_at=created_at or datetime.now(timezone.utc) - timedelta(minutes=1),
        )
        db.add(alert)
        await db.commit()
        return str(alert.id)

    return _add


async def subscriptions(db) -> dict[str, tuple[UUID, str]]:
    """Saved browsers: endpoint -> (caregiver id, p256dh key)."""
    db.expire_all()
    rows = await db.scalars(select(PushSubscription))
    return {row.endpoint: (row.caregiver_id, row.p256dh) for row in rows}


async def sent_at(db, alert_id: str) -> datetime | None:
    db.expire_all()
    return await db.scalar(select(Alert.sent_at).where(Alert.id == UUID(alert_id)))


def now() -> datetime:
    return datetime.now(timezone.utc)


# ============================================================
# SUBSCRIPTIONS
# ============================================================

async def test_save_subscription(client, db, caregiver):
    response = await client.post(URL, json=browser())

    assert response.status_code == 204
    assert await subscriptions(db) == {
        browser()["endpoint"]: (UUID(caregiver["id"]), browser()["keys"]["p256dh"]),
    }


async def test_save_subscription_again_updates_keys(client, db, caregiver):
    await client.post(URL, json=browser())

    response = await client.post(URL, json=browser(p256dh="new-key"))

    assert response.status_code == 204
    assert await subscriptions(db) == {browser()["endpoint"]: (UUID(caregiver["id"]), "new-key")}


async def test_save_subscription_moves_browser_to_caregiver_who_logged_in(
    client, db, caregiver, make_caregiver, make_push_subscription
):
    # The same browser, where another caregiver was logged in before
    other = await make_caregiver()
    endpoint = await make_push_subscription(other["id"])

    response = await client.post(URL, json={**browser(), "endpoint": endpoint})

    assert response.status_code == 204
    assert (await subscriptions(db))[endpoint][0] == UUID(caregiver["id"])


@pytest.mark.parametrize(
    "host",
    ["fcm.googleapis.com", "updates.push.services.mozilla.com", "web.push.apple.com", "wns2-par02p.notify.windows.com"],
)
async def test_save_subscription_of_every_browser(client, caregiver, host):
    response = await client.post(URL, json=browser(host=host))

    assert response.status_code == 204


@pytest.mark.parametrize(
    "endpoint",
    [
        "http://fcm.googleapis.com/fcm/send/laptop",
        "https://example.com/fcm/send/laptop",
        "https://fcm.googleapis.com.example.com/fcm/send/laptop",
        "https://notfcm.googleapis.com/fcm/send/laptop",
        "https://postgres:5432/",
        "not a url",
    ],
)
async def test_save_subscription_only_to_push_services(client, db, caregiver, endpoint):
    response = await client.post(URL, json={**browser(), "endpoint": endpoint})

    assert response.status_code == 422
    assert await subscriptions(db) == {}


async def test_save_subscription_without_keys_returns_422(client, caregiver):
    response = await client.post(URL, json={"endpoint": browser()["endpoint"]})

    assert response.status_code == 422


async def test_save_subscription_from_senior_phone_returns_403(client, senior, sign_in_senior):
    sign_in_senior(senior["id"])

    response = await client.post(URL, json=browser())

    assert response.status_code == 403


async def test_delete_subscription(client, db, caregiver):
    await client.post(URL, json=browser())

    response = await client.request("DELETE", URL, json={"endpoint": browser()["endpoint"]})

    assert response.status_code == 204
    assert await subscriptions(db) == {}


async def test_delete_subscription_of_other_caregiver_keeps_it(
    client, db, caregiver, make_caregiver, make_push_subscription
):
    other = await make_caregiver()
    endpoint = await make_push_subscription(other["id"])

    response = await client.request("DELETE", URL, json={"endpoint": endpoint})

    assert response.status_code == 204
    assert endpoint in await subscriptions(db)


async def test_delete_subscription_not_saved_returns_204(client, caregiver):
    response = await client.request("DELETE", URL, json={"endpoint": browser()["endpoint"]})

    assert response.status_code == 204


# ============================================================
# SENDING
# ============================================================

async def test_push_alert_to_every_browser_of_caregiver(
    client, db, caregiver, senior, add_alert, make_push_subscription, web_push
):
    laptop = await make_push_subscription(caregiver["id"])
    phone = await make_push_subscription(caregiver["id"])
    alert_id = await add_alert(senior["id"])

    assert await push_alerts(db, now()) == 1

    # The message is the alert exactly as the alerts list gives it
    listed = (await client.get("/api/v1/alerts/")).json()["items"][0]
    assert [(push["endpoint"], push["message"]) for push in web_push.sent] == [
        (laptop, {"alert": listed}),
        (phone, {"alert": listed}),
    ]
    assert await sent_at(db, alert_id) is not None


async def test_push_alert_with_its_occurrence(
    client, db, caregiver, senior, make_reminder_with_history, make_push_subscription, web_push
):
    await make_push_subscription(caregiver["id"])
    await make_reminder_with_history(senior["id"])

    await push_alerts(db, now())

    message = web_push.sent[0]["message"]["alert"]
    assert message["type"] == "MISSED_TASK"
    assert message["occurrence"]["title"] == "Blood pressure pills"
    assert message["senior"]["first_name"] == "Jan"


async def test_push_alert_once(db, caregiver, senior, add_alert, make_push_subscription, web_push):
    await make_push_subscription(caregiver["id"])
    await add_alert(senior["id"])

    first = await push_alerts(db, now())
    again = await push_alerts(db, now())

    assert (first, again) == (1, 0)
    assert len(web_push.sent) == 1


async def test_push_alert_only_to_its_caregiver(
    db, caregiver, senior, make_caregiver, add_alert, make_push_subscription, web_push
):
    own = await make_push_subscription(caregiver["id"])
    await make_push_subscription((await make_caregiver())["id"])
    await add_alert(senior["id"])

    await push_alerts(db, now())

    assert [push["endpoint"] for push in web_push.sent] == [own]


@pytest.mark.parametrize(
    ("type", "urgency", "ttl"),
    [
        (AlertType.SOS, "high", 24 * 3600),
        (AlertType.MISSED_TASK, "normal", 2 * 3600),
        (AlertType.LATE_COMPLETION, "normal", 2 * 3600),
        (AlertType.NO_WAKE_UP, "normal", 2 * 3600),
    ],
)
async def test_push_urgency_and_ttl(db, caregiver, senior, add_alert, make_push_subscription, web_push, type, urgency, ttl):
    await make_push_subscription(caregiver["id"])
    await add_alert(senior["id"], type)

    await push_alerts(db, now())

    assert (web_push.sent[0]["urgency"], web_push.sent[0]["ttl"]) == (urgency, ttl)


async def test_push_skips_alerts_older_than_an_hour(db, caregiver, senior, add_alert, make_push_subscription, web_push):
    await make_push_subscription(caregiver["id"])
    alert_id = await add_alert(senior["id"], created_at=now() - timedelta(hours=1, minutes=1))

    assert await push_alerts(db, now()) == 0
    assert web_push.sent == []
    assert await sent_at(db, alert_id) is None


async def test_push_without_browsers_marks_alert_sent(db, senior, add_alert, web_push):
    alert_id = await add_alert(senior["id"])

    await push_alerts(db, now())

    assert web_push.sent == []
    assert await sent_at(db, alert_id) is not None


@pytest.mark.parametrize("status", [404, 410])
async def test_push_forgets_browsers_that_unsubscribed(
    db, caregiver, senior, add_alert, make_push_subscription, web_push, status
):
    gone = await make_push_subscription(caregiver["id"])
    kept = await make_push_subscription(caregiver["id"])
    web_push.answers[gone] = status
    alert_id = await add_alert(senior["id"])

    await push_alerts(db, now())

    assert list(await subscriptions(db)) == [kept]
    assert await sent_at(db, alert_id) is not None


@pytest.mark.parametrize("failure", [500, 429, ConnectionError("no network")], ids=["500", "429", "network"])
async def test_push_tries_again_when_no_browser_was_reached(
    db, caregiver, senior, add_alert, make_push_subscription, web_push, failure
):
    endpoint = await make_push_subscription(caregiver["id"])
    web_push.answers[endpoint] = failure
    alert_id = await add_alert(senior["id"])

    failed = await push_alerts(db, now())
    failed_at = await sent_at(db, alert_id)
    del web_push.answers[endpoint]
    retried = await push_alerts(db, now())

    assert (failed, failed_at) == (0, None)
    assert retried == 1
    assert len(web_push.sent) == 1
    # A temporary failure is no reason to forget the browser
    assert endpoint in await subscriptions(db)


async def test_push_reaching_some_browsers_counts_as_sent(
    db, caregiver, senior, add_alert, make_push_subscription, web_push
):
    failing = await make_push_subscription(caregiver["id"])
    await make_push_subscription(caregiver["id"])
    web_push.answers[failing] = 500
    await add_alert(senior["id"])

    first = await push_alerts(db, now())
    again = await push_alerts(db, now())

    assert (first, again) == (1, 0)


async def test_push_turned_off_without_keys(
    db, monkeypatch, caregiver, senior, add_alert, make_push_subscription, web_push
):
    monkeypatch.setattr(settings, "VAPID_PRIVATE_KEY", None)
    await make_push_subscription(caregiver["id"])
    alert_id = await add_alert(senior["id"])

    assert await push_alerts(db, now()) == 0
    assert web_push.sent == []
    # Left for when the keys are set
    assert await sent_at(db, alert_id) is None


# ============================================================
# SOS
# ============================================================

async def test_sos_pushed_right_away(client, db, caregiver, senior, sign_in_senior, make_push_subscription, web_push):
    await make_push_subscription(caregiver["id"])
    sign_in_senior(senior["id"])

    response = await client.post("/api/v1/alerts/sos")

    assert response.status_code == 201
    assert [push["message"]["alert"]["id"] for push in web_push.sent] == [response.json()["id"]]
    assert web_push.sent[0]["urgency"] == "high"
    # The worker does not send it again
    assert await push_alerts(db, now()) == 0


async def test_sos_pressed_again_not_pushed_again(
    client, caregiver, senior, sign_in_senior, make_push_subscription, web_push
):
    await make_push_subscription(caregiver["id"])
    sign_in_senior(senior["id"])

    await client.post("/api/v1/alerts/sos")
    response = await client.post("/api/v1/alerts/sos")

    assert response.status_code == 200
    assert len(web_push.sent) == 1


async def test_sos_push_failed_is_sent_by_worker(
    client, db, caregiver, senior, sign_in_senior, make_push_subscription, web_push
):
    endpoint = await make_push_subscription(caregiver["id"])
    web_push.answers[endpoint] = 503
    sign_in_senior(senior["id"])

    response = await client.post("/api/v1/alerts/sos")
    del web_push.answers[endpoint]

    assert response.status_code == 201
    assert await push_alerts(db, now()) == 1
    assert [push["message"]["alert"]["id"] for push in web_push.sent] == [response.json()["id"]]
