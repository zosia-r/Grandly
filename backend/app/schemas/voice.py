import enum
from datetime import datetime
from typing import Any, Self
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, ValidationInfo, field_validator, model_validator

from app.models.voice import VoiceQualityStatus, VoiceSessionStatus, VoiceTask
from app.services.voice_norm import NormState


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


# ------------------------------------------------------------
# Task variant parameters (voice.task_variants.params), see ml/reports/cognitive_tasks.md.
# The full shape is for the seed and the voice-worker; the phone gets only its subset.
# ------------------------------------------------------------

_STRICT = ConfigDict(extra="forbid")


class SftParams(BaseModel):
    """Semantic fluency: name as many words of a category as possible."""

    # Stable code of the category, the suffix of the variant's code, e.g. ANIMALS
    category_code: str = Field(pattern=r"^[A-Z_]+$")
    # Shown on the phone, e.g. "zwierzęta"
    category: str = Field(min_length=1)
    time_limit_s: int = Field(gt=0)
    # Expected correct words relative to variant 1, from the literature
    relative_yield: float = Field(gt=0)
    # Lemmas that count as correct answers (lower case, Polish characters)
    lexicon: list[str] = Field(min_length=1)

    model_config = _STRICT


class PftParams(BaseModel):
    """Phonemic fluency: name as many words starting with a letter as possible."""

    letter: str = Field(pattern=r"^[a-ząćęłńóśźż]$")
    time_limit_s: int = Field(gt=0)
    # Expected correct words relative to variant 1, from the literature
    relative_yield: float = Field(gt=0)

    model_config = _STRICT


class CtdParams(BaseModel):
    """Picture description: tell everything about the picture."""

    # Name of the picture in the app's resources (Android resource name)
    image_key: str = Field(pattern=r"^[a-z0-9_]+$")
    # The phone does not let the senior finish earlier, and stops the recording after max_s
    min_s: int = Field(gt=0)
    max_s: int = Field(gt=0)
    # Information unit -> lemmas that express it
    info_units: dict[str, list[str]] = Field(min_length=1)
    # Model description of the picture, for the informativeness feature
    reference: str = Field(min_length=1)

    model_config = _STRICT

    @model_validator(mode="after")
    def _check(self) -> Self:
        if self.min_s >= self.max_s:
            raise ValueError("min_s must be smaller than max_s")
        if any(not lemmas for lemmas in self.info_units.values()):
            raise ValueError("every information unit needs at least one lemma")
        return self


PARAMS_BY_TASK: dict[VoiceTask, type[BaseModel]] = {
    VoiceTask.SFT: SftParams,
    VoiceTask.PFT: PftParams,
    VoiceTask.CTD: CtdParams,
}


def validate_variant_params(task: VoiceTask, params: dict[str, Any]) -> BaseModel:
    """Validates a variant's params against the shape of its task; raises ValidationError."""
    return PARAMS_BY_TASK[task].model_validate(params)


# Only what the phone needs; other fields of params are left out
class SftPhoneParams(BaseModel):
    category: str
    time_limit_s: int


class PftPhoneParams(BaseModel):
    letter: str
    time_limit_s: int


class CtdPhoneParams(BaseModel):
    image_key: str
    min_s: int
    max_s: int


_PHONE_PARAMS_BY_TASK: dict[VoiceTask, type[BaseModel]] = {
    VoiceTask.SFT: SftPhoneParams,
    VoiceTask.PFT: PftPhoneParams,
    VoiceTask.CTD: CtdPhoneParams,
}


class VoiceTaskVariantResponse(BaseModel):
    """What the phone needs to run the task: the instruction and its part of the variant's parameters."""

    id: UUID
    task: VoiceTask
    code: str
    instruction_text: str
    # The category, the letter, or image_key of the picture, with the time limits.
    # Not the lexicon or the information units: those are only for the voice-worker
    params: SftPhoneParams | PftPhoneParams | CtdPhoneParams

    model_config = ConfigDict(from_attributes=True)

    @field_validator("params", mode="before")
    @classmethod
    def _phone_subset(cls, params: Any, info: ValidationInfo) -> Any:
        # task is declared (and validated) before params
        task = info.data.get("task")
        if task is None or not isinstance(params, dict):
            return params
        return _PHONE_PARAMS_BY_TASK[task].model_validate(params)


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


# ------------------------------------------------------------
# Caregiver's report (see ml/reports/caregiver_indicators.md)
# ------------------------------------------------------------

class VoiceMetricValue(BaseModel):
    """One indicator in one session, in what the caregiver sees for that variant."""

    # E.g. SFT.correct_words; OVERALL.index for the overall fitness index
    key: str
    # Correct words, named information units, part of the description that is speech (0-1),
    # or the overall fitness index (0-100)
    value: float
    # The most the value can be: 100 for the overall index, the picture's information units,
    # 1 for the part that is speech; None for the correct words
    max: float | None = None
    # The senior's norm at this session; the band is None while calibrating
    state: NormState
    usual: float | None = None
    low: float | None = None
    high: float | None = None


class VoiceReportTask(BaseModel):
    task: VoiceTask
    # E.g. PFT_L; the label of the variant is translated by the client
    variant_code: str
    # None while the session is being processed. BAD: too short, too quiet or too little speech,
    # no indicators
    quality_status: VoiceQualityStatus | None
    # Only the indicators with a value; empty for a BAD recording or before processing
    metrics: list[VoiceMetricValue]


class VoiceReportSession(BaseModel):
    id: UUID
    # QUEUED / PROCESSING: results in a few minutes; FAILED: could not be processed
    status: VoiceSessionStatus
    completed_at: datetime
    # The main indicator; None without the model's result for the session
    overall: VoiceMetricValue | None
    # The uploaded tasks only, in the order SFT, PFT, CTD
    tasks: list[VoiceReportTask]


class VoiceMetricSummary(BaseModel):
    """Where an indicator is now, from the senior's newest valid value."""

    key: str
    # None for the overall fitness index, which uses all the session's tasks
    task: VoiceTask | None
    state: NormState
    # Valid values still needed before the indicator is judged
    sessions_to_calibrate: int


class VoiceReportResponse(BaseModel):
    consent: VoiceConsentState
    # The main indicator first, then the tasks' ones
    summary: list[VoiceMetricSummary]
    # Oldest first
    sessions: list[VoiceReportSession]
