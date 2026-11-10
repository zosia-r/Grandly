import enum
from datetime import datetime
from typing import Any
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field

from app.models.voice import VoiceQualityStatus, VoiceSessionStatus, VoiceTask


class VoiceConsentCreate(BaseModel):
    # Which wording of the consent the senior saw and accepted
    consent_text_version: str = Field(min_length=1, max_length=50)

    model_config = ConfigDict(extra="forbid")


class VoiceConsentResponse(BaseModel):
    id: UUID
    consent_text_version: str
    granted_at: datetime
    expires_at: datetime
    withdrawn_at: datetime | None

    model_config = ConfigDict(from_attributes=True)


class VoiceConsentState(str, enum.Enum):
    # Never asked
    NONE = "NONE"
    ACTIVE = "ACTIVE"
    # Ask again; the results so far are kept
    EXPIRED = "EXPIRED"
    WITHDRAWN = "WITHDRAWN"


class VoiceConsentStatus(BaseModel):
    """The senior's consent now: the state and the newest consent behind it."""

    state: VoiceConsentState
    consent: VoiceConsentResponse | None


class VoiceTaskVariantResponse(BaseModel):
    """What the phone needs to run the task: the instruction and the variant's parameters."""

    id: UUID
    task: VoiceTask
    code: str
    instruction_text: str
    # The category, the letter, or image_key of the picture in the app
    params: dict[str, Any]

    model_config = ConfigDict(from_attributes=True)


class VoiceRecordingResponse(BaseModel):
    id: UUID
    variant: VoiceTaskVariantResponse
    duration_s: float | None
    quality_status: VoiceQualityStatus | None
    # NULL = not uploaded yet
    uploaded_at: datetime | None

    model_config = ConfigDict(from_attributes=True)


class VoiceSessionResponse(BaseModel):
    id: UUID
    status: VoiceSessionStatus
    created_at: datetime
    completed_at: datetime | None
    # One per task, in the order SFT, PFT, CTD
    recordings: list[VoiceRecordingResponse]
