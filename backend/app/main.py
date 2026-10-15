from fastapi import FastAPI

from app.api.v1.router import api_router

app = FastAPI(
    title="ZPI Backend",
    version="1.0.0",
)

app.include_router(api_router)


@app.get("/")
async def root():
    return {"message": "Hello World"}