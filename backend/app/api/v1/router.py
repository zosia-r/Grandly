from fastapi import APIRouter

from app.api.v1 import caregivers, seniors

api_router = APIRouter(prefix="/api/v1")

api_router.include_router(seniors.router)
api_router.include_router(caregivers.router)