from __future__ import annotations
from typing import TYPE_CHECKING
import uuid

from sqlalchemy import String, ForeignKey
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import relationship, Mapped, mapped_column
from app.db.session import Base

if TYPE_CHECKING:
    from app.models.caregiver import Caregiver
    from app.models.reminder import Reminder


class Senior(Base):
    __tablename__ = "seniors"

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    first_name: Mapped[str] = mapped_column(String(100), nullable=False)
    last_name: Mapped[str] = mapped_column(String(100), nullable=False)
    caregiver_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("caregivers.id", ondelete="CASCADE"), nullable=False)

    caregiver: Mapped[Caregiver] = relationship("Caregiver", back_populates="seniors")
    reminders: Mapped[list[Reminder]] = relationship("Reminder", back_populates="senior", cascade="all, delete-orphan")