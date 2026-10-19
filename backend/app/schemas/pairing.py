from datetime import datetime
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, field_validator


class PairingCodeResponse(BaseModel):
    """One-time code for the senior's phone, shown to the caregiver as a QR code."""

    code: str
    expires_at: datetime


class PairingClaim(BaseModel):
    """The code the senior's phone read from the QR code (or that was typed in)."""

    code: str = Field(min_length=1, max_length=32)

    model_config = ConfigDict(extra="forbid")

    @field_validator("code")
    @classmethod
    def normalize_code(cls, value: str) -> str:
        # A typed-in code may come in lower case, with spaces or a dash ("k7mp-q2xa")
        return "".join(value.split()).replace("-", "").upper()


class PairingClaimResponse(BaseModel):
    """Firebase custom token; the phone signs in with signInWithCustomToken."""

    custom_token: str
    senior_id: UUID
