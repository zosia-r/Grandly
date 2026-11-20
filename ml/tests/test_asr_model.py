import json
from pathlib import Path

import numpy as np
import pandas as pd
import pytest

from grandly_ml import config
from grandly_ml.asr import PromptLeakFilter, config_key, words_frame
from grandly_ml.textnorm import norm_word, normalize

RESULTS = Path(__file__).resolve().parents[1] / "results" / "05_models_info.json"


@pytest.fixture
def leak_filter():
    return PromptLeakFilter(config.VERBATIM_PROMPT_EN, config.FILLERS_EN | {"umm"}, config.LEAK_MIN_TRIGRAMS,
                            normalize=normalize, norm_word=norm_word)


def test_leak_filter_removes_prompt_run(leak_filter):
    words = pd.DataFrame({"word": ["The", "dog", "let", "me", "think,", "okay", "so", "cat"]})
    kept, n_runs = leak_filter.clean_words(words)
    assert n_runs == 1
    assert kept["word"].tolist() == ["The", "dog", "cat"]


def test_leak_filter_keeps_short_overlap(leak_filter):
    words = pd.DataFrame({"word": ["dog", "you", "know", "cat"]})
    kept, n_runs = leak_filter.clean_words(words)
    assert n_runs == 0 and len(kept) == 4


def test_leak_filter_span_includes_fillers_inside(leak_filter):
    tokens = "cat there is mm you know dog".split()
    assert leak_filter.leak_spans(tokens) == [(1, 5)]


def test_config_key():
    assert config_key(config.ASR_CONFIG, "large-v3", "float16") == "large-v3_float16_pyannote_on0.5_off0.363_ch30"


def test_words_frame():
    df = words_frame([{"word": "dog", "start": 1.0, "end": 1.4, "score": 0.9}])
    assert df.to_dict("records") == [{"word_idx": 0, "word": "dog", "start_s": 1.0, "end_s": 1.4, "score": 0.9}]


def test_config_matches_trained_model():
    info = json.loads(RESULTS.read_text(encoding="utf-8"))
    assert info["model_version"] == config.MODEL_VERSION
    assert info["features_version"] == config.FEATURES_VERSION
    assert info["asr"]["initial_prompt"] == config.VERBATIM_PROMPT_EN
    assert info["asr"]["verbatim_version"] == config.VERBATIM_VERSION


def test_group_robust_scaler_and_old_pickle(tmp_path):
    import joblib
    import __main__
    from grandly_ml.model import GroupRobustScaler, load_model

    X = pd.DataFrame({"f": [1.0, 2.0, 3.0, 10.0, 20.0, 30.0],
                      "gender": ["female"] * 3 + ["male"] * 3})
    scaler = GroupRobustScaler(["f"]).fit(X)
    Z = scaler.transform(X)
    assert Z[1, 0] == pytest.approx(0.0) and Z[4, 0] == pytest.approx(0.0)   # each gender centred on its median
    assert Z[2, 0] == pytest.approx(Z[5, 0])                                 # and scaled by its own IQR
    with_nan = scaler.transform(pd.DataFrame({"f": [np.nan], "gender": ["male"]}))
    assert np.isfinite(with_nan).all()                                       # median imputation (fitted on all rows)
    with pytest.raises(ValueError):
        scaler.transform(pd.DataFrame({"f": [1.0], "gender": ["other"]}))

    # file saved by 05_models before grandly_ml: the class pickled as __main__.GroupRobustScaler
    legacy = type("GroupRobustScaler", (GroupRobustScaler,), {"__module__": "__main__"})
    __main__.GroupRobustScaler = legacy
    try:
        obj = legacy(["f"]).fit(X)
        path = tmp_path / "model.joblib"
        joblib.dump(obj, path)
    finally:
        del __main__.GroupRobustScaler
    assert b"__main__" in path.read_bytes()

    loaded = load_model(path)
    assert type(loaded) is GroupRobustScaler
    assert np.allclose(loaded.transform(X), Z, equal_nan=True)
    assert not hasattr(__main__, "GroupRobustScaler")


def test_default_device_compute_type(monkeypatch):
    from grandly_ml.asr import default_device
    monkeypatch.delenv("VOICE_ASR_COMPUTE_TYPE", raising=False)
    assert default_device("cpu") == ("cpu", "int16", 1)         # voice-worker default (8 GB VM + swap)
    assert default_device("cuda") == ("cuda", "float16", 16)     # training
    monkeypatch.setenv("VOICE_ASR_COMPUTE_TYPE", "INT8 ")
    assert default_device("cpu") == ("cpu", "int8", 1)           # chosen in the worker's environment
    monkeypatch.setenv("VOICE_ASR_COMPUTE_TYPE", "float16")
    with pytest.raises(ValueError):
        default_device("cpu")
