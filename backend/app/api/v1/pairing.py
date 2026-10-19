from fastapi import APIRouter, Depends, Response
from sqlalchemy.ext.asyncio import AsyncSession

from app.db.session import get_db
from app.schemas.pairing import PairingClaim, PairingClaimResponse
from app.services.pairing_service import claim_pairing_code

router = APIRouter(
    prefix="/pairing",
    tags=["Pairing"],
)

# TODO: implement rate limit to prevent brute force attacks
@router.post("/claim", response_model=PairingClaimResponse)
async def claim_pairing_code_endpoint(
    data: PairingClaim,
    response: Response,
    db: AsyncSession = Depends(get_db),
) -> PairingClaimResponse:
    """Exchange a pairing code from POST /seniors/{id}/pairing-code for a Firebase custom token.

    Called by the senior's phone before it is signed in, so there is no bearer token: the
    one-time code is the proof. The phone signs in with signInWithCustomToken; the phone
    paired before is signed out.
    """
    custom_token, senior_id = await claim_pairing_code(db, data.code)

    # The token signs in as the senior, so it must not be cached
    response.headers["Cache-Control"] = "no-store"

    return PairingClaimResponse(custom_token=custom_token, senior_id=senior_id)
