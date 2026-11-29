"""The voice results added to a caregiver's seniors by app.db.seed_voice_demo."""

from datetime import date, datetime, timezone
from uuid import UUID

from sqlalchemy import insert, select

from app.db.seed_voice_demo import seed_voice_demo
from app.models import Caregiver, Senior, VoiceTaskVariant
from app.services.voice_report import get_voice_report
from tests.test_voice_seed import ROWS

NOW = datetime(2026, 11, 20, 12, 0, tzinfo=timezone.utc)


async def test_each_senior_shows_a_different_state(db, make_caregiver, make_senior):
    await db.execute(insert(VoiceTaskVariant), ROWS)
    await db.commit()
    caregiver_row = await make_caregiver()
    for last_name in ("Adamska", "Bąk", "Celińska"):
        await make_senior(caregiver_row["id"], last_name=last_name)
    caregiver = await db.get(Caregiver, UUID(caregiver_row["id"]))

    summary = await seed_voice_demo(db, caregiver, now=NOW)

    assert summary.seniors == 3
    reports = {}
    for senior in await db.scalars(select(Senior).where(Senior.caregiver_id == caregiver.id)):
        report = await get_voice_report(db, senior.id, caregiver, None, None)
        reports[senior.last_name] = report

    lower = reports["Adamska"]
    assert lower.consent == "ACTIVE"
    states = {item.key: item.state for item in lower.summary}
    assert states["OVERALL.index"] == "LOWER"
    assert states["SFT.correct_words"] == "LOWER"
    assert states["CTD.info_units"] == "LOWER"
    assert states["PFT.correct_words"] == "USUAL"
    assert any(session.status == "FAILED" for session in lower.sessions)

    usual = reports["Bąk"]
    assert {item.state for item in usual.summary} == {"USUAL"}
    assert any(task.quality_status == "BAD" for session in usual.sessions for task in session.tasks)

    calibrating = reports["Celińska"]
    assert len(calibrating.sessions) == 3
    assert {item.state for item in calibrating.summary} == {"CALIBRATING"}

    # Every session is in the past, the newest one two days ago
    newest = max(session.completed_at for report in reports.values() for session in report.sessions)
    assert newest.date() == date(2026, 11, 18)
