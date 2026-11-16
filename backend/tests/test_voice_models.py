from datetime import datetime, timezone
from uuid import UUID

import pytest
from sqlalchemy.exc import IntegrityError

from app.models import VoiceRecording, VoiceScore, VoiceSession, VoiceTaskVariant
from app.models.voice import VoiceSessionStatus, VoiceTask


@pytest.fixture
async def senior_id(make_senior) -> UUID:
    return UUID((await make_senior())["id"])


async def add_session(db, senior_id: UUID, status: VoiceSessionStatus) -> VoiceSession:
    session = VoiceSession(senior_id=senior_id, status=status)
    db.add(session)
    await db.commit()
    return session


@pytest.mark.parametrize("status", [VoiceSessionStatus.CREATED, VoiceSessionStatus.UPLOADING])
async def test_senior_has_one_open_session(db, senior_id, status):
    await add_session(db, senior_id, VoiceSessionStatus.CREATED)

    with pytest.raises(IntegrityError):
        await add_session(db, senior_id, status)


async def test_new_session_after_the_open_one_is_closed(db, senior_id, make_senior):
    for status in (VoiceSessionStatus.DONE, VoiceSessionStatus.EXPIRED, VoiceSessionStatus.QUEUED):
        await add_session(db, senior_id, status)
    await add_session(db, senior_id, VoiceSessionStatus.CREATED)
    # Other seniors are independent
    await add_session(db, UUID((await make_senior())["id"]), VoiceSessionStatus.CREATED)


async def test_session_has_one_score(db, senior_id):
    session_id = (await add_session(db, senior_id, VoiceSessionStatus.DONE)).id
    db.add(VoiceScore(session_id=session_id, model_version="1", probability=0.2, task_probabilities={}))
    await db.commit()

    db.add(VoiceScore(session_id=session_id, model_version="1", probability=0.3, task_probabilities={}))
    with pytest.raises(IntegrityError):
        await db.commit()


async def test_used_variant_cannot_be_deleted(db, senior_id):
    variant = VoiceTaskVariant(
        task=VoiceTask.SFT, position=1, code="SFT_ANIMALS", instruction_text="Zwierzęta", params={}
    )
    session = VoiceSession(senior_id=senior_id, status=VoiceSessionStatus.DONE)
    db.add(VoiceRecording(session=session, variant=variant, uploaded_at=datetime.now(timezone.utc)))
    await db.commit()

    await db.delete(variant)
    with pytest.raises(IntegrityError):
        await db.commit()
