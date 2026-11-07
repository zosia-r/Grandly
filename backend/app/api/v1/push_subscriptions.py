from fastapi import APIRouter, Depends, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import get_current_caregiver
from app.db.session import get_db
from app.models.caregiver import Caregiver
from app.schemas.push_subscription import PushSubscriptionCreate, PushSubscriptionEndpoint
from app.services.push_service import delete_subscription, save_subscription

router = APIRouter(
    prefix="/push-subscriptions",
    tags=["Push subscriptions"],
)


@router.post(
    "/",
    status_code=status.HTTP_204_NO_CONTENT,
)
async def save_subscription_endpoint(
    data: PushSubscriptionCreate,
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """Turn on alert notifications in this browser: the body is the browser's PushSubscription
    (`JSON.stringify(subscription)`). Can be sent again on every login.
    """
    await save_subscription(db, caregiver.id, data)
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.delete(
    "/",
    status_code=status.HTTP_204_NO_CONTENT,
)
async def delete_subscription_endpoint(
    data: PushSubscriptionEndpoint,
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """Turn off notifications in this browser, e.g. on logout; the body is `{"endpoint": ...}`.
    204 also when the browser was not subscribed.
    """
    await delete_subscription(db, caregiver.id, data.endpoint)
    return Response(status_code=status.HTTP_204_NO_CONTENT)
