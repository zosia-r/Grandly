"""Adds voice exercise results to the seniors a caregiver already has, for presentations and manual
testing of the voice report in the web panel. The seniors stay as they are (pairing, reminders, history).

Run from the backend folder (virtualenv activated, Postgres running, migrations applied):

    python -m app.db.seed_voice_demo                                # the shared demo account
    python -m app.db.seed_voice_demo --caregiver-email you@gmail.com
    python -m app.db.seed_voice_demo --replace                      # remove their voice data first

Every senior gets one of the scenarios below, in turn (by last name), so the report shows
different states of the personal norm:

- lower: half a year of weekly sessions, the last weeks clearly worse (overall index, words of a
  category and the picture description lower than usual; words on a letter still as usual),
  with one session that failed to process
- usual: half a year, everything as usual, with one recording of bad quality
- calibrating: three sessions, the usual level is still being learned

Only finished sessions are added (DONE / FAILED), so a running voice-worker has nothing to pick up.
The recordings have no audio files: they were "deleted after processing", as the worker does.
All dates are relative to today.
"""

import argparse
import asyncio
import math
import sys
from dataclasses import dataclass
from datetime import datetime, time, timedelta, timezone
from uuid import UUID, uuid4
from zoneinfo import ZoneInfo

from sqlalchemy import delete, func, select
from sqlalchemy.ext.asyncio import AsyncSession

import app.models  # noqa: F401  (registers all models on Base.metadata)
from app.db.session import AsyncSessionLocal
from app.models import (
    Caregiver,
    Senior,
    VoiceConsent,
    VoiceFeatures,
    VoiceRecording,
    VoiceScore,
    VoiceSession,
    VoiceTaskVariant,
)
from app.models.voice import VoiceQualityStatus, VoiceSessionStatus, VoiceTask
from app.services.occurrence_calculation import local_to_utc
from app.services.voice_service import CONSENT_VALIDITY

DEMO_CAREGIVER_EMAIL = "senior.zpi@gmail.com"

# As written by the voice-worker (grandly_ml PIPELINE_VERSION with the Whisper precision) and its model
PIPELINE_VERSION = "pl-1.0.0-int16"
MODEL_VERSION = "1.1.0"
# The consent wording the phone sends (VOICE_CONSENT_TEXT_VERSION in the senior's app)
CONSENT_TEXT_VERSION = "v1"


@dataclass(frozen=True)
class Scenario:
    name: str
    sessions: int
    # Part the worse indicators fall by in the last `dropped` sessions
    drop: float = 0.0
    dropped: int = 0
    # Weeks ago of a session that failed to process (no results), None = none
    failed_week: int | None = None
    # Weeks ago of a session whose letter task was recorded too quietly, None = none
    bad_week: int | None = None


SCENARIOS = (
    Scenario("lower", sessions=26, drop=0.35, dropped=7, failed_week=10),
    Scenario("usual", sessions=26, bad_week=6),
    Scenario("calibrating", sessions=3),
)

# The senior's usual level, in the norm scale (see voice_norm.TASK_METRICS)
SFT_WORDS = 18.0
PFT_WORDS = 12.0
CTD_INFO_SHARE = 0.62
CTD_SPEECH_SHARE = 0.72
PROBABILITY = 0.18
LOWER_PROBABILITY = 0.55


@dataclass
class VoiceSeedSummary:
    seniors: int = 0
    sessions: int = 0
    recordings: int = 0


def _noise(i: int, seed: int) -> float:
    """Repeatable noise in [-1, 1], so every run gives the same picture."""
    return math.sin(i * 12.9898 + seed * 78.233) * 0.5 + math.sin(i * 4.1 + seed) * 0.5


async def seed_voice_demo(
    db: AsyncSession,
    caregiver: Caregiver,
    now: datetime | None = None,
) -> VoiceSeedSummary:
    """Add voice sessions with results to every senior of the caregiver. Does not remove anything."""
    now = now or datetime.now(timezone.utc)
    variants = list(await db.scalars(select(VoiceTaskVariant).order_by(VoiceTaskVariant.position)))
    by_task = {task: [v for v in variants if v.task == task] for task in VoiceTask}
    if not all(by_task.values()):
        raise RuntimeError("voice.task_variants is empty: run the migrations first (alembic upgrade head)")

    seniors = list(
        await db.scalars(
            select(Senior)
            .where(Senior.caregiver_id == caregiver.id)
            .order_by(Senior.last_name, Senior.first_name, Senior.id)
        )
    )
    summary = VoiceSeedSummary()
    # Features and scores have no relationship to their rows, so they go in after those exist
    results: list[VoiceFeatures | VoiceScore] = []
    for index, senior in enumerate(seniors):
        scenario = SCENARIOS[index % len(SCENARIOS)]
        added = _add_senior(db, results, senior, scenario, by_task, now, seed=index + 1)
        summary.seniors += 1
        summary.sessions += added[0]
        summary.recordings += added[1]
        print(f"  {senior.first_name} {senior.last_name}: {scenario.name}, {added[0]} sessions")

    await db.flush()
    db.add_all(results)
    await db.commit()
    return summary


def _add_senior(
    db: AsyncSession,
    results: list[VoiceFeatures | VoiceScore],
    senior: Senior,
    scenario: Scenario,
    by_task: dict[VoiceTask, list[VoiceTaskVariant]],
    now: datetime,
    seed: int,
) -> tuple[int, int]:
    tz = ZoneInfo(senior.timezone)
    # The newest session two days ago at 10:00 the senior's time, the others a week apart
    newest_day = (now.astimezone(tz) - timedelta(days=2)).date()
    first_completed = local_to_utc(datetime.combine(newest_day, time(10, 0)), tz) - timedelta(
        weeks=scenario.sessions - 1
    )

    db.add(
        VoiceConsent(
            senior_id=senior.id,
            consent_text_version=CONSENT_TEXT_VERSION,
            granted_at=first_completed - timedelta(days=1),
            # A consent lasts half a year; one granted that long ago would just have been renewed
            expires_at=now + CONSENT_VALIDITY - timedelta(days=30),
        )
    )

    recordings = 0
    for i in range(scenario.sessions):
        weeks_ago = scenario.sessions - 1 - i
        completed_at = first_completed + timedelta(weeks=i) + timedelta(minutes=int(_noise(i, seed) * 40))
        # The worse sessions get gradually worse, as a real decline would
        dropped_from = scenario.sessions - scenario.dropped
        drop = scenario.drop * min(1.0, (i - dropped_from + 1) / 2) if i >= dropped_from else 0.0
        failed = weeks_ago == scenario.failed_week

        session = VoiceSession(
            id=uuid4(),
            senior_id=senior.id,
            status=VoiceSessionStatus.FAILED if failed else VoiceSessionStatus.DONE,
            created_at=completed_at - timedelta(minutes=8),
            completed_at=completed_at,
            attempts=3 if failed else 1,
            last_error="Transcription failed" if failed else None,
            processing_started_at=completed_at + timedelta(minutes=2),
        )
        db.add(session)

        for task in VoiceTask:
            # The variants are used in turns, as the phone gets them
            variant = by_task[task][i % len(by_task[task])]
            bad = task == VoiceTask.PFT and weeks_ago == scenario.bad_week
            recording = VoiceRecording(
                id=uuid4(),
                session=session,
                variant=variant,
                storage_path=None,
                duration_s=60.0 if task != VoiceTask.CTD else round(75 + _noise(i, seed + 7) * 30, 1),
                quality_status=VoiceQualityStatus.BAD if bad else VoiceQualityStatus.OK,
                quality_reason="too_quiet" if bad else None,
                uploaded_at=completed_at - timedelta(minutes=6 - 2 * list(VoiceTask).index(task)),
                files_deleted_at=None if failed else completed_at + timedelta(minutes=5),
            )
            db.add(recording)
            recordings += 1
            if not failed:
                results.append(
                    VoiceFeatures(
                        recording_id=recording.id,
                        pipeline_version=PIPELINE_VERSION,
                        features=_features(task, variant, i, seed, drop),
                        created_at=completed_at + timedelta(minutes=4),
                    )
                )

        if not failed:
            probability = PROBABILITY + (LOWER_PROBABILITY - PROBABILITY) * (drop / scenario.drop if drop else 0)
            probability = min(0.95, max(0.02, probability + _noise(i, seed + 3) * 0.04))
            results.append(
                VoiceScore(
                    session_id=session.id,
                    model_version=MODEL_VERSION,
                    probability=round(probability, 4),
                    task_probabilities={
                        t.value: round(min(0.95, max(0.02, probability + _noise(i, seed + k) * 0.06)), 4)
                        for k, t in enumerate(VoiceTask)
                    },
                    created_at=completed_at + timedelta(minutes=4),
                )
            )

    return scenario.sessions, recordings


def _features(task: VoiceTask, variant: VoiceTaskVariant, i: int, seed: int, drop: float) -> dict:
    """The features the report reads, in the variant's own scale (as the worker computes them)."""
    params = variant.params
    if task == VoiceTask.SFT:
        words = SFT_WORDS * (1 - drop) * (1 + _noise(i, seed + 11) * 0.06)
        return {"t1_n_correct": round(words * params["relative_yield"])}
    if task == VoiceTask.PFT:
        # Words on a letter stay as usual, so the report shows indicators in different states
        words = PFT_WORDS * (1 + _noise(i, seed + 13) * 0.07)
        return {"t1_n_correct": round(words * params["relative_yield"])}
    n_units = len(params["info_units"])
    share = CTD_INFO_SHARE * (1 - drop) * (1 + _noise(i, seed + 17) * 0.05)
    speech = CTD_SPEECH_SHARE * (1 - drop * 0.6) * (1 + _noise(i, seed + 19) * 0.03)
    return {
        "t1_n_info_units": min(n_units, round(share * n_units)),
        "a2_silence_ratio": round(min(0.95, max(0.05, 1 - speech)), 4),
    }


async def _main(email: str, replace: bool) -> int:
    async with AsyncSessionLocal() as db:
        caregiver = await db.scalar(select(Caregiver).where(Caregiver.email == email))
        if caregiver is None:
            print(f"No caregiver with email {email}. Sign in to the web panel with this account first.")
            return 1

        senior_ids = list(await db.scalars(select(Senior.id).where(Senior.caregiver_id == caregiver.id)))
        if not senior_ids:
            print(f"{email} has no seniors. Add them first (or run python -m app.db.seed_demo).")
            return 1

        existing = await db.scalar(
            select(func.count()).select_from(VoiceSession).where(VoiceSession.senior_id.in_(senior_ids))
        )
        if existing and not replace:
            print(
                f"The seniors of {email} already have {existing} voice session(s). "
                "Run with --replace to remove their voice data and seed again."
            )
            return 1

        if existing or replace:
            await _remove_voice_data(db, senior_ids)
            print(f"Removed the voice data of {len(senior_ids)} senior(s) of {email}.")

        print(f"Seeding voice results for {email}:")
        summary = await seed_voice_demo(db, caregiver)

    print(f"Done: {summary.seniors} seniors, {summary.sessions} sessions, {summary.recordings} recordings.")
    return 0


async def _remove_voice_data(db: AsyncSession, senior_ids: list[UUID]) -> None:
    # Recordings, features and scores go with the sessions (ON DELETE CASCADE)
    await db.execute(delete(VoiceSession).where(VoiceSession.senior_id.in_(senior_ids)))
    await db.execute(delete(VoiceConsent).where(VoiceConsent.senior_id.in_(senior_ids)))
    await db.commit()


def main() -> None:
    parser = argparse.ArgumentParser(description="Add voice exercise results to a caregiver's seniors.")
    parser.add_argument(
        "--caregiver-email",
        default=DEMO_CAREGIVER_EMAIL,
        help=f"account whose seniors get the results (default: {DEMO_CAREGIVER_EMAIL})",
    )
    parser.add_argument(
        "--replace",
        action="store_true",
        help="remove the seniors' voice sessions and consents first",
    )
    args = parser.parse_args()

    sys.exit(asyncio.run(_main(args.caregiver_email, args.replace)))


if __name__ == "__main__":
    main()
