from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, ConfigDict, field_validator, model_validator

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


class OccurrenceUpdate(BaseModel):
    """The caregiver changes one occurrence, identified by its reminder and original time."""

    original_scheduled_at: datetime
    # PENDING undoes an earlier change; MISSED is decided by the backend, not set by hand
    status: OccurrenceStatus | None = None
    # New time of this occurrence only (moving it)
    scheduled_at: datetime | None = None
    # Only with status DONE: when the senior did it; NULL = now
    completed_at: datetime | None = None

    model_config = ConfigDict(extra="forbid")

    @field_validator("original_scheduled_at")
    @classmethod
    def validate_original_scheduled_at(cls, value: datetime) -> datetime:
        return validate_aware_datetime(value)

    @field_validator("scheduled_at", "completed_at")
    @classmethod
    def validate_optional_times(cls, value: datetime | None) -> datetime | None:
        if value is None:
            return value

        return validate_aware_datetime(value)

    @field_validator("status")
    @classmethod
    def validate_status(cls, value: OccurrenceStatus | None) -> OccurrenceStatus | None:
        if value == OccurrenceStatus.MISSED:
            raise ValueError("MISSED is set automatically and cannot be chosen")

        return value

    @model_validator(mode="after")
    def validate_changes(self) -> "OccurrenceUpdate":
        if self.status is None and self.scheduled_at is None:
            raise ValueError("Provide status, scheduled_at or both")

        if self.completed_at is not None and self.status != OccurrenceStatus.DONE:
            raise ValueError("completed_at can only be sent with status DONE")

        return self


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
