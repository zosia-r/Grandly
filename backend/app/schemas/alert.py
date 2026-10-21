from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, ConfigDict

from app.models.alert import AlertType
from app.models.occurrence import OccurrenceStatus


class AlertSenior(BaseModel):
    """Who the alert is about, so the panel can show the name without another request."""

    id: UUID
    first_name: str
    last_name: str

    model_config = ConfigDict(from_attributes=True)


class AlertOccurrence(BaseModel):
    """The reminder instance a MISSED_TASK or LATE_COMPLETION alert is about."""

    id: UUID
    reminder_id: UUID
    title: str
    scheduled_at: datetime
    status: OccurrenceStatus
    completed_at: datetime | None


class AlertResponse(BaseModel):
    id: UUID
    type: AlertType
    created_at: datetime
    # NULL = not read yet
    read_at: datetime | None
    senior: AlertSenior
    # NULL for alerts not tied to a reminder (NO_WAKE_UP, SOS)
    occurrence: AlertOccurrence | None


class AlertPage(BaseModel):
    items: list[AlertResponse]
    total: int
    page: int
    limit: int
    total_pages: int
    # Unread alerts of the same seniors regardless of the unread_only filter, for a badge
    unread_count: int
