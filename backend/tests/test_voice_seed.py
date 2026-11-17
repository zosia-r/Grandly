"""The seed of voice.task_variants from migration 8bbd0e34090c (the tests build tables with
create_all, so the migration itself does not run here: its rows are checked and inserted directly).
"""

import importlib.util
from collections import Counter
from datetime import datetime, timedelta, timezone
from pathlib import Path
from uuid import UUID

import pytest
from sqlalchemy import insert

from app.models import VoiceConsent, VoiceTaskVariant
from app.models.voice import VoiceTask
from app.schemas.voice import validate_variant_params

MIGRATION = Path(__file__).resolve().parents[1] / "alembic" / "versions" / "8bbd0e34090c_seed_voice_task_variants.py"


def _load_migration():
    spec = importlib.util.spec_from_file_location("seed_voice_task_variants", MIGRATION)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


ROWS = _load_migration()._rows()


def test_five_variants_per_task():
    assert Counter(row["task"] for row in ROWS) == {"SFT": 5, "PFT": 5, "CTD": 5}
    for task in VoiceTask:
        assert sorted(row["position"] for row in ROWS if row["task"] == task.value) == [1, 2, 3, 4, 5]


def test_codes_are_unique_and_start_with_the_task():
    codes = [row["code"] for row in ROWS]
    assert len(set(codes)) == len(codes)
    assert all(row["code"].startswith(f"{row['task']}_") for row in ROWS)


@pytest.mark.parametrize("row", ROWS, ids=lambda row: row["code"])
def test_params_match_the_task(row):
    validate_variant_params(VoiceTask(row["task"]), row["params"])
    assert row["instruction_text"].strip()


def test_variant_one_is_the_polish_screening_standard():
    first = {row["task"]: row["code"] for row in ROWS if row["position"] == 1}
    assert first == {"SFT": "SFT_ANIMALS", "PFT": "PFT_K", "CTD": "CTD_COOKIE_THEFT"}


def test_lexicons_are_lower_case_lemmas():
    for row in ROWS:
        if row["task"] == "SFT":
            lexicon = row["params"]["lexicon"]
            assert lexicon == sorted(set(lexicon))
            assert all(word == word.lower().strip() and word for word in lexicon)


async def test_seeded_variants_start_a_session(client, db, make_senior, sign_in_senior):
    await db.execute(insert(VoiceTaskVariant), ROWS)
    senior = await make_senior()
    sign_in_senior(senior["id"])
    db.add(
        VoiceConsent(
            senior_id=UUID(senior["id"]),
            consent_text_version="1",
            expires_at=datetime.now(timezone.utc) + timedelta(days=30),
        )
    )
    await db.commit()

    response = await client.post("/api/v1/voice/sessions")

    assert response.status_code == 201, response.text
    variants = [recording["variant"] for recording in response.json()["recordings"]]
    assert [variant["code"] for variant in variants] == ["SFT_ANIMALS", "PFT_K", "CTD_COOKIE_THEFT"]
    assert variants[0]["params"] == {"category": "zwierzęta", "time_limit_s": 60}
