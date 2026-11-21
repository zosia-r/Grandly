"""Voice exercise module (see voice_architecture.md), kept in its own database schema, so
the whole module can be removed with one migration (DROP SCHEMA voice CASCADE).

Every table hangs on public.seniors with ON DELETE CASCADE: deleting a senior removes
all their voice data.
"""

import enum
import uuid
from datetime import datetime
from typing import Any

from sqlalchemy import (
    Boolean,
    DateTime,
    Enum as SQLEnum,
    Float,
    ForeignKey,
    Index,
    Integer,
    Text,
    UniqueConstraint,
    func,
    text,
    true,
)
from sqlalchemy.dialects.postgresql import JSONB, UUID
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.session import Base

SCHEMA = "voice"


class VoiceTask(str, enum.Enum):
    # Semantic fluency: as many words of a category as possible, 60 s
    SFT = "SFT"
    # Phonemic fluency: as many words starting with a letter as possible, 60 s
    PFT = "PFT"
    # Picture description, 15-180 s
    CTD = "CTD"


class VoiceSessionStatus(str, enum.Enum):
    CREATED = "CREATED"
    # At least one recording uploaded
    UPLOADING = "UPLOADING"
    # Closed by the phone (or after 24 h with a recording), waiting for the voice-worker
    QUEUED = "QUEUED"
    PROCESSING = "PROCESSING"
    DONE = "DONE"
    # Technical error after the last attempt
    FAILED = "FAILED"
    # Not closed within 24 h and without any recording
    EXPIRED = "EXPIRED"


# A senior has at most one session in these states
OPEN_SESSION_STATUSES = (VoiceSessionStatus.CREATED, VoiceSessionStatus.UPLOADING)


class VoiceQualityStatus(str, enum.Enum):
    OK = "OK"
    # Too short, too quiet or too little speech; left out of the personal norm
    BAD = "BAD"


class VoiceBaselineState(str, enum.Enum):
    # Learning the senior's usual level (the first 5 sessions); nothing is judged yet
    CALIBRATING = "CALIBRATING"
    ACTIVE = "ACTIVE"


def _enum(enum_class: type[enum.Enum], name: str) -> SQLEnum:
    return SQLEnum(enum_class, name=name, schema=SCHEMA)


class VoiceTaskVariant(Base):
    """One of the 5 equally hard variants of a task, used in turns (seed data)."""

    __tablename__ = "task_variants"
    __table_args__ = (
        UniqueConstraint("task", "position", name="uq_task_variants_task_position"),
        {"schema": SCHEMA},
    )

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    task: Mapped[VoiceTask] = mapped_column(_enum(VoiceTask, "voice_task"), nullable=False)
    # Order of the rotation, 1-5
    position: Mapped[int] = mapped_column(Integer, nullable=False)
    # E.g. PFT_K
    code: Mapped[str] = mapped_column(Text, nullable=False, unique=True)
    # Read to the senior by the phone (TTS)
    instruction_text: Mapped[str] = mapped_column(Text, nullable=False)
    # The category, the letter, or image_key with the picture's information units
    params: Mapped[dict[str, Any]] = mapped_column(JSONB, nullable=False)
    active: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True, server_default=true())


class VoiceConsent(Base):
    """The senior's consent to the voice exercise. Rows stay after withdrawal, as history;
    valid = not withdrawn and not expired.
    """

    __tablename__ = "consents"
    __table_args__ = {"schema": SCHEMA}

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    senior_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("seniors.id", ondelete="CASCADE"), nullable=False, index=True
    )
    # Which wording of the consent the senior accepted
    consent_text_version: Mapped[str] = mapped_column(Text, nullable=False)
    granted_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now()
    )
    # granted_at + 6 months; then the app asks again (a new row)
    expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    withdrawn_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)


class VoiceSession(Base):
    """One weekly exercise: up to 3 recordings, one per task. The status column is also the
    voice-worker's queue.
    """

    __tablename__ = "sessions"
    __table_args__ = (
        # The worker takes the oldest QUEUED session
        Index("ix_sessions_status_completed_at", "status", "completed_at"),
        # One open session per senior; the phone continues it after a restart
        Index(
            "uq_sessions_one_open_per_senior",
            "senior_id",
            unique=True,
            postgresql_where=text("status IN ('CREATED', 'UPLOADING')"),
        ),
        {"schema": SCHEMA},
    )

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    senior_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey("seniors.id", ondelete="CASCADE"), nullable=False, index=True
    )
    status: Mapped[VoiceSessionStatus] = mapped_column(
        _enum(VoiceSessionStatus, "voice_session_status"),
        nullable=False,
        default=VoiceSessionStatus.CREATED,
        server_default=VoiceSessionStatus.CREATED.value,
    )
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now()
    )
    # Closed by the phone or by the 24 h expiry; NULL while open
    completed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)

    # Queue bookkeeping of the voice-worker
    attempts: Mapped[int] = mapped_column(Integer, nullable=False, default=0, server_default="0")
    last_error: Mapped[str | None] = mapped_column(Text, nullable=True)
    processing_started_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)

    recordings: Mapped[list["VoiceRecording"]] = relationship(
        back_populates="session", cascade="all, delete-orphan", passive_deletes=True
    )


class VoiceRecording(Base):
    """One task of a session. Created with the session, so the assigned variant survives
    an app restart; uploaded_at stays NULL until the phone uploads the audio.
    """

    __tablename__ = "recordings"
    __table_args__ = (
        UniqueConstraint("session_id", "variant_id", name="uq_recordings_session_id_variant_id"),
        {"schema": SCHEMA},
    )

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    session_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey(f"{SCHEMA}.sessions.id", ondelete="CASCADE"), nullable=False, index=True
    )
    # The task follows from the variant. RESTRICT: a variant that was used stays in the table
    # (set active = false instead)
    variant_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey(f"{SCHEMA}.task_variants.id", ondelete="RESTRICT"), nullable=False
    )

    # Where the audio is; set by the backend, never taken from the phone.
    # NULL before the upload and after the audio was deleted
    storage_path: Mapped[str | None] = mapped_column(Text, nullable=True)
    duration_s: Mapped[float | None] = mapped_column(Float, nullable=True)
    # From the phone's check, later possibly BAD after the worker's own check
    quality_status: Mapped[VoiceQualityStatus | None] = mapped_column(
        _enum(VoiceQualityStatus, "voice_quality_status"), nullable=True
    )
    quality_reason: Mapped[str | None] = mapped_column(Text, nullable=True)
    # NULL = not uploaded; the worker skips it
    uploaded_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    files_deleted_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)

    session: Mapped[VoiceSession] = relationship(back_populates="recordings")
    variant: Mapped[VoiceTaskVariant] = relationship()


class VoiceFeatures(Base):
    """Features computed from one recording; a JSON object, so the list can change without
    a migration (validated with Pydantic).
    """

    __tablename__ = "features"
    __table_args__ = (
        UniqueConstraint("recording_id", "pipeline_version", name="uq_features_recording_id_pipeline_version"),
        {"schema": SCHEMA},
    )

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    recording_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey(f"{SCHEMA}.recordings.id", ondelete="CASCADE"), nullable=False
    )
    pipeline_version: Mapped[str] = mapped_column(Text, nullable=False)
    # The model's input: a1_* (eGeMAPS), a2_* (speech and pauses), t1_* (from the transcript)
    features: Mapped[dict[str, Any]] = mapped_column(JSONB, nullable=False)
    # The recording conditions, not used by the model: loudness, clipping, SNR, speech / silence time
    audio: Mapped[dict[str, Any] | None] = mapped_column(JSONB, nullable=True)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now()
    )


class VoiceScore(Base):
    """The model's result for a session, from the tasks it has (1-3); one per session."""

    __tablename__ = "scores"
    __table_args__ = {"schema": SCHEMA}

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    session_id: Mapped[uuid.UUID] = mapped_column(
        ForeignKey(f"{SCHEMA}.sessions.id", ondelete="CASCADE"), nullable=False, unique=True
    )
    model_version: Mapped[str] = mapped_column(Text, nullable=False)
    probability: Mapped[float] = mapped_column(Float, nullable=False)
    # Per task, only the tasks present, e.g. {"SFT": 0.21, "CTD": 0.35}
    task_probabilities: Mapped[dict[str, float]] = mapped_column(JSONB, nullable=False)
    created_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now()
    )


class VoiceBaseline(Base):
    """The senior's usual level of one metric (shared by all variants of a task), the
    reference the next sessions are compared with.
    """

    __tablename__ = "baselines"
    __table_args__ = (
        UniqueConstraint(
            "senior_id", "metric", "pipeline_version", name="uq_baselines_senior_id_metric_pipeline_version"
        ),
        {"schema": SCHEMA},
    )

    id: Mapped[uuid.UUID] = mapped_column(UUID(as_uuid=True), primary_key=True, default=uuid.uuid4)
    senior_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("seniors.id", ondelete="CASCADE"), nullable=False)
    # E.g. SFT.correct_words
    metric: Mapped[str] = mapped_column(Text, nullable=False)
    pipeline_version: Mapped[str] = mapped_column(Text, nullable=False)

    median: Mapped[float | None] = mapped_column(Float, nullable=True)
    # Median absolute deviation
    mad: Mapped[float | None] = mapped_column(Float, nullable=True)
    # Smoothed recent value, so one worse day does not change the picture
    ewma: Mapped[float | None] = mapped_column(Float, nullable=True)
    n_sessions: Mapped[int] = mapped_column(Integer, nullable=False, default=0, server_default="0")
    state: Mapped[VoiceBaselineState] = mapped_column(
        _enum(VoiceBaselineState, "voice_baseline_state"),
        nullable=False,
        default=VoiceBaselineState.CALIBRATING,
        server_default=VoiceBaselineState.CALIBRATING.value,
    )
    # Sessions in a row clearly below the usual level; a change is shown after a few
    consecutive_deviations: Mapped[int] = mapped_column(Integer, nullable=False, default=0, server_default="0")
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), nullable=False, server_default=func.now(), onupdate=func.now()
    )
