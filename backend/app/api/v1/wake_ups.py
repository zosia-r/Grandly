from fastapi import APIRouter, Depends, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import get_current_senior
from app.db.session import get_db
from app.models.senior import Senior
from app.schemas.wake_up import WakeUpCreate, WakeUpResponse
from app.services.wake_up_service import check_in

router = APIRouter(
    prefix="/wake-ups",
    tags=["Wake-ups"],
)


@router.post(
    "/",
    response_model=WakeUpResponse,
    status_code=status.HTTP_201_CREATED,
)
async def check_in_endpoint(
    response: Response,
    data: WakeUpCreate | None = None,
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> WakeUpResponse:
    """The senior's morning check-in from the greeting screen; the senior comes from the token.

    201 with a new check-in, or 200 with today's first check-in if the senior already
    checked in. The body can be omitted (check-in made now).
    """
    wake_up, created = await check_in(db, senior, data or WakeUpCreate())

    if not created:
        response.status_code = status.HTTP_200_OK

    return wake_up
