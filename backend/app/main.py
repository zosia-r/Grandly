from contextlib import asynccontextmanager

import firebase_admin
from fastapi import FastAPI

from app.api.v1.router import api_router
from app.core.config import settings


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Verifying ID tokens needs only the project id, no service account key
    if not firebase_admin._apps:
        firebase_admin.initialize_app(options={"projectId": settings.FIREBASE_PROJECT_ID})
    yield


app = FastAPI(
    title="ZPI Backend",
    version="1.0.0",
    lifespan=lifespan,
)

app.include_router(api_router)


@app.get("/")
async def root():
    return {"message": "Hello World"}
