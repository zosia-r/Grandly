"""The queue loop of the voice-worker (voice_worker.worker), with the pipeline, the model, the storage and the
database replaced: what goes to the model and to voice.features, and what happens on a failure or a stop.
"""

import asyncio
import contextlib
import json
import math
import time
from types import SimpleNamespace
from uuid import uuid4

import pytest

from app.models.voice import VoiceQualityStatus, VoiceSessionStatus
from app.services.voice_processing import ClaimedSession, QueuedRecording
from app.services.voice_storage import RecordingNotFound, StorageUnavailable
from grandly_ml.model import MODEL_INFO_PATH, SessionModel
from grandly_ml.pipeline import RecordingResult as PipelineResult
from voice_worker import worker as worker_module
from voice_worker.worker import ORPHAN_CLEANUP_SECONDS, NoRecordings, Stopped, Worker, feature_keys


class FakeModel:
    """The final model's columns (05_models_info.json) without the model itself."""

    version = "1.1.0"

    def __init__(self):
        self.info = json.loads(MODEL_INFO_PATH.read_text(encoding="utf-8"))
        self.kinds = self.info["final_model"].split("|")[3].split("+")
        self.calls = []

    def predict(self, recordings, sex):
        self.calls.append((recordings, sex))
        return {"probability": 0.3, "task_probabilities": {task: 0.3 for task in recordings}}


class FakePipeline:
    version = "pl-1.0.0-int16"

    def __init__(self, outputs=None, error: Exception | None = None, seconds: float = 0.0):
        self.outputs = outputs or []
        self.error = error
        self.seconds = seconds
        self.files = []

    def process_session(self, recordings):
        # The recordings are downloaded when the pipeline runs
        self.files = [(r.task, r.wav_path.name, r.wav_path.exists()) for r in recordings]
        time.sleep(self.seconds)
        if self.error is not None:
            raise self.error
        return self.outputs


def output(features: dict, quality: str = "OK") -> PipelineResult:
    return PipelineResult(
        features=features,
        quality_status=quality,
        quality_reason="speech 3.0 s < 5 s" if quality == "BAD" else None,
        audio={"duration_s": 60.0, "snr_std_db": math.nan},
    )


def claimed_session(*tasks: str) -> ClaimedSession:
    return ClaimedSession(
        id=uuid4(),
        attempt=1,
        sex="FEMALE",
        recordings=[
            QueuedRecording(id=uuid4(), task=task, variant_id=uuid4(), params={}, storage_path=f"s/{task}.wav")
            for task in tasks
        ],
    )


@pytest.fixture
def storage(monkeypatch):
    """download_recording writes a small file; the paths asked for are kept."""
    downloaded = []

    async def download(path, destination):
        downloaded.append(path)
        destination.write_bytes(b"RIFF")

    monkeypatch.setattr(worker_module, "download_recording", download)
    return downloaded


@pytest.fixture
def database(monkeypatch):
    """The database side (app.services.voice_processing) replaced; the calls are kept by name."""
    calls: dict[str, list] = {}
    claimed = {"next": None}

    def record(name, result=None):
        async def fake(db, *args, **kwargs):
            calls.setdefault(name, []).append((args, kwargs))
            return result
        return fake

    async def claim(db, now):
        session, claimed["next"] = claimed["next"], None
        return session

    monkeypatch.setattr(worker_module, "AsyncSessionLocal", lambda: contextlib.nullcontext())
    async def dispose():
        calls.setdefault("dispose_engine", []).append(((), {}))

    monkeypatch.setattr(worker_module, "engine", SimpleNamespace(dispose=dispose))
    monkeypatch.setattr(worker_module, "claim_next_session", claim)
    monkeypatch.setattr(worker_module, "save_results", record("save_results", True))
    monkeypatch.setattr(worker_module, "fail_session", record("fail_session", VoiceSessionStatus.QUEUED))
    monkeypatch.setattr(worker_module, "release_session", record("release_session", True))
    monkeypatch.setattr(worker_module, "requeue_stale_sessions", record("requeue_stale_sessions", 0))
    monkeypatch.setattr(worker_module, "delete_processed_recordings", record("delete_processed_recordings", 0))
    monkeypatch.setattr(worker_module, "delete_orphaned_files", record("delete_orphaned_files", 0))
    return SimpleNamespace(calls=calls, claimed=claimed)


def make_worker(pipeline=None) -> Worker:
    return Worker(pipeline or FakePipeline(), FakeModel())


# ============================================================
# WHAT THE MODEL AND voice.features GET
# ============================================================

def test_feature_keys_of_the_real_model():
    keys = feature_keys(SessionModel.load())

    assert {task: len(names) for task, names in keys.items()} == {"SFT": 113, "PFT": 113, "CTD": 107}
    assert all(len(set(names)) == len(names) for names in keys.values())
    assert all(name.startswith(("a1_", "a2_", "t1_")) for names in keys.values() for name in names)


def test_every_recording_of_a_task_gets_the_same_keys(storage):
    session = claimed_session("PFT", "CTD")
    pipeline = FakePipeline([
        output({"t1_n_correct": 12, "a2_silence_ratio": math.nan}),
        output({"t1_n_info_units": 14}, quality="BAD"),
    ])
    worker = make_worker(pipeline)

    results, score = asyncio.run(worker.process(session))

    pft, ctd = results
    assert set(pft.features) == set(worker.feature_keys["PFT"])
    assert set(ctd.features) == set(worker.feature_keys["CTD"])
    # A feature left out by the pipeline or undefined (NaN) is null in voice.features
    assert pft.features["t1_n_correct"] == 12
    assert pft.features["a2_silence_ratio"] is None
    assert pft.features["t1_time_to_first_correct_s"] is None
    assert pft.audio["snr_std_db"] is None
    assert [r.recording_id for r in results] == [r.id for r in session.recordings]
    assert (pft.quality_status, ctd.quality_status) == (VoiceQualityStatus.OK, VoiceQualityStatus.BAD)
    assert ctd.quality_reason == "speech 3.0 s < 5 s"
    assert (score.model_version, score.probability) == ("1.1.0", 0.3)


def test_the_model_gets_the_features_as_the_pipeline_returned_them(storage):
    worker = make_worker(FakePipeline([output({"t1_n_correct": 12, "a2_silence_ratio": math.nan})]))

    asyncio.run(worker.process(claimed_session("PFT")))

    (recordings, sex), = worker.model.calls
    assert sex == "FEMALE"
    # NaN, not None: the model imputes it as in training
    assert math.isnan(recordings["PFT"]["a2_silence_ratio"])
    assert "t1_time_to_first_correct_s" not in recordings["PFT"]


def test_the_recordings_are_downloaded_for_the_pipeline(storage):
    session = claimed_session("SFT", "PFT", "CTD")
    pipeline = FakePipeline([output({}), output({}), output({})])

    asyncio.run(make_worker(pipeline).process(session))

    assert storage == ["s/SFT.wav", "s/PFT.wav", "s/CTD.wav"]
    assert pipeline.files == [("SFT", "SFT.wav", True), ("PFT", "PFT.wav", True), ("CTD", "CTD.wav", True)]


def test_a_session_without_recordings_fails(storage):
    with pytest.raises(NoRecordings):
        asyncio.run(make_worker().process(claimed_session()))


# ============================================================
# ONE ROUND OF THE QUEUE
# ============================================================

def test_results_are_saved(storage, database):
    session = claimed_session("PFT")
    database.claimed["next"] = session
    worker = make_worker(FakePipeline([output({"t1_n_correct": 12})]))

    assert asyncio.run(worker.process_next()) is True

    (args, _), = database.calls["save_results"]
    assert args[0] is session and args[1] == "pl-1.0.0-int16"
    assert args[3].probability == 0.3
    assert "fail_session" not in database.calls


def test_an_empty_queue(database):
    assert asyncio.run(make_worker().process_next()) is False


def test_a_missing_recording_fails_the_session_at_once(monkeypatch, database):
    async def download(path, destination):
        raise RecordingNotFound(path)

    monkeypatch.setattr(worker_module, "download_recording", download)
    database.claimed["next"] = claimed_session("PFT")

    asyncio.run(make_worker().process_next())

    (args, kwargs), = database.calls["fail_session"]
    assert args[1].startswith("RecordingNotFound") and kwargs["permanent"] is True


def test_a_pipeline_error_is_tried_again(storage, database):
    database.claimed["next"] = claimed_session("PFT")

    asyncio.run(make_worker(FakePipeline(error=RuntimeError("out of disk"))).process_next())

    (args, kwargs), = database.calls["fail_session"]
    assert args[1] == "RuntimeError: out of disk" and kwargs["permanent"] is False
    assert "save_results" not in database.calls


def test_a_stop_gives_the_session_back(storage, database):
    session = claimed_session("PFT")
    database.claimed["next"] = session
    worker = make_worker(FakePipeline([output({})], seconds=0.5))

    async def stopped_meanwhile():
        asyncio.get_running_loop().call_later(0.05, worker.stop)
        await worker.process_next()

    with pytest.raises(Stopped):
        asyncio.run(stopped_meanwhile())

    (args, _), = database.calls["release_session"]
    assert args[0] is session
    assert "save_results" not in database.calls and "fail_session" not in database.calls


def test_until_stopped_returns_the_result():
    async def work():
        return 42

    assert asyncio.run(make_worker().until_stopped(work())) == 42


# ============================================================
# ORPHANED FILES
# ============================================================

def test_orphaned_files_are_looked_for_once_a_day(database):
    worker = make_worker()

    asyncio.run(worker.housekeeping())
    asyncio.run(worker.housekeeping())
    assert len(database.calls["delete_orphaned_files"]) == 1

    worker.orphans_checked_at -= ORPHAN_CLEANUP_SECONDS
    asyncio.run(worker.housekeeping())
    assert len(database.calls["delete_orphaned_files"]) == 2


def test_a_storage_that_cannot_be_listed_is_tried_the_next_day(monkeypatch, database):
    calls = []

    async def unavailable(db, now):
        calls.append(now)
        raise StorageUnavailable

    monkeypatch.setattr(worker_module, "delete_orphaned_files", unavailable)
    worker = make_worker()

    asyncio.run(worker.housekeeping())
    asyncio.run(worker.housekeeping())

    assert len(calls) == 1
