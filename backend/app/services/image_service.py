from datetime import datetime, timezone
from zoneinfo import ZoneInfo

from fastapi import HTTPException, status
from sqlalchemy import func, select
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import settings
from app.models.image_generation import ImageGeneration
from app.models.senior import Senior
from app.schemas.image import ImageGenerationRequest
from app.services.image_generator import (
    GeneratedImage,
    ImageGenerator,
    ImageGeneratorUnavailable,
    ImageRefused,
)
from app.services.image_prompt import build_prompt


async def generate_image(
    db: AsyncSession,
    senior: Senior,
    request: ImageGenerationRequest,
    generator: ImageGenerator | None,
) -> GeneratedImage:
    if generator is None:
        raise _unavailable()

    await _count_generation(db, senior)

    try:
        return await generator.generate(build_prompt(request))
    except ImageRefused:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail="The image could not be generated, try different wishes",
        ) from None
    except ImageGeneratorUnavailable:
        raise _unavailable() from None


async def _count_generation(db: AsyncSession, senior: Senior) -> None:
    """Record the call, or 429 when the senior used up today's limit."""
    try:
        # Locks the senior row, so parallel requests cannot both pass the limit
        await db.execute(select(Senior.id).where(Senior.id == senior.id).with_for_update())

        used = await db.scalar(
            select(func.count())
            .select_from(ImageGeneration)
            .where(
                ImageGeneration.senior_id == senior.id,
                ImageGeneration.created_at >= _local_midnight(senior.timezone),
            )
        )
        if used >= settings.IMAGE_DAILY_LIMIT:
            await db.rollback()
            raise HTTPException(
                status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                detail="The daily limit of images is used up, try again tomorrow",
            )

        db.add(ImageGeneration(senior_id=senior.id))
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        raise


def _local_midnight(timezone_name: str) -> datetime:
    now = datetime.now(ZoneInfo(timezone_name))
    return now.replace(hour=0, minute=0, second=0, microsecond=0).astimezone(timezone.utc)


def _unavailable() -> HTTPException:
    return HTTPException(
        status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
        detail="Image generation is unavailable, try again later",
    )
