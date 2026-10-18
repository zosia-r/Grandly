from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, field_validator

from app.models.occurrence import OccurrenceStatus
from app.schemas.category import CategoryResponse


def validate_aware_datetime(value: datetime) -> datetime:
    if value.tzinfo is None:
        raise ValueError("must include a timezone, e.g. 2026-11-01T07:00:00Z")

    return value


class OccurrenceComplete(BaseModel):
    """The senior confirms one occurrence, identified by its reminder and original time."""

    original_scheduled_at: datetime
    # When the senior tapped "Done" on the phone; NULL = now. Sent by the phone,
    # because a confirmation made offline reaches the server later
    completed_at: datetime | None = None

    @field_validator("original_scheduled_at")
    @classmethod
    def validate_original_scheduled_at(cls, value: datetime) -> datetime:
        return validate_aware_datetime(value)

    @field_validator("completed_at")
    @classmethod
    def validate_completed_at(cls, value: datetime | None) -> datetime | None:
        if value is None:
            return value

        return validate_aware_datetime(value)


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
