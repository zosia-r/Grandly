from __future__ import annotations
from typing import TYPE_CHECKING
import enum
import uuid
from datetime import datetime, time

from sqlalchemy import DateTime, Enum as SQLEnum, String, Text, Time, ForeignKey, select
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import column_property, relationship, Mapped, mapped_column
from app.db.session import Base
from app.models.caregiver import Caregiver

if TYPE_CHECKING:
    from app.models.alert import Alert
    from app.models.caregiver import Caregiver
    from app.models.reminder import Reminder
    from app.models.senior_pairing_code import SeniorPairingCode
    from app.models.wake_up import WakeUp


DEFAULT_TIMEZONE = "Europe/Warsaw"


class Sex(str, enum.Enum):
    FEMALE = "FEMALE"
    MALE = "MALE"


class Senior(Base):
    __tablename__ = "seniors"

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    first_name: Mapped[str] = mapped_column(String(100), nullable=False)
    last_name: Mapped[str] = mapped_column(String(100), nullable=False)
    # Required: the voice exercise model needs it
    sex: Mapped[Sex] = mapped_column(SQLEnum(Sex, name="sex"), nullable=False)
    caregiver_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("caregivers.id", ondelete="CASCADE"), nullable=False)
    # IANA timezone name, reminders are calculated in the senior's local time
    timezone: Mapped[str] = mapped_column(
        String(64), nullable=False, default=DEFAULT_TIMEZONE, server_default=DEFAULT_TIMEZONE
    )
    fcm_token: Mapped[str | None] = mapped_column(Text, nullable=True)
    # Local time by which the senior should check in, otherwise the caregiver gets
    # a NO_WAKE_UP alert. NULL = no alert
    wake_up_alert_time: Mapped[time | None] = mapped_column(Time, nullable=True)
    paired_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    # The profile photo itself is in the photo storage; NULL = no photo
    photo_updated_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)

    caregiver: Mapped[Caregiver] = relationship("Caregiver", back_populates="seniors")
    reminders: Mapped[list[Reminder]] = relationship("Reminder", back_populates="senior", cascade="all, delete-orphan")
    alerts: Mapped[list[Alert]] = relationship("Alert", back_populates="senior", cascade="all, delete-orphan")
    wake_ups: Mapped[list[WakeUp]] = relationship("WakeUp", back_populates="senior", cascade="all, delete-orphan")
    pairing_code: Mapped[SeniorPairingCode | None] = relationship(
        "SeniorPairingCode", back_populates="senior", cascade="all, delete-orphan", uselist=False
    )


# Not a column: the caregiver's phone, read together with the senior
Senior.caregiver_phone = column_property(
    select(Caregiver.phone_number).where(Caregiver.id == Senior.caregiver_id).scalar_subquery()
)
Senior.caregiver_photo_updated_at = column_property(
    select(Caregiver.photo_updated_at).where(Caregiver.id == Senior.caregiver_id).scalar_subquery()
)
