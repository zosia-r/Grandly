from __future__ import annotations
from typing import TYPE_CHECKING
import uuid
from datetime import date, datetime

from sqlalchemy import Date, DateTime, ForeignKey, UniqueConstraint
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import relationship, Mapped, mapped_column
from app.db.session import Base

if TYPE_CHECKING:
    from app.models.senior import Senior


class WakeUp(Base):
    """Senior's morning check-in from the greeting screen, at most one per day."""

    __tablename__ = "wake_ups"
    __table_args__ = (
        UniqueConstraint("senior_id", "local_date", name="uq_wake_ups_senior_id_local_date"),
    )

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    senior_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("seniors.id", ondelete="CASCADE"), nullable=False
    )

    # Day in the senior's timezone, so "did they wake up today" doesn't depend on UTC
    local_date: Mapped[date] = mapped_column(Date, nullable=False)
    # When the senior tapped the greeting (reported by the phone, may arrive late if offline)
    woke_up_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)

    senior: Mapped[Senior] = relationship("Senior", back_populates="wake_ups")
