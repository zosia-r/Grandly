from datetime import datetime, time
from uuid import UUID
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from pydantic import (
    BaseModel,
    ConfigDict,
    Field,
    field_validator,
)

from app.models.senior import DEFAULT_TIMEZONE, Sex


def validate_timezone_name(value: str) -> str:
    try:
        ZoneInfo(value)
    except (ZoneInfoNotFoundError, ValueError):
        raise ValueError("Unknown timezone, use an IANA name like 'Europe/Warsaw'") from None

    return value


class SeniorCreate(BaseModel):
    """The senior is added to the logged-in caregiver, so the caregiver id comes from the token."""

    first_name: str = Field(min_length=1, max_length=100)
    last_name: str = Field(min_length=1, max_length=100)
    # Required: the voice exercise model needs it
    sex: Sex
    timezone: str = DEFAULT_TIMEZONE
    # Caregiver gets a NO_WAKE_UP alert if there is no check-in by this local time
    wake_up_alert_time: time | None = None

    # extra="forbid": a caregiver_id in the body is rejected, not silently ignored
    model_config = ConfigDict(str_strip_whitespace=True, extra="forbid")

    @field_validator("timezone")
    @classmethod
    def validate_timezone(cls, value: str) -> str:
        return validate_timezone_name(value)

    @field_validator("first_name", "last_name")
    @classmethod
    def validate_name(cls, value: str) -> str:
        value = value.strip()

        if not value:
            raise ValueError("Name cannot be empty")

        return value


class SeniorUpdate(BaseModel):
    first_name: str | None = Field(default=None, min_length=1, max_length=100)
    last_name: str | None = Field(default=None, min_length=1, max_length=100)
    # Can be changed, not removed (null -> 422)
    sex: Sex | None = None
    timezone: str | None = None
    wake_up_alert_time: time | None = None

    model_config = ConfigDict(str_strip_whitespace=True, extra="forbid")

    @field_validator("timezone")
    @classmethod
    def validate_timezone(cls, value: str | None) -> str | None:
        if value is None:
            return value

        return validate_timezone_name(value)

    @field_validator("first_name", "last_name")
    @classmethod
    def validate_name(cls, value: str | None) -> str | None:
        if value is None:
            return value

        value = value.strip()

        if not value:
            raise ValueError("Name cannot be empty")

        return value


class SeniorResponse(BaseModel):
    id: UUID
    first_name: str
    last_name: str
    sex: Sex
    caregiver_id: UUID
    timezone: str
    wake_up_alert_time: time | None
    paired_at: datetime | None
    # The caregiver's phone number, for the senior's phone to call; None if they gave none
    caregiver_phone: str | None
    # When the photo last changed (GET /seniors/{id}/photo); None = no photo
    photo_updated_at: datetime | None
    # The same for the caregiver's photo (GET /caregivers/{caregiver_id}/photo)
    caregiver_photo_updated_at: datetime | None

    model_config = ConfigDict(from_attributes=True)


class SeniorPage(BaseModel):
    items: list[SeniorResponse]
    total: int
    page: int
    limit: int
    total_pages: int
