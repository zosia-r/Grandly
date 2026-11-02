from __future__ import annotations
from typing import TYPE_CHECKING
import enum
import uuid
from datetime import datetime

from sqlalchemy import DateTime, Enum as SQLEnum, ForeignKey, Index, func
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import relationship, Mapped, mapped_column
from app.db.session import Base

if TYPE_CHECKING:
    from app.models.occurrence import Occurrence
    from app.models.senior import Senior


class AlertType(str, enum.Enum):
    MISSED_TASK = "MISSED_TASK"
    LATE_COMPLETION = "LATE_COMPLETION"
    # Senior did not check in on the greeting screen by seniors.wake_up_alert_time
    NO_WAKE_UP = "NO_WAKE_UP"
    # Senior pressed the SOS button
    SOS = "SOS"


class Alert(Base):
    """Notification for the senior's caregiver (found via seniors.caregiver_id)."""

    __tablename__ = "alerts"
    __table_args__ = (
        Index("ix_alerts_senior_id_read_at", "senior_id", "read_at"),
    )

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    senior_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("seniors.id", ondelete="CASCADE"), nullable=False
    )
    occurrence_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("occurrences.id", ondelete="SET NULL"), nullable=True
    )

    type: Mapped[AlertType] = mapped_column(SQLEnum(AlertType, name="alert_type"), nullable=False)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now()
    )
    # When the push to the caregiver's browsers was sent (also set when they have none).
    # NULL = not sent yet
    sent_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    read_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)

    senior: Mapped[Senior] = relationship("Senior", back_populates="alerts")
    occurrence: Mapped[Occurrence | None] = relationship("Occurrence")
