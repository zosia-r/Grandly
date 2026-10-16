from uuid import UUID

from pydantic import BaseModel, ConfigDict


class CategoryResponse(BaseModel):
    id: UUID
    name: str
    icon: str | None
    color: str | None
    requires_confirmation: bool
    grace_minutes: int | None
    notify_caregiver_on_miss: bool
    all_day: bool
    notify_minutes_before: list[int]

    model_config = ConfigDict(from_attributes=True)
