import math

import numpy as np
import pytest
import soundfile as sf

from grandly_ml.features.polish import PolishRules
from grandly_ml.model import SessionModel, TASKS
from grandly_ml.pipeline import QUALITY_BAD, QUALITY_OK, FeatureModels, Recording, VoicePipeline, json_safe

pytest.importorskip("pyloudnorm")

SR = 16_000
FAKE = {"psy": "pies", "koty": "kot", "kot": "kot", "pies": "pies", "ciastka": "ciastko", "koń": "koń"}


def fake_readings(word):
    return ((FAKE.get(word, word), "subst" if word in FAKE else "ign", False),)


def rules_for(task, params):
    return PolishRules.for_variant(task, params, readings=fake_readings)


def word(w, start):
    return {"word": w, "start": start, "end": start + 0.4, "score": 0.9}


def embed(texts):
    v = np.array([[1.0, float(len(t))] for t in texts])
    return v / np.linalg.norm(v, axis=1, keepdims=True)


def make_pipeline(words, segments, calls=None):
    """Stand-ins for the models; `calls` records which loader ran when, and the ASR input sample rate."""
    calls = calls if calls is not None else {}
    calls.setdefault("order", [])

    def load_recognizer():
        calls["order"].append("load whisper")

        def recognize(path):
            calls["asr_sr"] = sf.info(path).samplerate
            calls["order"].append("recognize")
            return {"words": words}
        return recognize

    def load_aligner():
        calls["order"].append("load aligner")

        def align(recognized):
            calls["order"].append("align")
            return {"text": " ".join(w["word"] for w in recognized["words"]), "n_segments": 1,
                    "words": recognized["words"]}
        return align

    def load_features():
        calls["order"].append("load features")
        return FeatureModels(vad=lambda y: segments, egemaps=lambda path: {"a1_loudness_sma3_amean": 0.5}, embed=embed)

    return VoicePipeline(load_recognizer, load_aligner, load_features, rules_for=rules_for)


@pytest.fixture
def wav(tmp_path):
    t = np.arange(10 * SR) / SR
    y = (0.1 * np.sin(2 * np.pi * 220 * t)).astype(np.float32)
    path = tmp_path / "rec.wav"
    sf.write(path, y, SR, subtype="PCM_16")
    return path


SEGMENTS = [(1 * SR, 4 * SR), (5 * SR, 9 * SR)]   # 7 s of speech


def test_sft_recording(wav):
    calls = {}
    words = [word("Yyy,", 1.0), word("psy,", 1.5), word("koty,", 3.0), word("no", 5.0), word("dobrze,", 5.3),
             word("więc,", 5.6), word("ja", 5.9), word("ja", 6.1), word("chyba", 6.3), word("koń.", 7.0)]
    p = make_pipeline(words, SEGMENTS, calls)
    res = p.process(wav, "SFT", {"lexicon": ["pies", "kot", "koń"]})
    f = res.features
    assert calls["asr_sr"] == SR                          # ASR reads the standardised 16 kHz file
    assert res.quality_status == QUALITY_OK and res.quality_reason is None
    assert f["t1_n_correct"] == 3                         # psy, koty, koń; the prompt run is removed
    assert f["t1_n_other_words"] == 0
    assert f["t1_n_fillers"] == 1 and f["t1_n_words"] == 3
    assert f["a2_speech_rate_wpm"] == pytest.approx(3 / (8 / 60))   # verbatim words without fillers, VAD window 8 s
    assert f["a2_n_pauses"] == 1
    assert f["a1_loudness_sma3_amean"] == 0.5
    assert {"t1_n_switches", "t1_mean_cluster_size", "t1_mean_consecutive_similarity"} <= set(f)
    assert res.audio["speech_s"] == pytest.approx(7.0)
    assert res.pipeline_version == "pl-1.0.0"
    assert VoicePipeline(None, None, None, version="pl-1.0.0-int8").version == "pl-1.0.0-int8"


def test_pft_and_ctd_recordings(wav):
    words = [word("kot", 1.0), word("kota", 2.0), word("koń", 3.0)]
    pft = make_pipeline(words, SEGMENTS).process(wav, "PFT", {"letter": "k"})
    assert pft.features["t1_n_correct"] == 2              # kota: unknown to the fake dictionary
    ctd_words = [word("Chłopiec", 1.0), word("bierze", 1.5), word("ciastka.", 2.0)]
    ctd = make_pipeline(ctd_words, SEGMENTS).process(
        wav, "CTD", {"info_units": {"ciastko": ["ciastko"]}, "reference": "Chłopiec bierze ciastka."})
    assert ctd.features["t1_n_info_units"] == 1
    assert 0 < ctd.features["t1_informativeness"] <= 1


def test_too_little_speech_is_bad(wav):
    res = make_pipeline([], [(SR, 2 * SR)]).process(wav, "PFT", {"letter": "k"})
    assert res.quality_status == QUALITY_BAD and "speech 1.0 s" in res.quality_reason
    assert res.features["t1_n_correct"] == 0


def test_session_runs_one_model_at_a_time(wav):
    calls, stages = {}, []
    p = make_pipeline([word("kot", 1.0), word("koń", 3.0)], SEGMENTS, calls)
    p.on_stage = stages.append
    session = [Recording(wav, "SFT", {"lexicon": ["kot", "koń"]}, "sft"), Recording(wav, "PFT", {"letter": "k"}, "pft"),
               Recording(wav, "CTD", {"info_units": {"kot": ["kot"]}, "reference": "Kot."}, "ctd")]
    results = p.process_session(session)
    assert calls["order"] == ["load whisper"] + ["recognize"] * 3 + ["load aligner"] + ["align"] * 3 + ["load features"]
    assert [r.features["t1_n_correct"] for r in results[:2]] == [2, 2]
    assert results[2].features["t1_n_info_units"] == 1
    assert stages[:2] == ["standardised", "Whisper loaded"] and "Whisper freed" in stages
    assert stages.index("Whisper freed") < stages.index("aligner loaded") < stages.index("aligner freed")
    with pytest.raises(ValueError):
        p.process_session([Recording(wav, "XYZ", {})])


def test_rules_are_cached(wav):
    p = make_pipeline([], SEGMENTS)
    assert p.rules("PFT", {"letter": "k"}, cache_key="v1") is p.rules("PFT", {"letter": "m"}, cache_key="v1")


def test_session_model_on_pipeline_features(wav):
    from grandly_ml.model import MODEL_PATH
    if not MODEL_PATH.exists():
        pytest.skip("models/model_v1.1.0.joblib missing")
    words = [word("kot", 1.0), word("koń", 3.0)]
    recs = {task: json_safe(make_pipeline(words, SEGMENTS).process(wav, task, params).features)
            for task, params in [("SFT", {"lexicon": ["kot", "koń"]}), ("PFT", {"letter": "k"}),
                                 ("CTD", {"info_units": {"kot": ["kot"]}, "reference": "Kot."})]}
    out = SessionModel.load().predict(recs, "FEMALE")
    assert 0 < out["probability"] < 1 and set(out["task_probabilities"]) == set(TASKS)


def test_json_safe():
    out = json_safe({"a": np.float64(1.5), "b": float("nan"), "c": np.int64(3), "d": math.inf, "e": "x"})
    assert out == {"a": 1.5, "b": None, "c": 3, "d": None, "e": "x"}
    assert type(out["a"]) is float and type(out["c"]) is int


def test_loaded_close_drops_the_model():
    from grandly_ml.pipeline import Loaded
    model = object()
    loaded = Loaded(lambda m, x: (m, x), model)
    assert loaded(1) == (model, 1)
    loaded.close()
    assert loaded.models == []
    with pytest.raises(RuntimeError):
        loaded(1)


def test_models_are_closed_when_a_recording_fails(wav):
    from grandly_ml.pipeline import Loaded

    def fail(model, path):
        raise OSError("broken file")

    whisper = Loaded(fail, object())
    p = VoicePipeline(lambda: whisper, lambda: None, lambda: None, rules_for=rules_for)
    with pytest.raises(OSError):
        p.process(wav, "PFT", {"letter": "k"})
    assert whisper.models == []                      # Whisper freed although the session failed
