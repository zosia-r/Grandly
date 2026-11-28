import uuid
from datetime import datetime

from sqlalchemy import DateTime, String, func
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import Mapped, mapped_column

from app.db.session import Base
from app.models.senior import DEFAULT_TIMEZONE


class StandaloneSenior(Base):
    """A senior's phone that registered by itself, without a caregiver.

    Signs in anonymously with Firebase and may only generate images; it has no other data.
    """

    __tablename__ = "standalone_seniors"

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    firebase_uid: Mapped[str] = mapped_column(String(128), unique=True, index=True, nullable=False)
    # IANA timezone name; the daily image limit counts the senior's local day
    timezone: Mapped[str] = mapped_column(
        String(64), nullable=False, default=DEFAULT_TIMEZONE, server_default=DEFAULT_TIMEZONE
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now()
    )
    # Set by hand for an account that abuses image generation
    blocked_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
