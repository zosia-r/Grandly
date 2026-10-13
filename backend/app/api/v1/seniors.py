from fastapi import APIRouter

router = APIRouter(
    prefix="/seniors",
    tags=["Seniors"],
)


@router.get("/")
async def get_seniors():
    return {"message": "list of seniors"}