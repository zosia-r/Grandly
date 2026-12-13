"""The voice history seeded by app.db.seed_voice, read back through the caregiver's report."""

import json
from pathlib import Path
from uuid import UUID

from sqlalchemy import insert, select

from app.db.seed_voice import DEFAULT_WEEKS, MIN_WEEKS, PROFILES, seed_voice
from app.models import Caregiver, Senior, VoiceRecording, VoiceSession, VoiceTaskVariant
from app.models.voice import VoiceSessionStatus

# The task variants the migration 8bbd0e34090c inserts (the tests build the tables with create_all)
VARIANTS = Path(__file__).resolve().parents[1] / "alembic" / "data" / "8bbd0e34090c_voice_task_variants.json"
ROWS = json.loads(VARIANTS.read_text(encoding="utf-8"))


def url(senior_id: UUID) -> str:
    return f"/api/v1/seniors/{senior_id}/voice/report"


async def _seed(db, make_caregiver, weeks: int) -> tuple[dict, dict[str, Senior]]:
    await db.execute(insert(VoiceTaskVariant), ROWS)
    caregiver = await make_caregiver()
    summary = await seed_voice(db, await db.get(Caregiver, UUID(caregiver["id"])), weeks)
    assert summary.seniors == len(PROFILES)
    seniors = {s.last_name: s for s in await db.scalars(select(Senior))}
    return caregiver, seniors


async def test_seeded_sessions_look_processed(db, make_caregiver):
    await _seed(db, make_caregiver, DEFAULT_WEEKS)

    # Nothing for the voice-worker to pick up, and no audio to look for in the storage
    assert set(await db.scalars(select(VoiceSession.status))) == {VoiceSessionStatus.DONE}
    assert await db.scalar(select(VoiceRecording).where(VoiceRecording.storage_path.is_not(None))) is None


async def test_report_of_the_steady_and_the_declining_senior(client, db, make_caregiver, as_caregiver):
    for weeks in (DEFAULT_WEEKS, MIN_WEEKS):
        caregiver, seniors = await _seed(db, make_caregiver, weeks)

        async with as_caregiver(caregiver["id"]):
            steady = (await client.get(url(seniors["Wiśniewska"].id))).json()
            declining = (await client.get(url(seniors["Zieliński"].id))).json()

        for report in (steady, declining):
            assert report["consent"] == "ACTIVE"
            assert len(report["sessions"]) >= weeks - 1
            assert all(tile["sessions_to_calibrate"] == 0 for tile in report["summary"])

        assert {tile["state"] for tile in steady["summary"]} == {"USUAL"}
        lower = {tile["key"] for tile in declining["summary"] if tile["state"] == "LOWER"}
        assert "OVERALL.index" in lower and len(lower) >= 2, lower

        await db.execute(Senior.__table__.delete())
        await db.execute(VoiceTaskVariant.__table__.delete())
        await db.commit()
