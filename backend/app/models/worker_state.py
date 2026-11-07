from datetime import datetime

from sqlalchemy import CheckConstraint, DateTime, Integer
from sqlalchemy.orm import Mapped, mapped_column

from app.db.session import Base


class WorkerState(Base):
    """Progress of the background worker, kept in a single row."""

    __tablename__ = "worker_state"
    __table_args__ = (CheckConstraint("id = 1", name="ck_worker_state_single_row"),)

    id: Mapped[int] = mapped_column(Integer, primary_key=True, default=1)
    # Every occurrence before this time is stored as a row; later ones are calculated
    # from the reminders' rules
    occurrences_saved_until: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
