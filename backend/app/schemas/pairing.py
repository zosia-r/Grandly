from datetime import datetime

from pydantic import BaseModel


class PairingCodeResponse(BaseModel):
    """One-time code for the senior's phone, shown to the caregiver as a QR code."""

    code: str
    expires_at: datetime
