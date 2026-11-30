import re
from datetime import datetime
from uuid import UUID

from pydantic import (
    BaseModel,
    ConfigDict,
    EmailStr,
    Field,
    field_validator,
)


class CaregiverCreate(BaseModel):
    first_name: str = Field(min_length=1, max_length=100)
    last_name: str = Field(min_length=1, max_length=100)
    email: EmailStr

    model_config = ConfigDict(str_strip_whitespace=True)

    @field_validator("first_name", "last_name")
    @classmethod
    def validate_name(cls, value: str) -> str:
        value = value.strip()

        if not value:
            raise ValueError("Name cannot be empty")

        return value

    @field_validator("email")
    @classmethod
    def normalize_email(cls, value: EmailStr) -> str:
        return str(value).strip().lower()


def normalize_phone_number(value: str) -> str:
    """Drop spaces, dashes, dots and brackets; then digits with an optional leading +,
    7 to 15 of them (the international maximum)."""
    value = re.sub(r"[\s\-.()]", "", value)

    if not re.fullmatch(r"\+?\d{7,15}", value):
        raise ValueError("Phone number must have 7 to 15 digits, optionally starting with +")

    return value


class CaregiverUpdate(BaseModel):
    """The names (guessed from the Firebase display name on the first login) and the phone
    number can be edited. The email comes from the verified Firebase token, so it is not
    editable here; extra="forbid" answers 422 instead of silently ignoring it."""

    first_name: str | None = Field(default=None, min_length=1, max_length=100)
    last_name: str | None = Field(default=None, min_length=1, max_length=100)
    # null removes it
    phone_number: str | None = None

    model_config = ConfigDict(str_strip_whitespace=True, extra="forbid")

    @field_validator("phone_number")
    @classmethod
    def validate_phone_number(cls, value: str | None) -> str | None:
        if value is None:
            return value

        return normalize_phone_number(value)

    @field_validator("first_name", "last_name")
    @classmethod
    def validate_name(cls, value: str | None) -> str | None:
        if value is None:
            return value

        value = value.strip()

        if not value:
            raise ValueError("Name cannot be empty")

        return value


class CaregiverResponse(BaseModel):
    id: UUID
    first_name: str
    last_name: str
    email: EmailStr
    phone_number: str | None
    # When the photo last changed (GET /caregivers/{id}/photo); None = no photo
    photo_updated_at: datetime | None

    model_config = ConfigDict(from_attributes=True)
