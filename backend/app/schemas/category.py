from uuid import UUID

from pydantic import BaseModel, ConfigDict


class CategoryResponse(BaseModel):
    id: UUID
    code: str
    requires_confirmation: bool
    grace_minutes: int | None
    notify_caregiver_on_miss: bool
    all_day: bool
    show_in_calendar: bool
    # Managed by the backend (the weekly voice exercise): leave it out of category pickers;
    # its reminders can only be moved to another time, not deleted
    is_system: bool
    notify_minutes_before: list[int]

    model_config = ConfigDict(from_attributes=True)
