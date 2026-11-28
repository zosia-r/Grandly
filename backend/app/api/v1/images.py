from fastapi import APIRouter, Depends, Response
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import get_image_requester
from app.db.session import get_db
from app.models.senior import Senior
from app.models.standalone_senior import StandaloneSenior
from app.schemas.image import ImageGenerationRequest
from app.services.image_generator import ImageGenerator, get_image_generator
from app.services.image_service import generate_image

router = APIRouter(
    prefix="/images",
    tags=["Images"],
)


@router.post(
    "/generate",
    response_class=Response,
    responses={200: {"content": {"image/png": {}}, "description": "The generated image"}},
)
async def generate_image_endpoint(
    data: ImageGenerationRequest,
    requester: Senior | StandaloneSenior = Depends(get_image_requester),
    db: AsyncSession = Depends(get_db),
    generator: ImageGenerator | None = Depends(get_image_generator),
) -> Response:
    """Generate an image with wishes, returned as the image file. Only a senior's phone,
    paired or standalone (POST /standalone-seniors/).

    Takes several seconds. 422 when the model refuses, 429 when today's limit is used up,
    503 when the model is unavailable. Every call counts toward the limit.
    """
    image = await generate_image(db, requester, data, generator)
    return Response(content=image.data, media_type=image.mime_type)
