"""The personal norm (pure functions, no database)."""

import math

import pytest

from app.services.voice_norm import (
    CALIBRATION_SESSIONS,
    LOWER_STREAK,
    TASK_METRICS,
    WINDOW,
    NormState,
    norm_points,
    overall_index,
    sessions_to_calibrate,
)

USUAL = [18, 17, 19, 18, 17, 18, 19, 17]

BY_KEY = {metric.key: metric for metric in TASK_METRICS}


def states(values):
    return [point.state for point in norm_points(values)]


# ============================================================
# CALIBRATION
# ============================================================

def test_no_values():
    assert norm_points([]) == []


def test_first_values_only_calibrate():
    points = norm_points([18, 2, 30, 1, 25])

    assert [point.state for point in points] == [NormState.CALIBRATING] * CALIBRATION_SESSIONS
    assert all(point.median is None and point.low is None and point.high is None for point in points)


def test_judged_from_the_value_after_calibration():
    points = norm_points(USUAL)

    assert points[CALIBRATION_SESSIONS - 1].state == NormState.CALIBRATING
    assert points[CALIBRATION_SESSIONS].state == NormState.USUAL
    # The usual level of the 5 values before it, not with itself
    assert points[CALIBRATION_SESSIONS].median == 18


@pytest.mark.parametrize(("n_values", "left"), [(0, 5), (3, 2), (5, 0), (12, 0)])
def test_sessions_to_calibrate(n_values, left):
    assert sessions_to_calibrate(n_values) == left


# ============================================================
# USUAL LEVEL
# ============================================================

def test_band_around_the_median():
    point = norm_points(USUAL)[-1]

    assert point.low < point.median < point.high
    assert point.median - point.low == pytest.approx(point.high - point.median)


def test_identical_values_still_have_a_band():
    # MAD = 0; the band is then at least a part of the median
    point = norm_points([10.0] * 6)[-1]

    assert point.low < 10 < point.high
    assert point.state == NormState.USUAL


def test_zero_median_does_not_fail():
    points = norm_points([0.0] * 8)

    assert points[-1].median == 0
    assert points[-1].state == NormState.USUAL


def test_usual_level_follows_only_recent_values():
    # A long time at 30, then a long time at 15: the usual level becomes 15
    points = norm_points([30.0] * 10 + [15.0] * WINDOW + [15.0])

    assert points[-1].median == 15


def test_ewma_smooths():
    points = norm_points([10.0, 20.0])

    assert points[0].ewma == 10
    assert 10 < points[1].ewma < 20


# ============================================================
# LOWER THAN USUAL
# ============================================================

def test_one_bad_day_is_not_lower():
    assert states(USUAL + [5])[-1] == NormState.USUAL


def test_lower_after_a_streak():
    result = states(USUAL + [6] * (LOWER_STREAK + 1))

    assert NormState.LOWER in result
    assert result[-1] == NormState.LOWER


def test_separate_bad_days_are_not_lower():
    result = states(USUAL + [6, 18, 18, 18, 6, 18, 18, 18])

    assert NormState.LOWER not in result


def test_recovery_ends_lower():
    result = states(USUAL + [6] * 4 + [19] * 4)

    assert NormState.LOWER in result
    assert result[-1] == NormState.USUAL


def test_higher_is_never_lower():
    assert set(states(USUAL + [40] * 6)) <= {NormState.CALIBRATING, NormState.USUAL}


# ============================================================
# METRICS
# ============================================================

@pytest.mark.parametrize(("probability", "index"), [(0.0, 100), (0.25, 75), (1.0, 0)])
def test_overall_index(probability, index):
    assert overall_index(probability) == pytest.approx(index)


def test_every_task_has_its_metrics():
    assert {metric.task for metric in TASK_METRICS} == {"SFT", "PFT", "CTD"}
    assert len(BY_KEY) == len(TASK_METRICS)


def test_correct_words_corrected_by_the_variant():
    metric = BY_KEY["PFT.correct_words"]
    letter_l = {"letter": "l", "time_limit_s": 60, "relative_yield": 0.87}

    value = metric.value({"t1_n_correct": 11}, letter_l)

    assert value == pytest.approx(11 / 0.87)
    # Back to what is expected on L
    assert value * metric.scale(letter_l) == pytest.approx(11)


def test_info_units_as_a_part_of_the_picture():
    metric = BY_KEY["CTD.info_units"]
    picture = {"info_units": {f"unit_{i}": ["x"] for i in range(20)}}

    assert metric.value({"t1_n_info_units": 14}, picture) == pytest.approx(0.7)
    assert metric.scale(picture) == 20


def test_speech_share_is_higher_better():
    metric = BY_KEY["CTD.speech_share"]

    assert metric.value({"a2_silence_ratio": 0.28}, {}) == pytest.approx(0.72)
    # Already in the caregiver's scale
    assert metric.scale is None


@pytest.mark.parametrize("missing", [{}, {"t1_n_correct": None}, {"t1_n_correct": math.nan}])
def test_undefined_feature_has_no_value(missing):
    assert BY_KEY["SFT.correct_words"].value(missing, {"relative_yield": 1.0}) is None
