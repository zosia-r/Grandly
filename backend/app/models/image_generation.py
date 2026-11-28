import uuid
from datetime import datetime

from sqlalchemy import CheckConstraint, DateTime, ForeignKey, Index, func
from sqlalchemy.dialects.postgresql import UUID
from sqlalchemy.orm import Mapped, mapped_column

from app.db.session import Base


class ImageGeneration(Base):
    """One image generation call, kept only for the daily limit; the image itself is not stored.

    Made by a paired senior or by a standalone one, never both.
    """

    __tablename__ = "image_generations"
    __table_args__ = (
        Index("ix_image_generations_senior_id_created_at", "senior_id", "created_at"),
        Index("ix_image_generations_standalone_senior_id_created_at", "standalone_senior_id", "created_at"),
        CheckConstraint(
            "num_nonnulls(senior_id, standalone_senior_id) = 1",
            name="ck_image_generations_one_requester",
        ),
    )

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    senior_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("seniors.id", ondelete="CASCADE"), nullable=True
    )
    standalone_senior_id: Mapped[uuid.UUID | None] = mapped_column(
        ForeignKey("standalone_seniors.id", ondelete="CASCADE"), nullable=True
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now()
    )
