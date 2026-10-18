from datetime import datetime
from uuid import UUID

from pydantic import BaseModel

from app.models.occurrence import OccurrenceStatus
from app.schemas.category import CategoryResponse


class OccurrenceResponse(BaseModel):
    """One instance of a reminder, with everything an app needs to show it."""

    # NULL = calculated from the rule, not stored in the database yet
    id: UUID | None
    reminder_id: UUID
    original_scheduled_at: datetime
    scheduled_at: datetime
    status: OccurrenceStatus
    completed_at: datetime | None

    title: str
    description: str | None
    category: CategoryResponse
