from datetime import datetime
from uuid import UUID

from pydantic import (
    BaseModel,
    ConfigDict,
    Field,
    field_validator,
    model_validator,
)

from app.services.recurrence import validate_rrule


def validate_local_datetime(value: datetime) -> datetime:
    if value.tzinfo is not None:
        raise ValueError("starts_at_local must be the senior's local time, without timezone")

    return value


def empty_to_none(value: str | None) -> str | None:
    if value is None or not value.strip():
        return None

    return value


class ReminderCreate(BaseModel):
    senior_id: UUID
    category_id: UUID
    title: str = Field(min_length=1, max_length=255)
    description: str | None = Field(default=None, max_length=2000)
    starts_at_local: datetime
    # NULL = one-time reminder
    rrule: str | None = None

    model_config = ConfigDict(str_strip_whitespace=True)

    @field_validator("description")
    @classmethod
    def validate_description(cls, value: str | None) -> str | None:
        return empty_to_none(value)

    @field_validator("starts_at_local")
    @classmethod
    def validate_starts_at_local(cls, value: datetime) -> datetime:
        return validate_local_datetime(value)

    @model_validator(mode="after")
    def validate_recurrence(self) -> "ReminderCreate":
        if self.rrule is not None:
            self.rrule = validate_rrule(self.rrule, self.starts_at_local)

        return self


class ReminderUpdate(BaseModel):
    category_id: UUID | None = None
    title: str | None = Field(default=None, min_length=1, max_length=255)
    description: str | None = Field(default=None, max_length=2000)
    starts_at_local: datetime | None = None
    # Setting null turns a recurring reminder into a one-time reminder
    rrule: str | None = None

    model_config = ConfigDict(str_strip_whitespace=True)

    @field_validator("description")
    @classmethod
    def validate_description(cls, value: str | None) -> str | None:
        return empty_to_none(value)

    @field_validator("starts_at_local")
    @classmethod
    def validate_starts_at_local(cls, value: datetime | None) -> datetime | None:
        if value is None:
            return value

        return validate_local_datetime(value)


class ReminderResponse(BaseModel):
    id: UUID
    senior_id: UUID
    category_id: UUID
    title: str
    description: str | None
    starts_at_local: datetime
    rrule: str | None
    is_active: bool
    created_at: datetime
    updated_at: datetime

    model_config = ConfigDict(from_attributes=True)


class ReminderPage(BaseModel):
    items: list[ReminderResponse]
    total: int
    page: int
    limit: int
    total_pages: int
