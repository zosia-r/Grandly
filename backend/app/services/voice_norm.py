"""The senior's personal norm (see ml/reports/caregiver_indicators.md): each metric is compared
with the senior's own usual level, never with other people or a fixed threshold.

Computed when the report is read, from the saved features and scores; nothing is stored.
Pure functions, no database.

Every metric is "higher = better", so the norm treats them all the same way.
"""

import enum
import math
from collections.abc import Callable, Mapping, Sequence
from dataclasses import dataclass
from statistics import median
from typing import Any

# The first values only teach the usual level (a full cycle of the 5 task variants)
CALIBRATION_SESSIONS = 5
# The usual level comes from at most this many previous values (3 cycles of variants)
WINDOW = 15
# Weight of the newest value in the smoothed one, so one worse day does not change the picture
EWMA_ALPHA = 0.4
# "Lower than usual": the smoothed value is this many robust standard deviations below the median...
LOWER_SPREADS = 1.5
# ...in this many values in a row
LOWER_STREAK = 3
# MAD -> standard deviation of a normal distribution
MAD_TO_SD = 1.4826
# With a few, very similar values the MAD can be 0: the spread is at least this part of the median
MIN_RELATIVE_SPREAD = 0.1


class NormState(str, enum.Enum):
    # Still learning the usual level; nothing is judged
    CALIBRATING = "CALIBRATING"
    USUAL = "USUAL"
    # Lower than usual for several sessions in a row
    LOWER = "LOWER"


@dataclass(frozen=True)
class NormPoint:
    """The norm at one value of a metric, in the metric's norm scale (see TaskMetric)."""

    value: float
    # Smoothed value up to and including this one
    ewma: float
    state: NormState
    # The usual level from the previous values; None while calibrating
    median: float | None = None
    # The band of the usual level: median ± LOWER_SPREADS robust standard deviations
    low: float | None = None
    high: float | None = None


def norm_points(values: Sequence[float]) -> list[NormPoint]:
    """The norm at every value of one metric, oldest first.

    `values` are only the valid values (good quality, defined), in the order of the sessions;
    a session without a value is left out by the caller, it neither breaks nor extends a streak.
    Each value is compared with the usual level of the values before it, not with itself.
    """
    points: list[NormPoint] = []
    ewma: float | None = None
    streak = 0

    for i, value in enumerate(values):
        ewma = value if ewma is None else EWMA_ALPHA * value + (1 - EWMA_ALPHA) * ewma

        if i < CALIBRATION_SESSIONS:
            points.append(NormPoint(value=value, ewma=ewma, state=NormState.CALIBRATING))
            continue

        history = values[max(0, i - WINDOW) : i]
        center = median(history)
        mad = median(abs(v - center) for v in history)
        spread = max(MAD_TO_SD * mad, MIN_RELATIVE_SPREAD * abs(center))
        low = center - LOWER_SPREADS * spread
        high = center + LOWER_SPREADS * spread

        streak = streak + 1 if ewma < low else 0
        state = NormState.LOWER if streak >= LOWER_STREAK else NormState.USUAL
        points.append(NormPoint(value=value, ewma=ewma, state=state, median=center, low=low, high=high))

    return points


def sessions_to_calibrate(n_values: int) -> int:
    """How many more valid values the metric needs before it is judged."""
    return max(0, CALIBRATION_SESSIONS - n_values)


# ============================================================
# METRICS
# ============================================================


OVERALL_MAX = 100.0


def overall_index(probability: float) -> float:
    """The overall fitness index, the main indicator: 0-100, higher = better, from the model's
    probability for the session. Its norm is computed like the task metrics' one.
    """
    return OVERALL_MAX * (1 - probability)


@dataclass(frozen=True)
class TaskMetric:
    """An indicator computed from one recording of a task.

    `value` turns the recording's features into the norm scale, where the task's variants are
    comparable; None when it is undefined. `scale` is the factor back to what the caregiver sees
    for that variant (e.g. the correct words expected for letter L), so the band of the norm can
    be drawn next to the raw values.
    """

    key: str
    task: str
    value: Callable[[Mapping[str, Any], Mapping[str, Any]], float | None]
    # None: the value is already in the caregiver's scale
    scale: Callable[[Mapping[str, Any]], float] | None = None
    # The norm-scale value is a part (0-1): the most the shown value can be is then the scale
    fraction: bool = False

    def scale_for(self, params: Mapping[str, Any]) -> float:
        return self.scale(params) if self.scale is not None else 1.0


def _number(features: Mapping[str, Any], key: str) -> float | None:
    value = features.get(key)
    if value is None or isinstance(value, bool):
        return None
    value = float(value)
    return value if math.isfinite(value) else None


def _correct_words(features: Mapping[str, Any], params: Mapping[str, Any]) -> float | None:
    """Correct words divided by the variant's expected yield: 11 words on L ≈ 12.6 on K."""
    n_correct = _number(features, "t1_n_correct")
    return None if n_correct is None else n_correct / params["relative_yield"]


def _info_units(features: Mapping[str, Any], params: Mapping[str, Any]) -> float | None:
    """Part of the picture's information units the senior named (the pictures have 10-22)."""
    n_info_units = _number(features, "t1_n_info_units")
    return None if n_info_units is None else n_info_units / len(params["info_units"])


def _speech_share(features: Mapping[str, Any], params: Mapping[str, Any]) -> float | None:
    """Part of the description that is speech, not silence (higher = better, as the others)."""
    silence = _number(features, "a2_silence_ratio")
    return None if silence is None else 1 - silence


def _yield(params: Mapping[str, Any]) -> float:
    return params["relative_yield"]


def _n_info_units(params: Mapping[str, Any]) -> float:
    return len(params["info_units"])


TASK_METRICS: tuple[TaskMetric, ...] = (
    TaskMetric(key="SFT.correct_words", task="SFT", value=_correct_words, scale=_yield),
    TaskMetric(key="PFT.correct_words", task="PFT", value=_correct_words, scale=_yield),
    TaskMetric(key="CTD.info_units", task="CTD", value=_info_units, scale=_n_info_units, fraction=True),
    TaskMetric(key="CTD.speech_share", task="CTD", value=_speech_share, fraction=True),
)
