"""Background worker: stores occurrences whose time has come, marks missed tasks, raises
alerts and pushes them to the caregivers. Runs next to the API, in the zpi_worker container
or locally:

    python -m app.worker
"""

import asyncio
import logging
from contextlib import suppress
from datetime import datetime, timezone

from sqlalchemy import func, select

import app.models  # noqa: F401  (registers all models, so their relationships resolve)
from app.db.session import AsyncSessionLocal, engine
from app.worker.jobs import (
    alert_missing_wake_ups,
    close_abandoned_voice_sessions,
    mark_missed,
    push_alerts,
    save_due_occurrences,
)

INTERVAL_SECONDS = 60

# In this order: occurrences are stored before they can be marked missed, and alerts are
# pushed in the same round they are raised
JOBS = (
    save_due_occurrences,
    mark_missed,
    alert_missing_wake_ups,
    push_alerts,
    close_abandoned_voice_sessions,
)

# Any number shared by all workers; pg_try_advisory_xact_lock takes it
LOCK_ID = 7_210_001

logger = logging.getLogger("app.worker")


async def run_jobs(now: datetime) -> None:
    """Run every job once. A failing job is logged and the next one still runs."""
    for job in JOBS:
        try:
            async with AsyncSessionLocal() as db:
                # One worker at a time; the lock is released when the job commits
                if not await db.scalar(select(func.pg_try_advisory_xact_lock(LOCK_ID))):
                    logger.info("Another worker is running, skipping this round")
                    return

                changed = await job(db, now)
                if changed:
                    logger.info("%s: %d", job.__name__, changed)
        except Exception:
            logger.exception("%s failed", job.__name__)


async def main() -> None:
    logger.info("Worker started, running every %d s", INTERVAL_SECONDS)
    try:
        while True:
            await run_jobs(datetime.now(timezone.utc))
            await asyncio.sleep(INTERVAL_SECONDS)
    finally:
        await engine.dispose()


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    # Ctrl+C or docker stop
    with suppress(KeyboardInterrupt):
        asyncio.run(main())
