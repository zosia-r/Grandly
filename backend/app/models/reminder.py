from __future__ import annotations
from typing import TYPE_CHECKING
import uuid
import enum
from datetime import date, time

from sqlalchemy import String, Text, Date, Time, Integer, ForeignKey, Enum as SQLEnum
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import relationship, Mapped, mapped_column
from app.db.session import Base

if TYPE_CHECKING:
    from app.models.senior import Senior
    from app.models.task_execution import TaskExecution


class ReminderType(str, enum.Enum):
    DOCTOR = "DOCTOR"
    MEDICATION = "MEDICATION"
    EVENT = "EVENT"
    REMINDER = "REMINDER"


class RecurrenceType(str, enum.Enum):
    HOURS = "HOURS"
    DAYS = "DAYS"
    WEEKS = "WEEKS"


class Reminder(Base):
    __tablename__ = "reminders"

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    senior_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("seniors.id", ondelete="CASCADE"), nullable=False)
    
    type: Mapped[ReminderType] = mapped_column(SQLEnum(ReminderType), nullable=False)
    title: Mapped[str] = mapped_column(String(255), nullable=False)
    description: Mapped[str | None] = mapped_column(Text, nullable=True)
    
    day: Mapped[date] = mapped_column(Date, nullable=False)
    time: Mapped[time] = mapped_column(Time, nullable=False)
    
    recurrence_type: Mapped[RecurrenceType | None] = mapped_column(SQLEnum(RecurrenceType), nullable=True)
    recurrence_value: Mapped[int | None] = mapped_column(Integer, nullable=True)

    senior: Mapped[Senior] = relationship("Senior", back_populates="reminders")
    task_executions: Mapped[list[TaskExecution]] = relationship("TaskExecution", back_populates="reminder", cascade="all, delete-orphan")