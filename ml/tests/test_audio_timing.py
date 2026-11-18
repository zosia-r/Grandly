import math

import numpy as np
import pandas as pd
import pytest

from grandly_ml.audio import segments_seconds, snr_process2, snr_standard, speech_mask, vad_summary
from grandly_ml.features.acoustic import timing_features

SR = 16_000


def test_speech_mask():
    m = speech_mask(10, [(1, 3), (6, 8)])
    assert m.tolist() == [False, True, True, False, False, False, True, True, False, False]


def test_snr_standard_and_edge_cases():
    y = np.concatenate([np.full(100, 0.01), np.full(100, 0.1)]).astype(np.float32)
    mask = speech_mask(len(y), [(100, 200)])
    assert snr_standard(y, mask) == pytest.approx(20.0, abs=1e-4)
    assert math.isnan(snr_standard(y, np.zeros(len(y), bool)))
    assert math.isnan(snr_process2(y, np.ones(len(y), bool)))
    assert np.isfinite(snr_process2(y, mask))


def test_vad_summary_and_segments_seconds():
    y = np.zeros(4 * SR, dtype=np.float32)
    y[SR:2 * SR] = 0.1
    segments = [(SR, 2 * SR), (int(2.5 * SR), 3 * SR)]
    s = vad_summary(y, segments)
    assert s["n_speech_segments"] == 2
    assert s["speech_s"] == pytest.approx(1.5)
    assert s["pause_s"] == pytest.approx(2.5)
    assert s["leading_silence_s"] == pytest.approx(1.0)
    assert s["trailing_silence_s"] == pytest.approx(1.0)
    assert segments_seconds(segments) == [{"segment_idx": 0, "start_s": 1.0, "end_s": 2.0},
                                          {"segment_idx": 1, "start_s": 2.5, "end_s": 3.0}]
    assert math.isnan(vad_summary(y, [])["leading_silence_s"])


def test_timing_features():
    segs = pd.DataFrame({"start_s": [1.0, 2.1, 5.0], "end_s": [2.0, 3.0, 6.0]})
    f = timing_features(segs, n_words=10)
    assert f["a2_speech_onset_s"] == 1.0
    assert f["a2_speech_s"] == pytest.approx(2.9)
    assert f["a2_silence_ratio"] == pytest.approx(1 - 2.9 / 5)
    assert f["a2_n_pauses"] == 1                 # 0.1 s gap is below PAUSE_MIN_S
    assert f["a2_n_long_pauses"] == 0            # 2.0 s is not > LONG_PAUSE_S
    assert f["a2_pause_mean_s"] == pytest.approx(2.0)
    assert f["a2_speech_rate_wpm"] == pytest.approx(10 / (5 / 60))
    assert f["a2_articulation_rate_wps"] == pytest.approx(10 / 2.9)


def test_timing_features_without_speech():
    assert timing_features(None, 0) == {"a2_speech_s": 0.0}
    assert timing_features(pd.DataFrame({"start_s": [], "end_s": []}), 0) == {"a2_speech_s": 0.0}
