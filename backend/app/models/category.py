import uuid

from sqlalchemy import Boolean, Integer, String, false, text, true
from sqlalchemy.dialects.postgresql import ARRAY, UUID
from sqlalchemy.orm import Mapped, mapped_column

from app.db.session import Base


class Category(Base):
    """Fixed list of reminder categories, seeded by a migration.

    The category defines how its reminders behave (confirmation,
    missed-task alerts, early notifications).
    """

    __tablename__ = "categories"

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    # Stable key the apps identify the category by, e.g. "MEDICATION"
    code: Mapped[str] = mapped_column(String(50), unique=True, nullable=False)

    # Senior has to confirm the task, otherwise it becomes MISSED after grace_minutes
    requires_confirmation: Mapped[bool] = mapped_column(Boolean, nullable=False)
    grace_minutes: Mapped[int | None] = mapped_column(Integer, nullable=True)
    notify_caregiver_on_miss: Mapped[bool] = mapped_column(Boolean, nullable=False)

    all_day: Mapped[bool] = mapped_column(Boolean, nullable=False)
    # Whether reminders of this category appear in the senior's calendar view.
    # Alarms are sent either way
    show_in_calendar: Mapped[bool] = mapped_column(
        Boolean, nullable=False, default=True, server_default=true()
    )

    # Reminders of this category are created and removed by the backend itself (the weekly
    # voice exercise): users can only move their time, and the apps leave the category out
    # of their category pickers
    is_system: Mapped[bool] = mapped_column(
        Boolean, nullable=False, default=False, server_default=false()
    )

    # Early notifications, e.g. [1440, 60] = the day before and 1 hour before
    notify_minutes_before: Mapped[list[int]] = mapped_column(
        ARRAY(Integer),
        nullable=False,
        default=list,
        server_default=text("'{}'"),
    )
