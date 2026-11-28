from datetime import datetime, timedelta, timezone
from uuid import UUID
from zoneinfo import ZoneInfo

import pytest
from google.genai import types
from sqlalchemy import func, select

from app.core.config import settings
from app.models import ImageGeneration
from app.services.image_generator import (
    ImageGeneratorUnavailable,
    ImageRefused,
    get_image_generator,
    image_from_response,
)
from app.main import app

URL = "/api/v1/images/generate"


@pytest.fixture
async def senior(make_senior, sign_in_senior) -> dict:
    senior = await make_senior()
    sign_in_senior(senior["id"])
    return senior


async def count_generations(db, senior_id: str) -> int:
    return await db.scalar(
        select(func.count()).select_from(ImageGeneration).where(ImageGeneration.senior_id == UUID(senior_id))
    )


async def test_returns_the_image(client, db, senior, image_generator):
    response = await client.post(URL, json={"category": "MORNING", "text": "Miłego dnia, Basiu!"})

    assert response.status_code == 200
    assert response.headers["content-type"] == "image/png"
    assert response.content == image_generator.IMAGE
    assert await count_generations(db, senior["id"]) == 1


async def test_prompt_is_one_polish_description(client, senior, image_generator):
    await client.post(
        URL,
        json={"category": "BIRTHDAY", "text": "Sto lat!", "character": "biały kot", "notes": "z różami"},
    )

    prompt = image_generator.prompts[0]
    assert "akwarel" in prompt
    assert '"Sto lat!"' in prompt
    assert "biały kot" in prompt
    assert "z różami" in prompt
    assert "tort ze świeczkami" in prompt
    assert "pionowym, bez ramki" in prompt
    assert "pocztówk" not in prompt.lower()
    assert "\n" not in prompt


@pytest.mark.parametrize(("language", "caption"), [("pl", "Wesołych Świąt!"), ("en", "Merry Christmas!")])
async def test_default_caption_in_the_language(client, senior, image_generator, language, caption):
    await client.post(URL, json={"category": "CHRISTMAS", "language": language})

    assert f'"{caption}"' in image_generator.prompts[0]


async def test_default_character_of_the_category(client, senior, image_generator):
    await client.post(URL, json={"category": "MORNING"})

    assert "rudy kot" in image_generator.prompts[0]


async def test_other_takes_the_scene_from_notes(client, senior, image_generator):
    response = await client.post(URL, json={"category": "OTHER", "notes": "latarnia morska o zachodzie słońca"})

    assert response.status_code == 200
    assert "latarnia morska o zachodzie słońca" in image_generator.prompts[0]


@pytest.mark.parametrize(
    "payload",
    [
        {"category": "OTHER"},
        {"category": "OTHER", "notes": "   "},
        {"category": "UNKNOWN"},
        {"category": "MORNING", "text": "x" * 61},
        {"category": "MORNING", "notes": "x" * 201},
        {"category": "MORNING", "language": "de"},
        {"category": "MORNING", "style": "photo"},
        {},
    ],
)
async def test_invalid_request(client, db, senior, image_generator, payload):
    response = await client.post(URL, json=payload)

    assert response.status_code == 422
    assert image_generator.prompts == []
    assert await count_generations(db, senior["id"]) == 0


async def test_caregiver_cannot_generate(client, make_caregiver, as_caregiver, image_generator):
    caregiver = await make_caregiver()

    async with as_caregiver(caregiver["id"]):
        response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 403
    assert image_generator.prompts == []


async def test_daily_limit(client, db, senior, image_generator):
    db.add_all(ImageGeneration(senior_id=UUID(senior["id"])) for _ in range(settings.IMAGE_DAILY_LIMIT))
    await db.commit()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 429
    assert image_generator.prompts == []
    assert await count_generations(db, senior["id"]) == settings.IMAGE_DAILY_LIMIT


async def test_limit_counts_from_the_senior_local_midnight(client, db, senior, image_generator):
    local_now = datetime.now(ZoneInfo(senior["timezone"]))
    midnight = local_now.replace(hour=0, minute=0, second=0, microsecond=0).astimezone(timezone.utc)
    db.add_all(
        ImageGeneration(senior_id=UUID(senior["id"]), created_at=midnight - timedelta(minutes=1))
        for _ in range(settings.IMAGE_DAILY_LIMIT)
    )
    await db.commit()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 200


async def test_limit_is_per_senior(client, db, make_senior, senior, image_generator):
    other = await make_senior()
    db.add_all(ImageGeneration(senior_id=UUID(other["id"])) for _ in range(settings.IMAGE_DAILY_LIMIT))
    await db.commit()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 200


async def test_refused_image_is_422_and_counts(client, db, senior, image_generator):
    image_generator.error = ImageRefused()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 422
    assert await count_generations(db, senior["id"]) == 1


async def test_unavailable_generator_is_503_and_counts(client, db, senior, image_generator):
    image_generator.error = ImageGeneratorUnavailable()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 503
    assert await count_generations(db, senior["id"]) == 1


async def test_without_key_is_503_and_not_counted(client, db, senior):
    app.dependency_overrides[get_image_generator] = get_image_generator

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 503
    assert await count_generations(db, senior["id"]) == 0


@pytest.fixture
async def standalone_senior(make_standalone_senior, sign_in_anonymous):
    standalone_senior = await make_standalone_senior(firebase_uid="phone-1")
    sign_in_anonymous(uid="phone-1")
    return standalone_senior


async def count_standalone_generations(db, standalone_senior_id: UUID) -> int:
    return await db.scalar(
        select(func.count())
        .select_from(ImageGeneration)
        .where(ImageGeneration.standalone_senior_id == standalone_senior_id)
    )


async def test_standalone_senior_can_generate(client, db, standalone_senior, image_generator):
    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 200
    assert response.content == image_generator.IMAGE
    assert await count_standalone_generations(db, standalone_senior.id) == 1


async def test_unregistered_anonymous_user_cannot_generate(client, sign_in_anonymous, image_generator):
    sign_in_anonymous()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 403
    assert image_generator.prompts == []


async def test_blocked_standalone_senior_cannot_generate(
    client, make_standalone_senior, sign_in_anonymous, image_generator
):
    await make_standalone_senior(firebase_uid="phone-1", blocked_at=datetime.now(timezone.utc))
    sign_in_anonymous(uid="phone-1")

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 403
    assert image_generator.prompts == []


async def test_standalone_daily_limit(client, db, standalone_senior, image_generator):
    db.add_all(
        ImageGeneration(standalone_senior_id=standalone_senior.id)
        for _ in range(settings.IMAGE_STANDALONE_DAILY_LIMIT)
    )
    await db.commit()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 429
    assert image_generator.prompts == []


async def test_standalone_limit_counts_from_local_midnight(client, db, standalone_senior, image_generator):
    local_now = datetime.now(ZoneInfo(standalone_senior.timezone))
    midnight = local_now.replace(hour=0, minute=0, second=0, microsecond=0).astimezone(timezone.utc)
    db.add_all(
        ImageGeneration(standalone_senior_id=standalone_senior.id, created_at=midnight - timedelta(minutes=1))
        for _ in range(settings.IMAGE_STANDALONE_DAILY_LIMIT)
    )
    await db.commit()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 200


async def test_standalone_global_limit(
    client, db, monkeypatch, make_standalone_senior, standalone_senior, image_generator
):
    monkeypatch.setattr(settings, "IMAGE_STANDALONE_GLOBAL_DAILY_LIMIT", 2)
    others = [await make_standalone_senior() for _ in range(2)]
    db.add_all(ImageGeneration(standalone_senior_id=other.id) for other in others)
    await db.commit()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 503
    assert image_generator.prompts == []
    assert await count_standalone_generations(db, standalone_senior.id) == 0


async def test_paired_seniors_do_not_count_toward_the_global_limit(
    client, db, monkeypatch, make_senior, standalone_senior, image_generator
):
    monkeypatch.setattr(settings, "IMAGE_STANDALONE_GLOBAL_DAILY_LIMIT", 2)
    paired = await make_senior()
    db.add_all(ImageGeneration(senior_id=UUID(paired["id"])) for _ in range(2))
    await db.commit()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 200


async def test_paired_senior_keeps_its_own_limit(client, db, senior, image_generator):
    db.add_all(
        ImageGeneration(senior_id=UUID(senior["id"])) for _ in range(settings.IMAGE_STANDALONE_DAILY_LIMIT)
    )
    await db.commit()

    response = await client.post(URL, json={"category": "MORNING"})

    assert response.status_code == 200


def _response(parts: list[types.Part] | None, finish_reason=types.FinishReason.STOP) -> types.GenerateContentResponse:
    return types.GenerateContentResponse(
        candidates=[types.Candidate(content=types.Content(role="model", parts=parts), finish_reason=finish_reason)]
    )


def test_takes_the_image_part():
    response = _response(
        [
            types.Part(text="Oto obrazek"),
            types.Part(inline_data=types.Blob(data=b"draft", mime_type="image/png"), thought=True),
            types.Part(inline_data=types.Blob(data=b"final", mime_type="image/jpeg")),
        ]
    )

    image = image_from_response(response)

    assert image.data == b"final"
    assert image.mime_type == "image/jpeg"


@pytest.mark.parametrize(
    "response",
    [
        types.GenerateContentResponse(
            candidates=[],
            prompt_feedback=types.GenerateContentResponsePromptFeedback(block_reason=types.BlockedReason.SAFETY),
        ),
        _response([types.Part(text="Nie mogę tego narysować")]),
        _response(None, finish_reason=types.FinishReason.IMAGE_SAFETY),
    ],
)
def test_answer_without_image_is_refused(response):
    with pytest.raises(ImageRefused):
        image_from_response(response)
