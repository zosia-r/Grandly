from fastapi import APIRouter

from app.api.v1 import (
    alerts,
    caregivers,
    categories,
    images,
    pairing,
    push_subscriptions,
    reminders,
    seniors,
    standalone_seniors,
    voice,
    wake_ups,
)

api_router = APIRouter(prefix="/api/v1")

api_router.include_router(seniors.router)
api_router.include_router(pairing.router)
api_router.include_router(caregivers.router)
api_router.include_router(categories.router)
api_router.include_router(reminders.router)
api_router.include_router(alerts.router)
api_router.include_router(wake_ups.router)
api_router.include_router(push_subscriptions.router)
api_router.include_router(voice.router)
api_router.include_router(images.router)
api_router.include_router(standalone_seniors.router)
