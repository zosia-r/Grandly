"""The caregiver's report of the voice exercise: GET /seniors/{senior_id}/voice/report."""

from datetime import datetime, timedelta, timezone
from uuid import UUID

import pytest

from app.models import VoiceFeatures, VoiceRecording, VoiceScore, VoiceSession, VoiceTaskVariant
from app.models.voice import VoiceQualityStatus, VoiceSessionStatus, VoiceTask
from app.services.voice_norm import CALIBRATION_SESSIONS

START = datetime(2026, 9, 1, 10, 0, tzinfo=timezone.utc)

CTD_PARAMS = {
    "image_key": "ctd_picnic",
    "min_s": 15,
    "max_s": 180,
    "info_units": {f"unit_{i}": [f"word_{i}"] for i in range(20)},
    "reference": "Rodzina na pikniku.",
}


def url(senior_id: str) -> str:
    return f"/api/v1/seniors/{senior_id}/voice/report"


@pytest.fixture
async def caregiver(make_caregiver, as_caregiver):
    caregiver = await make_caregiver()
    async with as_caregiver(caregiver["id"]):
        yield caregiver


@pytest.fixture
async def senior(make_senior, caregiver) -> dict:
    return await make_senior(caregiver["id"])


@pytest.fixture
async def variants(db) -> dict[str, VoiceTaskVariant]:
    rows = [
        (VoiceTask.SFT, 1, "SFT_ANIMALS", {"category": "zwierzęta", "time_limit_s": 60, "relative_yield": 1.0}),
        (VoiceTask.PFT, 1, "PFT_K", {"letter": "k", "time_limit_s": 60, "relative_yield": 1.0}),
        (VoiceTask.PFT, 2, "PFT_L", {"letter": "l", "time_limit_s": 60, "relative_yield": 0.8}),
        (VoiceTask.CTD, 1, "CTD_PICNIC", CTD_PARAMS),
    ]
    created = {
        code: VoiceTaskVariant(task=task, position=position, code=code, instruction_text=code, params=params)
        for task, position, code, params in rows
    }
    db.add_all(created.values())
    await db.commit()
    return created


@pytest.fixture
def add_session(db, senior, variants):
    """A closed session of the senior, week after week, with the given recordings.

    Each recording: (variant code, features or None, quality). probability None: no score.
    """
    week = 0

    async def _add(
        recordings: list[tuple[str, dict | None, VoiceQualityStatus | None]],
        probability: float | None = None,
        status: VoiceSessionStatus = VoiceSessionStatus.DONE,
        senior_id: str | None = None,
        pipeline_version: str = "pl-1.0.0-int16",
    ) -> VoiceSession:
        nonlocal week
        completed_at = START + timedelta(weeks=week)
        week += 1
        session = VoiceSession(
            senior_id=UUID(senior_id or senior["id"]), status=status, completed_at=completed_at
        )
        db.add(session)
        added = []
        for code, features, quality in recordings:
            recording = VoiceRecording(
                session=session,
                variant=variants[code],
                uploaded_at=completed_at - timedelta(minutes=5),
                quality_status=quality,
            )
            db.add(recording)
            added.append((recording, features))
        await db.flush()
        for recording, features in added:
            if features is not None:
                db.add(
                    VoiceFeatures(recording_id=recording.id, pipeline_version=pipeline_version, features=features)
                )
        if probability is not None:
            db.add(VoiceScore(session_id=session.id, model_version="1", probability=probability, task_probabilities={}))
        await db.commit()
        return session

    return _add


OK = VoiceQualityStatus.OK


def pft(n_correct: int, code: str = "PFT_K", quality=OK):
    return (code, {"t1_n_correct": n_correct}, quality)


def full(pft_quality=OK) -> list[tuple]:
    """All 3 tasks: the overall index counts only for such a session."""
    return [
        ("SFT_ANIMALS", {"t1_n_correct": 18}, OK),
        pft(12, quality=pft_quality),
        ("CTD_PICNIC", {"t1_n_info_units": 14, "a2_silence_ratio": 0.25}, OK),
    ]


def by_key(metrics: list[dict]) -> dict[str, dict]:
    return {metric["key"]: metric for metric in metrics}


# ============================================================
# ACCESS
# ============================================================

async def test_someone_elses_senior_is_404(client, caregiver, make_senior):
    other = await make_senior()

    response = await client.get(url(other["id"]))

    assert response.status_code == 404


async def test_to_before_from_is_422(client, senior):
    response = await client.get(url(senior["id"]), params={"from": "2026-10-02", "to": "2026-10-01"})

    assert response.status_code == 422


# ============================================================
# REPORT
# ============================================================

async def test_without_sessions(client, senior):
    response = await client.get(url(senior["id"]))

    assert response.status_code == 200, response.text
    report = response.json()
    assert report["consent"] == "NONE"
    assert report["sessions"] == []
    assert [item["key"] for item in report["summary"]] == [
        "OVERALL.index",
        "SFT.correct_words",
        "PFT.correct_words",
        "CTD.info_units",
        "CTD.speech_share",
    ]
    assert all(item["state"] == "CALIBRATING" for item in report["summary"])
    assert all(item["sessions_to_calibrate"] == CALIBRATION_SESSIONS for item in report["summary"])


async def test_overall_index_with_its_norm(client, senior, add_session):
    for probability in [0.2, 0.22, 0.18, 0.2, 0.21, 0.2]:
        await add_session(full(), probability=probability)

    report = (await client.get(url(senior["id"]))).json()

    sessions = report["sessions"]
    assert [s["overall"]["state"] for s in sessions] == ["CALIBRATING"] * CALIBRATION_SESSIONS + ["USUAL"]
    first, last = sessions[0]["overall"], sessions[-1]["overall"]
    assert (first["value"], first["max"], first["usual"]) == (80, 100, None)
    assert last["low"] < last["usual"] == 80 < last["high"] <= 100
    assert by_key(report["summary"])["OVERALL.index"] == {
        "key": "OVERALL.index",
        "task": None,
        "state": "USUAL",
        "sessions_to_calibrate": 0,
    }


async def test_the_probability_is_never_returned(client, senior, add_session):
    await add_session(full(), probability=0.37)

    response = await client.get(url(senior["id"]))

    assert "probab" not in response.text
    assert response.json()["sessions"][0]["overall"]["value"] == 63


async def test_session_without_a_task_has_no_overall(client, senior, add_session):
    for _ in range(CALIBRATION_SESSIONS - 1):
        await add_session(full(), probability=0.2)
    # The model fills the missing tasks in with the training medians
    await add_session([pft(12)], probability=0.5)

    report = (await client.get(url(senior["id"]))).json()

    assert report["sessions"][-1]["overall"] is None
    assert report["sessions"][-1]["tasks"][0]["metrics"] != []
    assert by_key(report["summary"])["OVERALL.index"]["sessions_to_calibrate"] == 1


async def test_correct_words_raw_with_the_band_of_the_variant(client, senior, add_session):
    # On L (relative_yield 0.8) 8 words are as good as 10 on K
    for n_correct, code in [(10, "PFT_K"), (8, "PFT_L")] * 3:
        await add_session([pft(n_correct, code)])

    report = (await client.get(url(senior["id"]))).json()

    last = report["sessions"][-1]
    assert last["tasks"][0]["variant_code"] == "PFT_L"
    metric = last["tasks"][0]["metrics"][0]
    assert (metric["key"], metric["value"], metric["max"]) == ("PFT.correct_words", 8, None)
    # The usual level (10 on K) shown for L
    assert metric["usual"] == 8
    assert metric["state"] == "USUAL"


async def test_picture_indicators(client, senior, add_session):
    await add_session([("CTD_PICNIC", {"t1_n_info_units": 14, "a2_silence_ratio": 0.25}, OK)])

    task = (await client.get(url(senior["id"]))).json()["sessions"][0]["tasks"][0]

    metrics = by_key(task["metrics"])
    assert (metrics["CTD.info_units"]["value"], metrics["CTD.info_units"]["max"]) == (14, 20)
    assert (metrics["CTD.speech_share"]["value"], metrics["CTD.speech_share"]["max"]) == (0.75, 1)


async def test_bad_recording_has_no_indicators_and_no_overall(client, senior, add_session):
    await add_session(full(pft_quality=VoiceQualityStatus.BAD), probability=0.2)

    session = (await client.get(url(senior["id"]))).json()["sessions"][0]

    assert session["overall"] is None
    pft_task = session["tasks"][1]
    assert (pft_task["task"], pft_task["quality_status"], pft_task["metrics"]) == ("PFT", "BAD", [])
    # The other tasks keep their indicators
    assert session["tasks"][0]["metrics"] != []


async def test_bad_recordings_are_left_out_of_the_norm(client, senior, add_session):
    for _ in range(CALIBRATION_SESSIONS - 1):
        await add_session([pft(12)])
    await add_session([pft(1, quality=VoiceQualityStatus.BAD)])

    report = (await client.get(url(senior["id"]))).json()

    assert by_key(report["summary"])["PFT.correct_words"]["sessions_to_calibrate"] == 1


async def test_undefined_feature_has_no_indicator(client, senior, add_session):
    await add_session([("CTD_PICNIC", {"t1_n_info_units": 14, "a2_silence_ratio": None}, OK)])

    task = (await client.get(url(senior["id"]))).json()["sessions"][0]["tasks"][0]

    assert [metric["key"] for metric in task["metrics"]] == ["CTD.info_units"]


async def test_sessions_in_processing_and_failed_are_listed(client, senior, add_session):
    await add_session([pft(12)], status=VoiceSessionStatus.FAILED)
    # The phone's own check is there from the upload; no features yet
    await add_session([("PFT_K", None, OK)], status=VoiceSessionStatus.QUEUED)

    sessions = (await client.get(url(senior["id"]))).json()["sessions"]

    assert [s["status"] for s in sessions] == ["FAILED", "QUEUED"]
    assert sessions[1]["overall"] is None
    assert sessions[1]["tasks"] == [
        {"task": "PFT", "variant_code": "PFT_K", "quality_status": "OK", "metrics": []}
    ]


async def test_open_sessions_are_not_listed(client, db, senior, add_session):
    session = await add_session([pft(12)], status=VoiceSessionStatus.UPLOADING)
    session.completed_at = None
    await db.commit()

    assert (await client.get(url(senior["id"]))).json()["sessions"] == []


async def test_not_uploaded_tasks_are_left_out(client, db, senior, add_session):
    session = await add_session([pft(12), ("CTD_PICNIC", None, None)])
    ctd = next(r for r in session.recordings if r.variant.code == "CTD_PICNIC")
    ctd.uploaded_at = None
    await db.commit()

    tasks = (await client.get(url(senior["id"]))).json()["sessions"][0]["tasks"]

    assert [task["task"] for task in tasks] == ["PFT"]


async def test_period_filters_the_sessions_not_the_norm(client, senior, add_session):
    for _ in range(CALIBRATION_SESSIONS + 1):
        await add_session([pft(12)])
    last_day = (START + timedelta(weeks=CALIBRATION_SESSIONS)).date()

    report = (await client.get(url(senior["id"]), params={"from": last_day.isoformat()})).json()

    assert len(report["sessions"]) == 1
    assert report["sessions"][0]["tasks"][0]["metrics"][0]["state"] == "USUAL"


async def test_a_new_pipeline_version_calibrates_again(client, senior, add_session):
    for _ in range(CALIBRATION_SESSIONS + 1):
        await add_session(full(), probability=0.2, pipeline_version="pl-1.0.0-int16")
    # e.g. the worker moved to a machine where Whisper runs int8: values not comparable
    await add_session(full(), probability=0.5, pipeline_version="pl-1.0.0-int8")

    report = (await client.get(url(senior["id"]))).json()

    before, after = report["sessions"][-2], report["sessions"][-1]
    # The earlier sessions keep the norm of their own version
    assert before["overall"]["state"] == "USUAL"
    assert by_key(before["tasks"][1]["metrics"])["PFT.correct_words"]["state"] == "USUAL"
    # The new version is not compared with the old one
    assert (after["overall"]["state"], after["overall"]["usual"]) == ("CALIBRATING", None)
    assert by_key(after["tasks"][1]["metrics"])["PFT.correct_words"]["state"] == "CALIBRATING"
    assert {item["state"] for item in report["summary"]} == {"CALIBRATING"}
    assert {item["sessions_to_calibrate"] for item in report["summary"]} == {CALIBRATION_SESSIONS - 1}


async def test_back_to_an_earlier_version_continues_its_norm(client, senior, add_session):
    for _ in range(CALIBRATION_SESSIONS):
        await add_session([pft(12)], pipeline_version="pl-1.0.0-int16")
    await add_session([pft(5)], pipeline_version="pl-1.0.0-int8")
    await add_session([pft(12)], pipeline_version="pl-1.0.0-int16")

    report = (await client.get(url(senior["id"]))).json()

    last = report["sessions"][-1]["tasks"][0]["metrics"][0]
    # Compared with the 5 int16 values before it, not with the int8 one
    assert (last["state"], last["usual"]) == ("USUAL", 12)
    assert by_key(report["summary"])["PFT.correct_words"]["sessions_to_calibrate"] == 0


async def test_only_this_seniors_sessions(client, senior, make_senior, caregiver, add_session):
    other = await make_senior(caregiver["id"])
    await add_session([pft(12)], senior_id=other["id"])

    assert (await client.get(url(senior["id"]))).json()["sessions"] == []
