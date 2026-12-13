"""Fills the database with a history of weekly voice exercises for two seniors of one caregiver,
for presentations of the voice report.

Run from the backend folder (virtualenv activated, Postgres running), or on the server:

    python -m app.db.seed_voice                                # the shared demo account
    python -m app.db.seed_voice --caregiver-email you@gmail.com
    python -m app.db.seed_voice --weeks 30                     # a longer history (default 24)
    python -m app.db.seed_voice --replace                      # remove the two seeded seniors first

    dc exec backend python -m app.db.seed_voice                # production (deploy/README.md)

Two seniors are added to the caregiver:
- Halina Wiśniewska: steady, every indicator in her usual range
- Stanisław Zieliński: steady at first, then a decline over the last weeks, so the report shows
  indicators lower than usual

The caregiver must exist already: sign in to the web panel with the account once. Other seniors of
the caregiver (e.g. from seed_demo) are left alone.

Only numbers are seeded, no audio: every session looks as if the voice-worker had processed it
already (DONE, features and score written, recordings deleted). No session is left QUEUED, so the
voice-worker on the server has nothing to pick up. The numbers are realistic, made from the senior's
level and random noise (repeatable: the same seed gives the same history); the report only reads
t1_n_correct, t1_n_info_units, a2_silence_ratio and the score, the other features are for show.
All dates are relative to today.
"""

import argparse
import asyncio
import random
import sys
import uuid
from dataclasses import dataclass, field
from datetime import date, datetime, time, timedelta, timezone
from zoneinfo import ZoneInfo

from dateutil.relativedelta import relativedelta
from sqlalchemy import and_, delete, or_, select
from sqlalchemy.ext.asyncio import AsyncSession

import app.models  # noqa: F401  (registers all models on Base.metadata)
from app.db.session import AsyncSessionLocal
from app.models import Caregiver, Senior
from app.models.senior import DEFAULT_TIMEZONE, Sex
from app.models.voice import (
    VoiceConsent,
    VoiceFeatures,
    VoiceQualityStatus,
    VoiceRecording,
    VoiceScore,
    VoiceSession,
    VoiceSessionStatus,
    VoiceTask,
    VoiceTaskVariant,
)

DEMO_CAREGIVER_EMAIL = "senior.zpi@gmail.com"
DEFAULT_WEEKS = 24
# 5 sessions calibrate the norm, then some usual weeks, then the 6 weeks of the decline
MIN_WEEKS = 14

# What the voice-worker on the server writes (grandly_ml.config: PIPELINE_VERSION + the Whisper
# precision picked on the 8 GB VM; MODEL_VERSION)
PIPELINE_VERSION = "pl-1.0.0-int16"
MODEL_VERSION = "1.1.0"
# The wording the phone sends (VOICE_CONSENT_TEXT_VERSION in the mobile app)
CONSENT_TEXT_VERSION = "v1"
CONSENT_VALIDITY = relativedelta(months=6)
# Under this much speech the worker marks a recording BAD (grandly_ml.config.MIN_SPEECH_S)
MIN_SPEECH_S = 5.0

TASK_ORDER = (VoiceTask.SFT, VoiceTask.PFT, VoiceTask.CTD)


@dataclass(frozen=True)
class Profile:
    """One seeded senior: the usual level of each indicator and how the history goes."""

    first_name: str
    last_name: str
    sex: Sex
    seed: int
    # Correct words of SFT / PFT for a variant of relative yield 1.0
    sft_words: float
    pft_words: float
    # Part of the picture's information units named
    ctd_info: float
    # Part of the description that is silence
    ctd_silence: float
    # The model's probability on a usual week
    probability: float
    # Days before today of the newest session, and the local time of the exercise
    last_days_ago: int
    hour: int
    # Sessions at the end in which the senior declines to `decline_to` of the usual level (0 = steady)
    decline_sessions: int = 0
    decline_to: float = 1.0
    # Weeks without a session, counted back from the newest (0 = the newest week)
    skipped_weeks: frozenset[int] = frozenset()
    # Sessions (counted back from the newest) with a recording of too little speech (BAD)
    bad_recordings: dict[int, VoiceTask] = field(default_factory=dict)
    # Sessions (counted back from the newest) where the senior skipped a task
    skipped_tasks: dict[int, VoiceTask] = field(default_factory=dict)


PROFILES = (
    Profile(
        first_name="Halina",
        last_name="Wiśniewska",
        sex=Sex.FEMALE,
        seed=1701,
        sft_words=18.0,
        pft_words=12.5,
        ctd_info=0.62,
        ctd_silence=0.27,
        probability=0.21,
        last_days_ago=2,
        hour=10,
        skipped_weeks=frozenset({9}),
        bad_recordings={13: VoiceTask.CTD},
    ),
    Profile(
        first_name="Stanisław",
        last_name="Zieliński",
        sex=Sex.MALE,
        seed=2903,
        sft_words=16.0,
        pft_words=11.0,
        ctd_info=0.55,
        ctd_silence=0.30,
        probability=0.27,
        last_days_ago=4,
        hour=17,
        decline_sessions=6,
        decline_to=0.6,
        skipped_tasks={15: VoiceTask.PFT},
    ),
)


# ============================================================
# THE NUMBERS
# ============================================================


@dataclass
class PlannedRecording:
    variant: VoiceTaskVariant
    uploaded: bool = True
    quality_status: VoiceQualityStatus | None = None
    quality_reason: str | None = None
    duration_s: float | None = None
    features: dict | None = None
    audio: dict | None = None
    task_probability: float | None = None


@dataclass
class PlannedSession:
    completed_at: datetime
    recordings: list[PlannedRecording]
    probability: float


def _r(x: float, digits: int = 4) -> float:
    return round(float(x), digits)


def _split(total: int, weights: tuple[float, ...], rng: random.Random) -> list[int]:
    """`total` items over the quarters of a minute, most of them early (as in fluency tasks)."""
    counts = [0] * len(weights)
    for _ in range(total):
        counts[rng.choices(range(len(weights)), weights)[0]] += 1
    return counts


def _acoustic(profile: Profile, level: float, rng: random.Random) -> dict:
    """A representative part of the eGeMAPS functionals (a1_*): pitch, voice quality, loudness, rhythm."""
    female = profile.sex == Sex.FEMALE
    g = rng.gauss
    return {
        "a1_F0semitoneFrom27.5Hz_sma3nz_amean": _r(g(34.5 if female else 26.0, 0.6)),
        "a1_F0semitoneFrom27.5Hz_sma3nz_stddevNorm": _r(g(0.13 + 0.04 * (1 - level), 0.01)),
        "a1_F0semitoneFrom27.5Hz_sma3nz_percentile20.0": _r(g(31.8 if female else 23.4, 0.6)),
        "a1_F0semitoneFrom27.5Hz_sma3nz_percentile50.0": _r(g(34.3 if female else 25.8, 0.6)),
        "a1_F0semitoneFrom27.5Hz_sma3nz_percentile80.0": _r(g(37.2 if female else 28.7, 0.6)),
        "a1_F0semitoneFrom27.5Hz_sma3nz_pctlrange0-2": _r(g(5.4 - 1.2 * (1 - level), 0.4)),
        "a1_loudness_sma3_amean": _r(g(0.82 * (0.85 + 0.15 * level), 0.05)),
        "a1_loudness_sma3_stddevNorm": _r(g(0.78, 0.05)),
        "a1_loudness_sma3_percentile50.0": _r(g(0.71, 0.05)),
        "a1_spectralFlux_sma3_amean": _r(g(0.31, 0.03)),
        "a1_mfcc1_sma3_amean": _r(g(24.0 if female else 28.0, 1.5)),
        "a1_mfcc2_sma3_amean": _r(g(6.5, 1.2)),
        "a1_mfcc3_sma3_amean": _r(g(8.1, 1.4)),
        "a1_mfcc4_sma3_amean": _r(g(-1.9, 1.3)),
        "a1_jitterLocal_sma3nz_amean": _r(g(0.028 + 0.01 * (1 - level), 0.003)),
        "a1_shimmerLocaldB_sma3nz_amean": _r(g(1.21 + 0.2 * (1 - level), 0.07)),
        "a1_HNRdBACF_sma3nz_amean": _r(g(7.6 - 1.5 * (1 - level), 0.5)),
        "a1_alphaRatioV_sma3nz_amean": _r(g(-13.5, 1.0)),
        "a1_hammarbergIndexV_sma3nz_amean": _r(g(21.0, 1.2)),
        "a1_F1frequency_sma3nz_amean": _r(g(560.0 if female else 510.0, 20.0), 2),
        "a1_F2frequency_sma3nz_amean": _r(g(1580.0 if female else 1420.0, 40.0), 2),
        "a1_loudnessPeaksPerSec": _r(g(3.1 * (0.8 + 0.2 * level), 0.2)),
        "a1_VoicedSegmentsPerSec": _r(g(2.0 * (0.8 + 0.2 * level), 0.15)),
        "a1_MeanVoicedSegmentLengthSec": _r(g(0.27, 0.03)),
        "a1_MeanUnvoicedSegmentLength": _r(g(0.19 + 0.08 * (1 - level), 0.03)),
        "a1_equivalentSoundLevel_dBp": _r(g(-22.5, 1.0), 2),
    }


def _timing(duration: float, speech_s: float, n_words: int, onset: float, rng: random.Random) -> dict:
    """a2_* from the speech time, like timing_features() makes them from the VAD segments."""
    window = max(duration - onset - rng.uniform(0.5, 2.0), speech_s + 1.0)
    silence = window - speech_s
    n_pauses = max(1, round(silence / rng.uniform(1.1, 1.6)))
    pause_mean = silence / n_pauses
    return {
        "a2_speech_onset_s": _r(onset, 2),
        "a2_speech_s": _r(speech_s, 2),
        "a2_silence_ratio": _r(1 - speech_s / window),
        "a2_n_pauses": n_pauses,
        "a2_pauses_per_min": _r(n_pauses / window * 60, 2),
        "a2_pause_mean_s": _r(pause_mean, 3),
        "a2_pause_median_s": _r(pause_mean * rng.uniform(0.6, 0.8), 3),
        "a2_n_long_pauses": max(0, round(n_pauses * rng.uniform(0.15, 0.35) * (pause_mean / 1.3))),
        "a2_speech_rate_wpm": _r(n_words / window * 60, 2),
        "a2_articulation_rate_wps": _r(n_words / speech_s, 3) if speech_s > 0 else None,
    }


def _audio(duration: float, timing: dict, rng: random.Random) -> dict:
    """The recording conditions (voice.features.audio), as vad_summary() and the standardisation give them."""
    speech_s = timing["a2_speech_s"]
    return {
        "duration_s": _r(duration, 3),
        "lufs": _r(rng.gauss(-26.0, 2.0), 2),
        "clipping_ratio": _r(max(0.0, rng.gauss(0.00003, 0.00003)), 6),
        "n_speech_segments": timing["a2_n_pauses"] + 1,
        "speech_s": _r(speech_s, 2),
        "pause_s": _r(duration - speech_s, 2),
        "leading_silence_s": timing["a2_speech_onset_s"],
        "trailing_silence_s": _r(rng.uniform(0.4, 2.0), 2),
        "snr_process2_db": _r(rng.gauss(24.0, 3.0), 2),
        "snr_std_db": _r(rng.gauss(17.0, 2.5), 2),
    }


def _fluency(
    task: VoiceTask, profile: Profile, level: float, params: dict, rng: random.Random
) -> tuple[float, dict, dict]:
    """SFT / PFT, 60 s: the correct words follow the senior's level and the variant's yield."""
    base = profile.sft_words if task == VoiceTask.SFT else profile.pft_words
    n_correct = max(1, round(rng.gauss(base * level * params["relative_yield"], base * 0.07)))
    n_repetitions = rng.choices((0, 1, 2, 3), (4, 3, 2, 1 + 3 * (1 - level)))[0]
    n_other = rng.randint(0, 2) + round(4 * (1 - level) * rng.random())
    n_fillers = rng.randint(2, 6) + round(6 * (1 - level) * rng.random())
    n_words = n_correct + n_repetitions + n_other

    duration = rng.uniform(60.0, 61.2)
    onset = rng.uniform(0.6, 1.8) + 1.5 * (1 - level)
    speech_s = n_words * rng.uniform(0.62, 0.78) + n_fillers * 0.35
    timing = _timing(duration, speech_s, n_words, onset, rng)

    quarters = _split(n_correct, (0.36, 0.27, 0.21, 0.16), rng)
    n_switches = max(0, round(n_correct / rng.uniform(3.0, 4.2)) - 1)
    text = {
        "t1_n_words": n_words,
        "t1_n_fillers": n_fillers,
        "t1_filler_rate": _r(n_fillers / (n_words + n_fillers)),
        "t1_n_correct": n_correct,
        "t1_n_repetitions": n_repetitions,
        "t1_n_other_words": n_other,
        "t1_correct_0_15": quarters[0],
        "t1_correct_15_30": quarters[1],
        "t1_correct_30_45": quarters[2],
        "t1_correct_45_end": quarters[3],
        "t1_time_to_first_correct_s": _r(onset + rng.uniform(0.2, 1.0), 2),
        "t1_mean_correct_interval_s": _r((55.0 - onset) / n_correct, 3),
        "t1_n_switches": n_switches,
        "t1_mean_cluster_size": _r(n_correct / (n_switches + 1), 3),
        "t1_mean_consecutive_similarity": _r(
            rng.gauss(0.42 if task == VoiceTask.SFT else 0.24, 0.03), 4
        ),
    }
    return duration, {**_acoustic(profile, level, rng), **timing, **text}, _audio(duration, timing, rng)


def _description(
    profile: Profile, level: float, params: dict, rng: random.Random, bad: bool
) -> tuple[float, dict, dict]:
    """CTD, 15-180 s: the information units and the share of speech follow the senior's level."""
    n_units = len(params["info_units"])
    if bad:
        # Spoke too little, e.g. the phone too far away: the worker marks it BAD
        duration = rng.uniform(16.0, 22.0)
        speech_s = rng.uniform(2.5, MIN_SPEECH_S - 0.5)
        n_info = rng.randint(1, 2)
    else:
        duration = rng.gauss(75.0 * (0.75 + 0.25 * level), 10.0)
        speech_share = (1 - profile.ctd_silence) * (1 - 0.55 * (1 - level))
        speech_share = min(0.9, max(0.3, rng.gauss(speech_share, 0.025)))
        speech_s = duration * speech_share
        n_info = round(rng.gauss(profile.ctd_info * level * n_units, n_units * 0.045))
        n_info = min(n_units, max(1, n_info))

    n_words = max(n_info + 2, round(speech_s * rng.uniform(1.9, 2.3)))
    n_fillers = round(n_words * rng.uniform(0.04, 0.08) * (1 + 1.5 * (1 - level)))
    onset = rng.uniform(0.8, 2.2) + 1.5 * (1 - level)
    timing = _timing(duration, speech_s, n_words, onset, rng)
    text = {
        "t1_n_words": n_words,
        "t1_n_fillers": n_fillers,
        "t1_filler_rate": _r(n_fillers / (n_words + n_fillers)),
        "t1_n_info_units": n_info,
        "t1_info_units_per_word": _r(n_info / n_words),
        "t1_info_units_per_min": _r(n_info / duration * 60, 3),
        "t1_mattr": _r(rng.gauss(0.72 - 0.06 * (1 - level), 0.02)),
        "t1_pronoun_ratio": _r(rng.gauss(0.07 + 0.05 * (1 - level), 0.01)),
        "t1_informativeness": _r(rng.gauss(0.64 * (0.85 + 0.15 * level), 0.03)),
    }
    return duration, {**_acoustic(profile, level, rng), **timing, **text}, _audio(duration, timing, rng)


def _level(profile: Profile, index: int, n_sessions: int) -> float:
    """1.0 = the senior's usual level. Over the last `decline_sessions` it falls to `decline_to` within
    the first ~60% of them and stays there: a decline the norm notices (a slower one moves the usual
    level down with it, see voice_norm.py).
    """
    if profile.decline_sessions == 0:
        return 1.0
    start = n_sessions - profile.decline_sessions
    if index < start:
        return 1.0
    step = min(1.0, 1.6 * (index - start + 1) / profile.decline_sessions)
    return 1.0 - (1.0 - profile.decline_to) * step


def plan_sessions(
    profile: Profile,
    variants: dict[VoiceTask, list[VoiceTaskVariant]],
    weeks: int,
    today: date,
    tz: ZoneInfo,
) -> list[PlannedSession]:
    """The senior's weekly sessions, oldest first, with the variants in turns like the backend gives them
    (a skipped task does not move its rotation)."""
    rng = random.Random(profile.seed)
    weeks_ago = [w for w in range(weeks - 1, -1, -1) if w not in profile.skipped_weeks]
    n_sessions = len(weeks_ago)
    next_position = {task: 0 for task in TASK_ORDER}
    sessions = []

    for index, week in enumerate(weeks_ago):
        back = n_sessions - 1 - index
        level = _level(profile, index, n_sessions)
        local_day = today - timedelta(days=profile.last_days_ago + 7 * week)
        local_time = datetime.combine(local_day, time(profile.hour, rng.randint(0, 50)))
        completed_at = local_time.replace(tzinfo=tz).astimezone(timezone.utc)

        recordings = []
        for task in TASK_ORDER:
            variant = variants[task][next_position[task] % len(variants[task])]
            if profile.skipped_tasks.get(back) == task:
                recordings.append(PlannedRecording(variant=variant, uploaded=False))
                continue
            next_position[task] += 1

            bad = profile.bad_recordings.get(back) == task
            if task == VoiceTask.CTD:
                duration, features, audio = _description(profile, level, variant.params, rng, bad)
            else:
                duration, features, audio = _fluency(task, profile, level, variant.params, rng)
            recordings.append(
                PlannedRecording(
                    variant=variant,
                    quality_status=VoiceQualityStatus.BAD if bad else VoiceQualityStatus.OK,
                    quality_reason=f"speech {audio['speech_s']:.1f} s < {MIN_SPEECH_S:.0f} s" if bad else None,
                    duration_s=round(duration, 2),
                    features=features,
                    audio=audio,
                )
            )

        # The model's probability rises as the level falls; each task a bit around it
        probability = profile.probability + 1.25 * (1.0 - level) + rng.gauss(0, 0.035)
        probability = min(0.97, max(0.03, probability))
        for recording in recordings:
            if recording.uploaded:
                recording.task_probability = round(min(0.98, max(0.02, rng.gauss(probability, 0.06))), 4)
        sessions.append(PlannedSession(completed_at, recordings, round(probability, 4)))

    return sessions


# ============================================================
# THE DATABASE
# ============================================================


@dataclass
class SeedSummary:
    seniors: int = 0
    sessions: int = 0
    recordings: int = 0
    consents: int = 0


@dataclass
class _Rows:
    """The rows to insert, in an order that keeps every foreign key satisfied. Most of the voice
    models have no relationship() to their parent, so the session cannot order them by itself.
    """

    seniors: list = field(default_factory=list)
    # Consents and sessions: of the seniors
    of_seniors: list = field(default_factory=list)
    recordings: list = field(default_factory=list)
    # Features: of the recordings; scores: of the sessions
    results: list = field(default_factory=list)

    def stages(self) -> list[list]:
        return [self.seniors, self.of_seniors, self.recordings, self.results]


def _add_senior(
    rows: _Rows, caregiver: Caregiver, profile: Profile, sessions: list[PlannedSession], summary: SeedSummary
) -> None:
    senior_id = uuid.uuid4()
    first_start = sessions[0].completed_at - timedelta(minutes=12)
    rows.seniors.append(
        Senior(
            id=senior_id,
            caregiver_id=caregiver.id,
            first_name=profile.first_name,
            last_name=profile.last_name,
            sex=profile.sex,
            timezone=DEFAULT_TIMEZONE,
            paired_at=first_start - timedelta(days=3, hours=2),
        )
    )
    summary.seniors += 1

    # The consent is given just before the first exercise; after 6 months the app asks again,
    # at the next exercise
    granted_at = first_start - timedelta(minutes=3)
    for session in sessions:
        start = session.completed_at - timedelta(minutes=12)
        if start >= granted_at + CONSENT_VALIDITY:
            rows.of_seniors.append(_consent(senior_id, granted_at))
            summary.consents += 1
            granted_at = start - timedelta(minutes=3)
    rows.of_seniors.append(_consent(senior_id, granted_at))
    summary.consents += 1

    for session in sessions:
        session_id = uuid.uuid4()
        created_at = session.completed_at - timedelta(minutes=random.Random(session_id.int).randint(7, 14))
        processing_started_at = session.completed_at + timedelta(seconds=40)
        done_at = processing_started_at + timedelta(minutes=12)
        rows.of_seniors.append(
            VoiceSession(
                id=session_id,
                senior_id=senior_id,
                status=VoiceSessionStatus.DONE,
                created_at=created_at,
                completed_at=session.completed_at,
                attempts=1,
                processing_started_at=processing_started_at,
            )
        )
        summary.sessions += 1

        task_probabilities = {}
        uploaded_at = created_at
        for planned in session.recordings:
            recording_id = uuid.uuid4()
            if not planned.uploaded:
                # Created with the session, never uploaded: the senior skipped the task
                rows.recordings.append(VoiceRecording(id=recording_id, session_id=session_id, variant_id=planned.variant.id))
                continue
            uploaded_at = uploaded_at + timedelta(seconds=planned.duration_s + 45)
            rows.recordings.append(
                VoiceRecording(
                    id=recording_id,
                    session_id=session_id,
                    variant_id=planned.variant.id,
                    # Deleted by the voice-worker right after the session was processed
                    storage_path=None,
                    duration_s=planned.duration_s,
                    quality_status=planned.quality_status,
                    quality_reason=planned.quality_reason,
                    uploaded_at=min(uploaded_at, session.completed_at),
                    files_deleted_at=done_at,
                )
            )
            rows.results.append(
                VoiceFeatures(
                    recording_id=recording_id,
                    pipeline_version=PIPELINE_VERSION,
                    features=planned.features,
                    audio=planned.audio,
                    created_at=done_at,
                )
            )
            task_probabilities[planned.variant.task.value] = planned.task_probability
            summary.recordings += 1

        rows.results.append(
            VoiceScore(
                session_id=session_id,
                model_version=MODEL_VERSION,
                probability=session.probability,
                task_probabilities=task_probabilities,
                created_at=done_at,
            )
        )


def _consent(senior_id: uuid.UUID, granted_at: datetime) -> VoiceConsent:
    return VoiceConsent(
        senior_id=senior_id,
        consent_text_version=CONSENT_TEXT_VERSION,
        granted_at=granted_at,
        expires_at=granted_at + CONSENT_VALIDITY,
    )


async def _variants(db: AsyncSession) -> dict[VoiceTask, list[VoiceTaskVariant]]:
    variants: dict[VoiceTask, list[VoiceTaskVariant]] = {task: [] for task in TASK_ORDER}
    for variant in await db.scalars(
        select(VoiceTaskVariant).where(VoiceTaskVariant.active.is_(True)).order_by(VoiceTaskVariant.position)
    ):
        variants[variant.task].append(variant)
    return variants


async def seed_voice(
    db: AsyncSession, caregiver: Caregiver, weeks: int = DEFAULT_WEEKS, now: datetime | None = None
) -> SeedSummary:
    """Add the steady and the declining senior with their voice history to the caregiver."""
    variants = await _variants(db)
    missing = [task.value for task, of_task in variants.items() if not of_task]
    if missing:
        raise RuntimeError(f"No active task variants for {', '.join(missing)}: run the migrations first")

    tz = ZoneInfo(DEFAULT_TIMEZONE)
    today = (now or datetime.now(timezone.utc)).astimezone(tz).date()
    summary = SeedSummary()
    rows = _Rows()
    for profile in PROFILES:
        _add_senior(rows, caregiver, profile, plan_sessions(profile, variants, weeks, today, tz), summary)
    for stage in rows.stages():
        db.add_all(stage)
        await db.flush()

    await db.commit()
    return summary


def _seeded(caregiver: Caregiver):
    """The seniors this script adds to the caregiver, by name."""
    return and_(
        Senior.caregiver_id == caregiver.id,
        or_(*(and_(Senior.first_name == p.first_name, Senior.last_name == p.last_name) for p in PROFILES)),
    )


async def _main(email: str, weeks: int, replace: bool) -> int:
    async with AsyncSessionLocal() as db:
        caregiver = await db.scalar(select(Caregiver).where(Caregiver.email == email))
        if caregiver is None:
            print(f"No caregiver with email {email}. Sign in to the web panel with this account first.")
            return 1

        existing = list(await db.scalars(select(Senior).where(_seeded(caregiver))))
        if existing and not replace:
            names = ", ".join(f"{s.first_name} {s.last_name}" for s in existing)
            print(f"{email} already has {names}. Run with --replace to remove them (with all their data) and seed again.")
            return 1

        if existing:
            # Their consents, sessions, recordings, features and scores go too (ON DELETE CASCADE).
            # No audio is stored for seeded sessions, so the storage has nothing to clean up
            await db.execute(delete(Senior).where(_seeded(caregiver)))
            print(f"Removed {len(existing)} seeded senior(s) of {email}.")

        summary = await seed_voice(db, caregiver, weeks)

    print(
        f"Seeded {email}: {summary.seniors} seniors with {summary.sessions} voice sessions, "
        f"{summary.recordings} processed recordings and {summary.consents} consents."
    )
    return 0


def main() -> None:
    parser = argparse.ArgumentParser(description="Fill the database with voice exercise history for one caregiver.")
    parser.add_argument(
        "--caregiver-email",
        default=DEMO_CAREGIVER_EMAIL,
        help=f"account to fill (default: {DEMO_CAREGIVER_EMAIL})",
    )
    parser.add_argument(
        "--weeks",
        type=int,
        default=DEFAULT_WEEKS,
        help=f"weeks of history (default: {DEFAULT_WEEKS}; at least 14 for the decline to show)",
    )
    parser.add_argument(
        "--replace",
        action="store_true",
        help="remove the two seeded seniors with all their data first (other seniors stay)",
    )
    args = parser.parse_args()
    if args.weeks < MIN_WEEKS:
        parser.error(f"--weeks must be at least {MIN_WEEKS}: 5 sessions calibrate the norm, the decline takes 6 more")

    sys.exit(asyncio.run(_main(args.caregiver_email, args.weeks, args.replace)))


if __name__ == "__main__":
    main()
