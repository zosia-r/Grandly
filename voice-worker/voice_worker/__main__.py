"""Entry point of the container: the queue loop (voice_worker.worker).

    docker compose --profile voice up -d voice-worker

On its first start (an empty voice_models volume) it downloads the models itself, then processes the queue
offline; an automatic deployment is enough, nothing has to be run on the server.
"""

import asyncio
import logging
import os
import signal
import subprocess
import sys

import app.models  # noqa: F401  (registers all models, so their relationships resolve)
from app.db.session import engine
from voice_worker.download_models import MIN_FREE_DISK_GB, models_ready
from voice_worker.logs import StageLog, configure_logging
from voice_worker.machine import free_disk_gb, log_machine, resolve_compute_type
from voice_worker.worker import Worker

logger = logging.getLogger("voice_worker")


def ensure_models() -> None:
    """Download the models when the volume does not have them yet (a separate process: it goes online,
    the worker stays offline). Exits on a failure; the container is restarted and tries again."""
    if models_ready():
        return

    free = free_disk_gb()
    if free < MIN_FREE_DISK_GB:
        sys.exit(f"The models need {MIN_FREE_DISK_GB:.0f} GB of free disk, there is {free:.1f} GB")

    logger.info("The models are not downloaded yet: downloading them once (~4.5 GB)")
    done = subprocess.run([sys.executable, "-m", "voice_worker.download_models"]).returncode == 0
    if not done or not models_ready():
        sys.exit("Downloading the models failed; trying again after the restart")


async def main() -> None:
    from grandly_ml.model import SessionModel
    from grandly_ml.pipeline import VoicePipeline

    # Checks VOICE_ASR_COMPUTE_TYPE and the model files at once, before any session is claimed
    stage_log = StageLog()
    pipeline = VoicePipeline.cpu(on_stage=stage_log)
    model = SessionModel.load()
    worker = Worker(pipeline, model, stage_log)

    # docker stop / a deployment (SIGTERM, passed on by init: true) and Ctrl+C
    loop = asyncio.get_running_loop()
    for stop_signal in (signal.SIGTERM, signal.SIGINT):
        loop.add_signal_handler(stop_signal, worker.stop)

    logger.info("Voice-worker started: pipeline %s, model %s", pipeline.version, model.version)
    await worker.run()
    await engine.dispose()
    logger.info("Voice-worker stopped")
    logging.shutdown()
    # Here, not after asyncio.run: the pipeline thread of an interrupted session may still be running,
    # and asyncio.run waits for its threads (up to 5 min, past docker's grace period). The session is
    # already back in the queue
    os._exit(0)


if __name__ == "__main__":
    configure_logging()
    log_machine()
    resolve_compute_type()
    ensure_models()
    asyncio.run(main())
