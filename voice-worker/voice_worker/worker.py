"""The queue loop: takes the QUEUED voice sessions one by one and processes them.

For each session (the database side is app.services.voice_processing):
1. claim it (PROCESSING, one more attempt) and download its recordings to a temporary directory
2. the pipeline (grandly_ml): features and quality of every recording
3. the model: the session's probability, overall and per task (with the senior's sex, which is required)
4. write the results, DONE; then delete the recordings from the storage

A failure puts the session back in the queue, FAILED after the 3rd attempt; a missing recording fails it
at once. Between sessions: sessions left PROCESSING by a worker that died go back to the queue, and the
recordings of DONE / FAILED sessions not deleted yet are deleted; once a day (and at the start) the files
no recording refers to any more are deleted too (voice_processing.delete_orphaned_files).

Stopping (stop(): SIGTERM from docker stop or a deployment) gives the session in progress back to the queue
at once, the attempt not counted; the pipeline cannot be interrupted, so the process exits right after
(voice_worker.__main__).

Nothing of a recording is logged except numbers (data_protection.md): no transcript, and no score.
"""

import asyncio
import logging
import tempfile
import time
from contextlib import suppress
from datetime import datetime, timezone
from pathlib import Path

from app.db.session import AsyncSessionLocal, engine
from app.models.voice import VoiceQualityStatus
from app.services.voice_processing import (
    ClaimedSession,
    RecordingResult,
    SessionScore,
    claim_next_session,
    delete_orphaned_files,
    delete_processed_recordings,
    fail_session,
    release_session,
    requeue_stale_sessions,
    save_results,
)
from app.services.voice_storage import RecordingNotFound, StorageUnavailable, download_recording

logger = logging.getLogger("voice_worker")

# How often an empty queue is checked. Processing a session takes ~14 min on the VM (2 vCPU) and ~2 min on
# 10 cores, and a senior records once a week, so waiting up to a minute more is nothing; a queue that is not
# empty is worked through without waiting (the next session is claimed right after the previous one)
POLL_SECONDS = 60

# The orphaned files: listing the whole storage, so not on every round
ORPHAN_CLEANUP_SECONDS = 24 * 60 * 60


class NoRecordings(Exception):
    """A queued session without any uploaded recording."""


class Stopped(Exception):
    """The worker was stopped in the middle of a session."""


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


def feature_keys(model) -> dict[str, list[str]]:
    """Task -> every feature of a recording of that task the model takes: SFT and PFT 113, CTD 107.

    The pipeline leaves a feature out when it is undefined, e.g. the times of the correct words when there
    is none; voice.features then gets null for it instead, so every recording of a task has the same keys.
    """
    from grandly_ml.model import KIND_COLUMNS, TASKS

    keys = {task: [] for task in TASKS}
    for kind in model.kinds:
        column_prefix, _ = KIND_COLUMNS[kind]
        for task in TASKS:
            # eGeMAPS is one model for the session: its columns are shared by the tasks
            group = "all" if kind == "egemaps_avg" else task
            prefix = column_prefix.format(task=task)
            keys[task] += [column.removeprefix(prefix) for column in model.info["feature_sets"][f"{group}|{kind}"]]
    return keys


class Worker:
    def __init__(self, pipeline, model, stage_log=None):
        # grandly_ml.pipeline.VoicePipeline (loads its models stage by stage, for every session)
        # and grandly_ml.model.SessionModel (small, kept loaded)
        self.pipeline = pipeline
        self.model = model
        self.feature_keys = feature_keys(model)
        # voice_worker.logs.StageLog, the pipeline's on_stage: started again for every session
        self.stage_log = stage_log
        self.stopping = asyncio.Event()
        # time.monotonic() of the last cleanup of the orphaned files; None: at the first round
        self.orphans_checked_at: float | None = None

    def stop(self) -> None:
        """Ask the worker to stop (the signal handler); run() returns soon after."""
        self.stopping.set()

    async def run(self) -> None:
        """Process sessions until stop()."""
        while not self.stopping.is_set():
            try:
                await self.housekeeping()
                processed = await self.process_next()
            except Stopped:
                return
            except Exception:
                # The database unreachable, for example; the session (if any) stays PROCESSING and is
                # taken back as stale
                logger.exception("Worker round failed")
                processed = False

            if not processed:
                with suppress(TimeoutError):
                    await asyncio.wait_for(self.stopping.wait(), POLL_SECONDS)

    async def housekeeping(self) -> None:
        async with AsyncSessionLocal() as db:
            requeued = await requeue_stale_sessions(db, utcnow())
        if requeued:
            logger.warning("%d interrupted session(s) taken back", requeued)

        async with AsyncSessionLocal() as db:
            deleted = await delete_processed_recordings(db, utcnow())
        if deleted:
            logger.info("Deleted %d recording(s)", deleted)

        await self.delete_orphans()

    async def delete_orphans(self) -> None:
        """Once a day: the files no recording refers to (see delete_orphaned_files)."""
        now = time.monotonic()
        if self.orphans_checked_at is not None and now - self.orphans_checked_at < ORPHAN_CLEANUP_SECONDS:
            return
        # Before the work: a storage that cannot be listed is tried again the next day, not every round
        self.orphans_checked_at = now

        try:
            async with AsyncSessionLocal() as db:
                deleted = await delete_orphaned_files(db, utcnow())
        except StorageUnavailable:
            logger.warning("The storage could not be listed; orphaned files are looked for again tomorrow")
            return
        if deleted:
            logger.warning("Deleted %d orphaned recording file(s)", deleted)

    async def process_next(self) -> bool:
        """Process the oldest QUEUED session; False when there is none."""
        async with AsyncSessionLocal() as db:
            claimed = await claim_next_session(db, utcnow())
        if claimed is None:
            return False

        # No database connection is kept open during the minutes of processing
        await engine.dispose()

        tasks = ", ".join(r.task for r in claimed.recordings) or "none"
        logger.info("Session %s: attempt %d, recordings %s", claimed.id, claimed.attempt, tasks)
        started = time.monotonic()
        if self.stage_log is not None:
            self.stage_log.start()

        try:
            results, score = await self.until_stopped(self.process(claimed))
        except Stopped:
            async with AsyncSessionLocal() as db:
                released = await release_session(db, claimed)
            logger.warning(
                "Stopped during session %s: %s",
                claimed.id,
                "given back to the queue" if released else "it was deleted meanwhile",
            )
            raise
        except (RecordingNotFound, NoRecordings) as error:
            await self.fail(claimed, f"{type(error).__name__}: {error}", permanent=True)
        except Exception as error:
            logger.exception("Session %s failed", claimed.id)
            await self.fail(claimed, f"{type(error).__name__}: {error}")
        else:
            async with AsyncSessionLocal() as db:
                saved = await save_results(db, claimed, self.pipeline.version, results, score)
            if saved:
                # Not the score itself: the log goes to the Deploy action's log too (deploy/update.sh)
                logger.info("Session %s done in %.0f s", claimed.id, time.monotonic() - started)
            else:
                logger.warning("Session %s was deleted or taken back meanwhile; results dropped", claimed.id)

        await self.housekeeping()
        return True

    async def until_stopped(self, work):
        """The result of the coroutine `work`, or Stopped when stop() comes first. `work` is then
        cancelled (its temporary directory with the recordings is removed); the pipeline thread it
        waited for runs on until the process exits."""
        task = asyncio.ensure_future(work)
        stop = asyncio.ensure_future(self.stopping.wait())
        try:
            await asyncio.wait({task, stop}, return_when=asyncio.FIRST_COMPLETED)
        finally:
            stop.cancel()

        if not task.done():
            task.cancel()
            await asyncio.gather(task, return_exceptions=True)
            raise Stopped
        return task.result()

    async def process(self, claimed: ClaimedSession) -> tuple[list[RecordingResult], SessionScore]:
        from grandly_ml.pipeline import Recording, json_safe

        if not claimed.recordings:
            raise NoRecordings("the session has no uploaded recording")

        with tempfile.TemporaryDirectory() as directory:
            recordings = []
            for queued in claimed.recordings:
                path = Path(directory) / f"{queued.task}.wav"
                await download_recording(queued.storage_path, path)
                recordings.append(Recording(path, queued.task, queued.params, cache_key=queued.variant_id))
            if self.stage_log is not None:
                self.stage_log("recordings downloaded")

            # CPU-bound for minutes; in a thread, so the event loop (and the database driver) stays usable
            outputs = await asyncio.to_thread(self.pipeline.process_session, recordings)

        results = [
            RecordingResult(
                recording_id=queued.id,
                # null for a feature the pipeline left out (see feature_keys), as for an undefined one (NaN)
                features=dict.fromkeys(self.feature_keys[queued.task]) | json_safe(output.features),
                audio=json_safe(output.audio),
                quality_status=VoiceQualityStatus(output.quality_status),
                quality_reason=output.quality_reason,
            )
            for queued, output in zip(claimed.recordings, outputs)
        ]

        # The model gets the features as the pipeline returned them (NaN, not None: imputed inside)
        prediction = self.model.predict(
            {queued.task: output.features for queued, output in zip(claimed.recordings, outputs)}, claimed.sex
        )
        score = SessionScore(
            model_version=self.model.version,
            probability=prediction["probability"],
            task_probabilities=prediction["task_probabilities"],
        )
        return results, score

    async def fail(self, claimed: ClaimedSession, error: str, permanent: bool = False) -> None:
        async with AsyncSessionLocal() as db:
            status = await fail_session(db, claimed, error, permanent=permanent)
        if status is None:
            logger.warning("Session %s was deleted or taken back meanwhile", claimed.id)
        else:
            logger.warning("Session %s: %s -> %s", claimed.id, error, status.value)
