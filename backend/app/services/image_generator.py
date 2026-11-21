import logging
from abc import ABC, abstractmethod
from dataclasses import dataclass

import aiohttp
import httpx
from google import genai
from google.genai import errors, types

from app.core.config import settings

logger = logging.getLogger(__name__)

ASPECT_RATIO = "3:4"
TIMEOUT_MS = 90_000


class ImageRefused(Exception):
    """The model answered, but without an image (blocked or refused)."""


class ImageGeneratorUnavailable(Exception):
    """The model could not be reached or returned an error."""


@dataclass(frozen=True)
class GeneratedImage:
    data: bytes
    mime_type: str


class ImageGenerator(ABC):
    @abstractmethod
    async def generate(self, prompt: str) -> GeneratedImage:
        """Raises ImageRefused or ImageGeneratorUnavailable."""


class GeminiImageGenerator(ImageGenerator):
    def __init__(self, api_key: str, model: str) -> None:
        self._api_key = api_key
        self._model = model

    async def generate(self, prompt: str) -> GeneratedImage:
        client = genai.Client(api_key=self._api_key, http_options=types.HttpOptions(timeout=TIMEOUT_MS))
        try:
            async with client.aio as aio:
                response = await aio.models.generate_content(
                    model=self._model,
                    contents=prompt,
                    config=types.GenerateContentConfig(
                        # Without IMAGE the model answers with text only
                        response_modalities=["TEXT", "IMAGE"],
                        image_config=types.ImageConfig(aspect_ratio=ASPECT_RATIO),
                    ),
                )
        except errors.APIError as error:
            logger.error("Gemini returned an error: %s %s", error.code, error.status)
            raise ImageGeneratorUnavailable from error
        except (httpx.HTTPError, aiohttp.ClientError, TimeoutError) as error:
            logger.error("Could not reach Gemini: %s", type(error).__name__)
            raise ImageGeneratorUnavailable from error

        return image_from_response(response)


def image_from_response(response: types.GenerateContentResponse) -> GeneratedImage:
    if not response.candidates:
        block_reason = response.prompt_feedback.block_reason if response.prompt_feedback else None
        logger.warning("Gemini refused the prompt: %s", block_reason)
        raise ImageRefused

    candidate = response.candidates[0]
    parts = candidate.content.parts if candidate.content and candidate.content.parts else []
    images = [
        part.inline_data
        for part in parts
        if not part.thought
        and part.inline_data
        and part.inline_data.data
        and (part.inline_data.mime_type or "").startswith("image/")
    ]
    if not images:
        logger.warning("Gemini returned no image: %s", candidate.finish_reason)
        raise ImageRefused

    return GeneratedImage(data=images[-1].data, mime_type=images[-1].mime_type)


def get_image_generator() -> ImageGenerator | None:
    """None when no key is set."""
    if not settings.GEMINI_API_KEY:
        return None
    return GeminiImageGenerator(settings.GEMINI_API_KEY, settings.GEMINI_IMAGE_MODEL)
