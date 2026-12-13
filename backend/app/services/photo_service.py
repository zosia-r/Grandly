"""Profile photos of seniors and caregivers: upload, removal and serving.

Every upload is decoded and encoded again as a small square WebP, so what is stored never
carries the original's metadata (e.g. the GPS position of a phone photo) and is always a
real image of a known size, whatever the client sent.
"""

import io
import logging
from datetime import datetime, timezone

from fastapi import HTTPException, Response, UploadFile, status
from fastapi.concurrency import run_in_threadpool
from PIL import Image, ImageOps
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.services.blob_storage import StorageUnavailable
from app.services.photo_storage import PhotoOwner, get_photo_storage, photo_path

logger = logging.getLogger(__name__)

# The largest avatar in the panel is 80 px; twice that and more for sharp high-DPI screens
PHOTO_SIZE = 256
PHOTO_QUALITY = 85

MAX_PHOTO_BYTES = 10 * 1024 * 1024
# Checked before decoding: a small file can declare a huge image
MAX_PHOTO_PIXELS = 50_000_000
ACCEPTED_FORMATS = ("JPEG", "PNG", "WEBP")


class InvalidPhoto(ValueError):
    """The uploaded file is not an accepted image."""


def process_photo(data: bytes) -> bytes:
    """The photo as a PHOTO_SIZE square WebP: upright, cropped to the centre, without metadata."""
    try:
        image = Image.open(io.BytesIO(data), formats=ACCEPTED_FORMATS)
        if image.width * image.height > MAX_PHOTO_PIXELS:
            raise InvalidPhoto(f"The photo can have at most {MAX_PHOTO_PIXELS // 1_000_000} megapixels")

        # JPEG only: decodes at a reduced scale, still at least PHOTO_SIZE on each side
        image.draft("RGB", (PHOTO_SIZE, PHOTO_SIZE))
        image = ImageOps.exif_transpose(image)

        has_alpha = image.mode in ("RGBA", "LA", "PA") or "transparency" in image.info
        image = image.convert("RGBA" if has_alpha else "RGB")
        image = ImageOps.fit(image, (PHOTO_SIZE, PHOTO_SIZE), Image.Resampling.LANCZOS)

        out = io.BytesIO()
        image.save(out, "WEBP", quality=PHOTO_QUALITY)
        return out.getvalue()
    except InvalidPhoto:
        raise
    except (Image.DecompressionBombError, OSError, ValueError, SyntaxError, EOFError):
        raise InvalidPhoto("The photo must be a JPEG, PNG or WebP image") from None


async def _read_upload(upload: UploadFile) -> bytes:
    data = await upload.read(MAX_PHOTO_BYTES + 1)
    if len(data) > MAX_PHOTO_BYTES:
        raise InvalidPhoto(f"The photo can be at most {MAX_PHOTO_BYTES // (1024 * 1024)} MB")
    return data


async def set_photo(
    db: AsyncSession,
    kind: PhotoOwner,
    owner: Senior | Caregiver,
    upload: UploadFile,
) -> None:
    """Store a new photo of the senior or caregiver, replacing the previous one."""
    try:
        data = await run_in_threadpool(process_photo, await _read_upload(upload))
    except InvalidPhoto as error:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail=str(error),
        ) from None

    # The file first: if the storage is down, nothing changes and the client can try again
    try:
        await get_photo_storage().save(photo_path(kind, owner.id), data)
    except StorageUnavailable:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="The photo could not be stored, try again later",
        ) from None

    try:
        owner.photo_updated_at = datetime.now(timezone.utc)
        await db.commit()
        await db.refresh(owner)
    except SQLAlchemyError:
        await db.rollback()
        raise


async def remove_photo(db: AsyncSession, kind: PhotoOwner, owner: Senior | Caregiver) -> None:
    """Remove the photo; nothing to do when there is none."""
    if owner.photo_updated_at is None:
        return

    try:
        owner.photo_updated_at = None
        await db.commit()
        await db.refresh(owner)
    except SQLAlchemyError:
        await db.rollback()
        raise

    # After the commit, so a failure leaves only a file nothing refers to
    await get_photo_storage().delete(photo_path(kind, owner.id))


async def photo_response(
    kind: PhotoOwner,
    owner: Senior | Caregiver,
    if_none_match: str | None,
) -> Response:
    """The photo as image/webp, or 304 when the client's cached copy is still the current one."""
    if owner.photo_updated_at is None:
        raise _photo_not_found()

    # The photo changes only with photo_updated_at, so a cached copy is checked without the storage
    headers = {
        "ETag": f'"{owner.photo_updated_at.astimezone(timezone.utc):%Y%m%dT%H%M%S%f}"',
        # Only the browser may keep it, and it asks every time, so a revoked access shows at once
        "Cache-Control": "private, no-cache",
    }
    if if_none_match and headers["ETag"] in (tag.strip() for tag in if_none_match.split(",")):
        return Response(status_code=status.HTTP_304_NOT_MODIFIED, headers=headers)

    try:
        data = await get_photo_storage().load(photo_path(kind, owner.id))
    except StorageUnavailable:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="The photo is unavailable, try again later",
        ) from None

    if data is None:
        logger.error("Profile photo of %s %s is missing in the storage", kind.value, owner.id)
        raise _photo_not_found()

    return Response(content=data, media_type="image/webp", headers=headers)


def _photo_not_found() -> HTTPException:
    return HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Photo not found")
