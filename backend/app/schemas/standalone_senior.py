from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, ConfigDict, field_validator

from app.models.senior import DEFAULT_TIMEZONE
from app.schemas.senior import validate_timezone_name


class StandaloneSeniorRegister(BaseModel):
    timezone: str = DEFAULT_TIMEZONE

    model_config = ConfigDict(str_strip_whitespace=True, extra="forbid")

    @field_validator("timezone")
    @classmethod
    def validate_timezone(cls, value: str) -> str:
        return validate_timezone_name(value)


class StandaloneSeniorResponse(BaseModel):
    id: UUID
    timezone: str
    created_at: datetime

    model_config = ConfigDict(from_attributes=True)
