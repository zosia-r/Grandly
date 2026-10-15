import uuid

from sqlalchemy import Boolean, Integer, String, text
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
    name: Mapped[str] = mapped_column(String(100), unique=True, nullable=False)
    icon: Mapped[str | None] = mapped_column(String(50), nullable=True)
    color: Mapped[str | None] = mapped_column(String(7), nullable=True)

    # Senior has to confirm the task, otherwise it becomes MISSED after grace_minutes
    requires_confirmation: Mapped[bool] = mapped_column(Boolean, nullable=False)
    grace_minutes: Mapped[int | None] = mapped_column(Integer, nullable=True)
    notify_caregiver_on_miss: Mapped[bool] = mapped_column(Boolean, nullable=False)

    all_day: Mapped[bool] = mapped_column(Boolean, nullable=False)

    # Early notifications, e.g. [1440, 60] = the day before and 1 hour before
    notify_minutes_before: Mapped[list[int]] = mapped_column(
        ARRAY(Integer),
        nullable=False,
        default=list,
        server_default=text("'{}'"),
    )
