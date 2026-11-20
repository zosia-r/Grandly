"""Entry point of the container: the queue loop (voice_worker.worker).

    docker compose --profile voice up -d voice-worker

Needs the models in the voice_models volume first: `python -m voice_worker.download_models`.
"""

import asyncio
import logging
import sys
from contextlib import suppress

import app.models  # noqa: F401  (registers all models, so their relationships resolve)
from app.db.session import engine
from voice_worker.download_models import models_ready
from voice_worker.logs import StageLog, configure_logging
from voice_worker.worker import Worker

logger = logging.getLogger("voice_worker")


async def main() -> None:
    from grandly_ml.model import SessionModel
    from grandly_ml.pipeline import VoicePipeline

    # Checks VOICE_ASR_COMPUTE_TYPE and the model files at once, before any session is claimed
    stage_log = StageLog()
    pipeline = VoicePipeline.cpu(on_stage=stage_log)
    model = SessionModel.load()
    logger.info("Voice-worker started: pipeline %s, model %s", pipeline.version, model.version)

    try:
        await Worker(pipeline, model, stage_log).run()
    finally:
        await engine.dispose()


if __name__ == "__main__":
    configure_logging()
    if not models_ready():
        sys.exit(
            "The models are not downloaded: "
            "docker compose run --rm voice-worker python -m voice_worker.download_models"
        )
    # Ctrl+C; docker stop (SIGTERM) ends the process at once, a session in progress is taken back
    # as stale after 30 min
    with suppress(KeyboardInterrupt):
        asyncio.run(main())
