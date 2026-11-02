"""Web Push of alerts to the caregiver's browsers.

The message carries only data, {"alert": <the alert as GET /alerts returns it>}; the
caregiver panel's service worker decides how the notification looks.

An alert is claimed by setting sent_at before sending, so the API and the worker never
send the same alert twice. When no browser could be reached, sent_at is cleared again and
the worker tries once more in the next round.
"""

import json
import logging
from datetime import datetime, timedelta, timezone
from uuid import UUID

from pywebpush import WebPushException, webpush_async
from sqlalchemy import delete, select, update
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.core.config import settings
from app.db.session import AsyncSessionLocal
from app.models.alert import Alert, AlertType
from app.models.occurrence import Occurrence
from app.models.push_subscription import PushSubscription
from app.models.senior import Senior
from app.schemas.alert import AlertResponse
from app.schemas.push_subscription import PushSubscriptionCreate
from app.services.alert_service import to_alert_response

logger = logging.getLogger(__name__)

# Older alerts are not pushed any more (e.g. the worker was stopped); the panel still lists them
PUSH_MAX_AGE = timedelta(hours=1)

# How long the push service keeps a message for a device that is offline. An SOS is worth
# knowing about even late, the rest is old news after a while (the panel still has it)
TTL = {AlertType.SOS: timedelta(hours=24)}
DEFAULT_TTL = timedelta(hours=2)

# "high" wakes a phone in deep sleep at once; the others may wait for its next wake-up
URGENCY = {AlertType.SOS: "high"}
DEFAULT_URGENCY = "normal"

SEND_TIMEOUT_SECONDS = 10

# The push service answers these for a subscription that no longer exists
GONE_STATUSES = {404, 410}


def push_enabled() -> bool:
    return bool(settings.VAPID_PRIVATE_KEY and settings.VAPID_SUBJECT)


async def save_subscription(db: AsyncSession, caregiver_id: UUID, data: PushSubscriptionCreate) -> None:
    """Store the browser's subscription for the caregiver. The panel sends it on every
    login; a browser saved before (also for another caregiver) gets the new owner and keys.
    """
    existing = await db.scalar(select(PushSubscription).where(PushSubscription.endpoint == data.endpoint))

    if existing is None:
        db.add(
            PushSubscription(
                caregiver_id=caregiver_id,
                endpoint=data.endpoint,
                p256dh=data.keys.p256dh,
                auth=data.keys.auth,
            )
        )
    else:
        existing.caregiver_id = caregiver_id
        existing.p256dh = data.keys.p256dh
        existing.auth = data.keys.auth

    await db.commit()


async def delete_subscription(db: AsyncSession, caregiver_id: UUID, endpoint: str) -> None:
    """Stop pushes to the browser, e.g. on logout. Only the caregiver's own subscription."""
    await db.execute(
        delete(PushSubscription).where(
            PushSubscription.caregiver_id == caregiver_id,
            PushSubscription.endpoint == endpoint,
        )
    )
    await db.commit()


async def send_new_alert(alert_id: UUID) -> None:
    """Push a just created alert right away (SOS), in its own session, as a background task
    after the response. If it fails, the worker sends it in its next round.
    """
    if not push_enabled():
        return

    async with AsyncSessionLocal() as db:
        await send_alerts(db, datetime.now(timezone.utc), Alert.id == alert_id)


async def send_alerts(db: AsyncSession, now: datetime, *conditions) -> int:
    """Push every not yet sent alert matching the conditions. Returns how many were sent."""
    if not push_enabled():
        return 0

    claimed = (
        await db.scalars(
            update(Alert)
            .where(Alert.sent_at.is_(None), *conditions)
            .values(sent_at=now)
            .returning(Alert.id)
            .execution_options(synchronize_session=False)
        )
    ).all()
    await db.commit()

    sent = 0
    for alert_id in claimed:
        if await _send_alert(db, alert_id):
            sent += 1
        else:
            await db.execute(update(Alert).where(Alert.id == alert_id).values(sent_at=None))
        await db.commit()

    return sent


async def _send_alert(db: AsyncSession, alert_id: UUID) -> bool:
    """Push the alert to every browser of the senior's caregiver and forget the browsers
    that unsubscribed. False when there were browsers but none could be reached.
    """
    alert = await db.scalar(
        select(Alert)
        .where(Alert.id == alert_id)
        .options(
            selectinload(Alert.senior),
            selectinload(Alert.occurrence).selectinload(Occurrence.reminder),
        )
    )
    # Removed with its senior in the meantime
    if alert is None:
        return True

    subscriptions = (
        await db.scalars(
            select(PushSubscription)
            .join(Senior, Senior.caregiver_id == PushSubscription.caregiver_id)
            .where(Senior.id == alert.senior_id)
        )
    ).all()
    if not subscriptions:
        return True

    message = _message(to_alert_response(alert))
    reached = False
    for subscription in subscriptions:
        result = await _push(subscription, message, alert.type)
        if result == "gone":
            await db.delete(subscription)
        reached = reached or result != "failed"

    return reached


def _message(alert: AlertResponse) -> str:
    return json.dumps({"alert": alert.model_dump(mode="json")})


async def _push(subscription: PushSubscription, message: str, alert_type: AlertType) -> str:
    """Send one message: "sent", "gone" (the browser unsubscribed) or "failed"."""
    try:
        await webpush_async(
            subscription_info={
                "endpoint": subscription.endpoint,
                "keys": {"p256dh": subscription.p256dh, "auth": subscription.auth},
            },
            data=message,
            vapid_private_key=settings.VAPID_PRIVATE_KEY,
            # A new dict every time: the library adds claims for the endpoint's host to it
            vapid_claims={"sub": settings.VAPID_SUBJECT},
            ttl=int(TTL.get(alert_type, DEFAULT_TTL).total_seconds()),
            headers={"Urgency": URGENCY.get(alert_type, DEFAULT_URGENCY)},
            timeout=SEND_TIMEOUT_SECONDS,
        )
    except WebPushException as error:
        if error.status_code in GONE_STATUSES:
            return "gone"
        logger.warning("Push to %s failed: %s", subscription.id, error.status_code or error.message)
        return "failed"
    except Exception:
        # Network errors, timeouts
        logger.warning("Push to %s failed", subscription.id, exc_info=True)
        return "failed"

    return "sent"
