from datetime import date, datetime
from uuid import UUID

from pydantic import BaseModel, ConfigDict, field_validator

from app.schemas.occurrence import validate_aware_datetime


class WakeUpCreate(BaseModel):
    """The senior tapped the greeting on the morning screen."""

    # When the senior tapped it; NULL = now. Sent by the phone, because a check-in made
    # offline reaches the server later
    woke_up_at: datetime | None = None

    model_config = ConfigDict(extra="forbid")

    @field_validator("woke_up_at")
    @classmethod
    def validate_woke_up_at(cls, value: datetime | None) -> datetime | None:
        if value is None:
            return value

        return validate_aware_datetime(value)


class WakeUpResponse(BaseModel):
    id: UUID
    senior_id: UUID
    # Day in the senior's timezone
    local_date: date
    woke_up_at: datetime

    model_config = ConfigDict(from_attributes=True)
