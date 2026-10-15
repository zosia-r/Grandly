from __future__ import annotations
from typing import TYPE_CHECKING
import enum
import uuid
from datetime import datetime

from sqlalchemy import DateTime, Enum as SQLEnum, ForeignKey, Index, UniqueConstraint
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import relationship, Mapped, mapped_column
from app.db.session import Base

if TYPE_CHECKING:
    from app.models.reminder import Reminder


class OccurrenceStatus(str, enum.Enum):
    PENDING = "PENDING"
    DONE = "DONE"
    MISSED = "MISSED"
    SKIPPED = "SKIPPED"
    CANCELLED = "CANCELLED"


class Occurrence(Base):
    """One concrete instance of a reminder.

    Rows exist only for the near window and for instances with a status,
    everything further ahead is calculated from the reminder's rule.
    """

    __tablename__ = "occurrences"
    __table_args__ = (
        UniqueConstraint(
            "reminder_id",
            "original_scheduled_at",
            name="uq_occurrences_reminder_id_original_scheduled_at",
        ),
        Index("ix_occurrences_status_scheduled_at", "status", "scheduled_at"),
        Index("ix_occurrences_reminder_id_scheduled_at", "reminder_id", "scheduled_at"),
    )

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    reminder_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("reminders.id", ondelete="CASCADE"), nullable=False
    )

    # When the rule says it happens / when it actually happens (differs only if moved)
    original_scheduled_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    scheduled_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)

    status: Mapped[OccurrenceStatus] = mapped_column(
        SQLEnum(OccurrenceStatus, name="occurrence_status"),
        nullable=False,
        default=OccurrenceStatus.PENDING,
        server_default=OccurrenceStatus.PENDING.value,
    )
    # When the task was actually done (reported by the phone, may arrive late if offline)
    completed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    completed_by_caregiver_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("caregivers.id", ondelete="SET NULL"), nullable=True
    )

    reminder: Mapped[Reminder] = relationship("Reminder", back_populates="occurrences")
