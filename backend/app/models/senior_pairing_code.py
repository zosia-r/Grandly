from __future__ import annotations
from typing import TYPE_CHECKING
import uuid
from datetime import datetime

from sqlalchemy import DateTime, ForeignKey, String
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import relationship, Mapped, mapped_column
from app.db.session import Base

if TYPE_CHECKING:
    from app.models.senior import Senior


class SeniorPairingCode(Base):
    """One-time code the caregiver shows as a QR code to sign in the senior's phone."""

    __tablename__ = "senior_pairing_codes"

    # Primary key on senior_id: a senior has at most one active code, a new one replaces it
    senior_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("seniors.id", ondelete="CASCADE"), primary_key=True
    )
    # SHA-256 hex of the code; the code itself is never stored
    code_hash: Mapped[str] = mapped_column(String(64), unique=True, index=True, nullable=False)
    expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)

    senior: Mapped[Senior] = relationship("Senior", back_populates="pairing_code")
