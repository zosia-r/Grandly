from __future__ import annotations
from typing import TYPE_CHECKING
import uuid

from sqlalchemy import String, Text, ForeignKey
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import relationship, Mapped, mapped_column
from app.db.session import Base

if TYPE_CHECKING:
    from app.models.alert import Alert
    from app.models.caregiver import Caregiver
    from app.models.reminder import Reminder


DEFAULT_TIMEZONE = "Europe/Warsaw"


class Senior(Base):
    __tablename__ = "seniors"

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    first_name: Mapped[str] = mapped_column(String(100), nullable=False)
    last_name: Mapped[str] = mapped_column(String(100), nullable=False)
    caregiver_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("caregivers.id", ondelete="CASCADE"), nullable=False)
    # IANA timezone name, reminders are calculated in the senior's local time
    timezone: Mapped[str] = mapped_column(
        String(64), nullable=False, default=DEFAULT_TIMEZONE, server_default=DEFAULT_TIMEZONE
    )
    fcm_token: Mapped[str | None] = mapped_column(Text, nullable=True)

    caregiver: Mapped[Caregiver] = relationship("Caregiver", back_populates="seniors")
    reminders: Mapped[list[Reminder]] = relationship("Reminder", back_populates="senior", cascade="all, delete-orphan")
    alerts: Mapped[list[Alert]] = relationship("Alert", back_populates="senior", cascade="all, delete-orphan")
