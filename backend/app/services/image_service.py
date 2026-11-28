from datetime import datetime, timezone
from zoneinfo import ZoneInfo

from fastapi import HTTPException, status
from sqlalchemy import func, select
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import settings
from app.models.image_generation import ImageGeneration
from app.models.senior import Senior
from app.models.standalone_senior import StandaloneSenior
from app.schemas.image import ImageGenerationRequest
from app.services.image_generator import (
    GeneratedImage,
    ImageGenerator,
    ImageGeneratorUnavailable,
    ImageRefused,
)
from app.services.image_prompt import build_prompt

# Any number; serializes the standalone seniors' calls so the global limit holds
STANDALONE_LIMIT_LOCK_ID = 7_210_002


async def generate_image(
    db: AsyncSession,
    requester: Senior | StandaloneSenior,
    request: ImageGenerationRequest,
    generator: ImageGenerator | None,
) -> GeneratedImage:
    if generator is None:
        raise _unavailable()

    await _count_generation(db, requester)

    try:
        return await generator.generate(build_prompt(request))
    except ImageRefused:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail="The image could not be generated, try different wishes",
        ) from None
    except ImageGeneratorUnavailable:
        raise _unavailable() from None


async def _count_generation(db: AsyncSession, requester: Senior | StandaloneSenior) -> None:
    """Record the call, or 429 when the requester used up today's limit."""
    standalone = isinstance(requester, StandaloneSenior)
    requester_column = ImageGeneration.standalone_senior_id if standalone else ImageGeneration.senior_id
    daily_limit = settings.IMAGE_STANDALONE_DAILY_LIMIT if standalone else settings.IMAGE_DAILY_LIMIT

    try:
        if standalone:
            await db.execute(select(func.pg_advisory_xact_lock(STANDALONE_LIMIT_LOCK_ID)))
            if await _standalone_used_today(db) >= settings.IMAGE_STANDALONE_GLOBAL_DAILY_LIMIT:
                await db.rollback()
                raise _unavailable()
        else:
            # Locks the senior row, so parallel requests cannot both pass the limit
            await db.execute(select(Senior.id).where(Senior.id == requester.id).with_for_update())

        used = await db.scalar(
            select(func.count())
            .select_from(ImageGeneration)
            .where(
                requester_column == requester.id,
                ImageGeneration.created_at >= _local_midnight(requester.timezone),
            )
        )
        if used >= daily_limit:
            await db.rollback()
            raise HTTPException(
                status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                detail="The daily limit of images is used up, try again tomorrow",
            )

        if standalone:
            db.add(ImageGeneration(standalone_senior_id=requester.id))
        else:
            db.add(ImageGeneration(senior_id=requester.id))
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        raise


async def _standalone_used_today(db: AsyncSession) -> int:
    utc_midnight = datetime.now(timezone.utc).replace(hour=0, minute=0, second=0, microsecond=0)
    return await db.scalar(
        select(func.count())
        .select_from(ImageGeneration)
        .where(
            ImageGeneration.standalone_senior_id.is_not(None),
            ImageGeneration.created_at >= utc_midnight,
        )
    )


def _local_midnight(timezone_name: str) -> datetime:
    now = datetime.now(ZoneInfo(timezone_name))
    return now.replace(hour=0, minute=0, second=0, microsecond=0).astimezone(timezone.utc)


def _unavailable() -> HTTPException:
    return HTTPException(
        status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
        detail="Image generation is unavailable, try again later",
    )
