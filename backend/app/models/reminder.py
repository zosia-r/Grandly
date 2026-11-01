from __future__ import annotations
from typing import TYPE_CHECKING
import uuid
from datetime import datetime

from sqlalchemy import Boolean, DateTime, ForeignKey, String, Text, func, true
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import relationship, Mapped, mapped_column
from app.db.session import Base

if TYPE_CHECKING:
    from app.models.category import Category
    from app.models.occurrence import Occurrence
    from app.models.senior import Senior


class Reminder(Base):
    """Rule describing when a task happens. Concrete instances are Occurrences."""

    __tablename__ = "reminders"

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    senior_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("seniors.id", ondelete="CASCADE"), index=True, nullable=False
    )
    category_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("categories.id", ondelete="RESTRICT"), nullable=False
    )

    title: Mapped[str] = mapped_column(String(255), nullable=False)
    description: Mapped[str | None] = mapped_column(Text, nullable=True)

    # Local time in the senior's timezone (no tz on purpose, so "8:00 every day" survives DST)
    starts_at_local: Mapped[datetime] = mapped_column(DateTime(timezone=False), nullable=False)
    # iCalendar RRULE, e.g. "FREQ=DAILY;BYHOUR=8,14,20". NULL = one-time reminder
    rrule: Mapped[str | None] = mapped_column(Text, nullable=True)

    is_active: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True, server_default=true())
    # Set when an edit replaced this reminder with a new one, which then goes on with the
    # changed values; this one keeps its history unchanged. Always the newest version.
    # SET NULL: rows are removed only together with their senior, in any order
    replaced_by_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("reminders.id", ondelete="SET NULL"), nullable=True
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now()
    )
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now(), onupdate=func.now()
    )

    senior: Mapped[Senior] = relationship("Senior", back_populates="reminders")
    category: Mapped[Category] = relationship("Category")
    occurrences: Mapped[list[Occurrence]] = relationship(
        "Occurrence", back_populates="reminder", cascade="all, delete-orphan"
    )
