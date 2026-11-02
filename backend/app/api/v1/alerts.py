from uuid import UUID

from fastapi import APIRouter, BackgroundTasks, Depends, Query, Response, status
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import get_current_caregiver, get_current_senior
from app.db.session import get_db
from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.schemas.alert import AlertPage, AlertResponse
from app.services.alert_service import (
    create_sos_alert,
    list_alerts,
    mark_alert_read,
    mark_all_alerts_read,
)
from app.services.push_service import send_new_alert

router = APIRouter(
    prefix="/alerts",
    tags=["Alerts"],
)


@router.get("/", response_model=AlertPage)
async def list_alerts_endpoint(
    senior_id: UUID | None = Query(default=None),
    unread_only: bool = Query(default=False),
    page: int = Query(default=1, ge=1),
    limit: int = Query(default=20, ge=1, le=100),
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> AlertPage:
    """Alerts about the logged-in caregiver's seniors (or one of them), newest first."""
    return await list_alerts(
        db,
        caregiver.id,
        senior_id=senior_id,
        unread_only=unread_only,
        page=page,
        limit=limit,
    )


@router.post(
    "/sos",
    response_model=AlertResponse,
    status_code=status.HTTP_201_CREATED,
)
async def create_sos_alert_endpoint(
    response: Response,
    background_tasks: BackgroundTasks,
    senior: Senior = Depends(get_current_senior),
    db: AsyncSession = Depends(get_db),
) -> AlertResponse:
    """The senior pressed SOS on the paired phone; the senior comes from the token.

    201 with a new alert, or 200 with the unread SOS from the last few minutes if the
    button was pressed again. A new alert is pushed to the caregiver right away.
    """
    alert, created = await create_sos_alert(db, senior)

    if created:
        background_tasks.add_task(send_new_alert, alert.id)
    else:
        response.status_code = status.HTTP_200_OK

    return alert


@router.post(
    "/read-all",
    status_code=status.HTTP_204_NO_CONTENT,
)
async def mark_all_alerts_read_endpoint(
    senior_id: UUID | None = Query(default=None),
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> Response:
    """Mark all unread alerts of the caregiver's seniors (or one of them) as read."""
    await mark_all_alerts_read(db, caregiver.id, senior_id=senior_id)
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.post("/{alert_id}/read", response_model=AlertResponse)
async def mark_alert_read_endpoint(
    alert_id: UUID,
    caregiver: Caregiver = Depends(get_current_caregiver),
    db: AsyncSession = Depends(get_db),
) -> AlertResponse:
    """Mark one alert as read. Only for the caregiver of its senior, anyone else gets 404."""
    return await mark_alert_read(db, alert_id, caregiver.id)
