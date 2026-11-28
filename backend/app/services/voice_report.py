"""The caregiver's report of the voice exercise: the indicators of every session with the
senior's personal norm (see voice_norm.py and ml/reports/caregiver_indicators.md).

The norm is computed here, from all the senior's sessions, whatever period is shown.
The model's probability is never returned, only the overall fitness index made from it.
"""

from dataclasses import dataclass
from datetime import date
from uuid import UUID
from zoneinfo import ZoneInfo

from fastapi import HTTPException, status
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.models.caregiver import Caregiver
from app.models.voice import (
    VoiceFeatures,
    VoiceQualityStatus,
    VoiceRecording,
    VoiceScore,
    VoiceSession,
    VoiceSessionStatus,
    VoiceTask,
)
from app.schemas.voice import (
    VoiceMetricSummary,
    VoiceMetricValue,
    VoiceReportResponse,
    VoiceReportSession,
    VoiceReportTask,
)
from app.services.senior_service import get_own_senior
from app.services.voice_norm import (
    OVERALL_MAX,
    TASK_METRICS,
    NormPoint,
    NormState,
    norm_points,
    overall_index,
    sessions_to_calibrate,
)
from app.services.voice_service import get_consent_status

OVERALL_KEY = "OVERALL.index"

# Closed sessions; CREATED / UPLOADING are still on the phone, EXPIRED ones have no recording
REPORTED_STATUSES = (
    VoiceSessionStatus.QUEUED,
    VoiceSessionStatus.PROCESSING,
    VoiceSessionStatus.DONE,
    VoiceSessionStatus.FAILED,
)

TASK_ORDER = {VoiceTask.SFT: 0, VoiceTask.PFT: 1, VoiceTask.CTD: 2}

# Enough for the chart; the norm-scale values are not exact anyway
DECIMALS = 4


@dataclass(frozen=True)
class _Value:
    """A valid value of an indicator in one session, before its norm is known."""

    session_id: UUID
    # In the norm scale (variants comparable)
    value: float
    # Back to what the caregiver sees for the session's variant
    scale: float
    max: float | None = None


async def get_voice_report(
    db: AsyncSession,
    senior_id: UUID,
    caregiver: Caregiver,
    date_from: date | None,
    date_to: date | None,
) -> VoiceReportResponse:
    """The senior's sessions completed on days in [date_from, date_to] (both inclusive, in the
    senior's timezone, open-ended when not given), oldest first, with the indicators and the norm.

    Only for the senior's caregiver; anyone else gets 404.
    """
    if date_from is not None and date_to is not None and date_to < date_from:
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_CONTENT,
            detail="to must not be before from",
        )

    senior = await get_own_senior(db, senior_id, caregiver.id)

    sessions = list(
        await db.scalars(
            select(VoiceSession)
            .where(
                VoiceSession.senior_id == senior.id,
                VoiceSession.status.in_(REPORTED_STATUSES),
                VoiceSession.completed_at.is_not(None),
            )
            .options(selectinload(VoiceSession.recordings).selectinload(VoiceRecording.variant))
            .order_by(VoiceSession.completed_at)
        )
    )
    recordings = {
        session.id: sorted(
            (recording for recording in session.recordings if recording.uploaded_at is not None),
            key=lambda recording: TASK_ORDER[recording.variant.task],
        )
        for session in sessions
    }
    features = await _features(db, [r.id for rs in recordings.values() for r in rs])
    scores = {
        score.session_id: score
        for score in await db.scalars(
            select(VoiceScore).where(VoiceScore.session_id.in_([session.id for session in sessions]))
        )
    }

    # The valid values of every indicator, oldest first
    series: dict[str, list[_Value]] = {OVERALL_KEY: []} | {metric.key: [] for metric in TASK_METRICS}
    for session in sessions:
        uploaded = recordings[session.id]
        score = scores.get(session.id)
        if score is not None and _full_session(uploaded):
            series[OVERALL_KEY].append(
                _Value(session.id, overall_index(score.probability), scale=1.0, max=OVERALL_MAX)
            )

        for recording in uploaded:
            recording_features = features.get(recording.id)
            if recording.quality_status != VoiceQualityStatus.OK or recording_features is None:
                continue
            variant = recording.variant
            for metric in TASK_METRICS:
                if metric.task != variant.task.value:
                    continue
                value = metric.value(recording_features, variant.params)
                if value is None:
                    continue
                scale = metric.scale_for(variant.params)
                series[metric.key].append(
                    _Value(session.id, value, scale, max=scale if metric.fraction else None)
                )

    # The norm at every value, by indicator and session
    norms: dict[str, dict[UUID, VoiceMetricValue]] = {}
    summary = []
    for key, values in series.items():
        points = norm_points([value.value for value in values])
        norms[key] = {value.session_id: _metric_value(key, value, point) for value, point in zip(values, points)}
        summary.append(
            VoiceMetricSummary(
                key=key,
                task=None if key == OVERALL_KEY else _task_of(key),
                state=points[-1].state if points else NormState.CALIBRATING,
                sessions_to_calibrate=sessions_to_calibrate(len(points)),
            )
        )

    timezone = ZoneInfo(senior.timezone)
    reported = []
    for session in sessions:
        day = session.completed_at.astimezone(timezone).date()
        if (date_from is not None and day < date_from) or (date_to is not None and day > date_to):
            continue
        reported.append(
            VoiceReportSession(
                id=session.id,
                status=session.status,
                completed_at=session.completed_at,
                overall=norms[OVERALL_KEY].get(session.id),
                tasks=[
                    VoiceReportTask(
                        task=recording.variant.task,
                        variant_code=recording.variant.code,
                        quality_status=recording.quality_status,
                        metrics=[
                            norms[metric.key][session.id]
                            for metric in TASK_METRICS
                            if metric.task == recording.variant.task.value and session.id in norms[metric.key]
                        ],
                    )
                    for recording in recordings[session.id]
                ],
            )
        )

    consent = await get_consent_status(db, senior)
    return VoiceReportResponse(consent=consent.state, summary=summary, sessions=reported)


async def _features(db: AsyncSession, recording_ids: list[UUID]) -> dict[UUID, dict]:
    """The newest features of every recording that has them."""
    newest: dict[UUID, dict] = {}
    for row in await db.scalars(
        select(VoiceFeatures)
        .where(VoiceFeatures.recording_id.in_(recording_ids))
        .order_by(VoiceFeatures.created_at)
    ):
        newest[row.recording_id] = row.features
    return newest


def _full_session(uploaded: list[VoiceRecording]) -> bool:
    """Whether the model's result for the session counts: every task recorded, all of good quality.

    The model fills a missing task in with the training medians, which moves the result for a
    reason that is not the senior's; a recording of bad quality makes it unreliable too.
    """
    return {recording.variant.task for recording in uploaded} == set(VoiceTask) and all(
        recording.quality_status == VoiceQualityStatus.OK for recording in uploaded
    )


def _task_of(key: str) -> VoiceTask:
    return VoiceTask(key.split(".", 1)[0])


def _metric_value(key: str, value: _Value, point: NormPoint) -> VoiceMetricValue:
    """The value and its norm band, back in what the caregiver sees for the session's variant.
    The band is cut to the values the indicator can have (0 to its max).
    """

    def shown(x: float | None) -> float | None:
        if x is None:
            return None
        x = max(0.0, x * value.scale)
        if value.max is not None:
            x = min(x, value.max)
        return round(x, DECIMALS)

    return VoiceMetricValue(
        key=key,
        value=shown(value.value),
        max=value.max,
        state=point.state,
        usual=shown(point.median),
        low=shown(point.low),
        high=shown(point.high),
    )
