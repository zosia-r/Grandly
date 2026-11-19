"""Does grandly_ml reproduce the saved features of 01–04 (English, PROCESS-2)? Run on the server from zpi/ml:

    python scripts/check_grandly_ml.py               # features + final model
    python scripts/check_grandly_ml.py --audio 20    # VAD + A1 on 20 recordings instead of 5
    python scripts/check_grandly_ml.py --model-only  # only the final model

Features: compares with data/processed/*.parquet. T1 embedding features (clusters, similarity, informativeness)
are skipped – they need the sentence-transformers model.
Final model: SessionModel (models/model_v1.1.0.joblib) on the saved verbatim features of the TEST participants
must give the TEST predictions of 05 (models/test_predictions.parquet, column "final").
Prints counts only, no participant IDs.
"""
import argparse
import json
from pathlib import Path

import numpy as np
import pandas as pd

from grandly_ml.config import FILLERS_EN, SEM_THRESHOLD
from grandly_ml.audio import load_standardized, run_vad, vad_summary
from grandly_ml.features.acoustic import egemaps_extractor, egemaps_file, timing_features
from grandly_ml.features.text import (EnglishRules, common_features, ctd_features, ensure_nltk_data,
                                      fluency_features, tokens_asr, tokens_manual)
from grandly_ml.model import TASKS, SessionModel

ML_DIR = Path(__file__).resolve().parents[1]
PROC_DIR = ML_DIR / "data" / "processed"
KEY = ["participant_id", "task"]
EMBEDDING_COLS = {"t1_n_switches", "t1_mean_cluster_size", "t1_mean_consecutive_similarity", "t1_informativeness"}


def compare(name: str, expected: pd.DataFrame, actual: pd.DataFrame, cols: list[str]) -> bool:
    exp, act = expected.sort_index(), actual.sort_index()
    assert exp.index.equals(act.index), f"{name}: different rows"
    bad = {c: int((~np.isclose(exp[c].astype(float), act[c].astype(float), rtol=1e-6, atol=1e-9, equal_nan=True)).sum())
           for c in cols}
    bad = {c: n for c, n in bad.items() if n}
    print(f"{name}: {len(exp)} rows, {len(cols)} columns –", "IDENTICAL" if not bad else f"DIFFERENT {bad}")
    return not bad


def check_features(n_audio: int) -> bool:
    recordings = pd.read_parquet(PROC_DIR / "recordings.parquet")
    usage = pd.read_parquet(PROC_DIR / "recording_usage.parquet")
    vad_segments = pd.read_parquet(PROC_DIR / "vad_segments.parquet")
    asr = pd.read_parquet(PROC_DIR / "asr_transcripts.parquet")
    asr_words = pd.read_parquet(PROC_DIR / "asr_words.parquet")
    feat_audio = pd.read_parquet(PROC_DIR / "features_audio.parquet").set_index(KEY)
    feat_text = pd.read_parquet(PROC_DIR / "features_text.parquet")
    feat_info = json.loads((PROC_DIR / "features_info.json").read_text(encoding="utf-8"))
    same_threshold = feat_info["params"]["sem_cluster_threshold"] == SEM_THRESHOLD
    print("SEM_THRESHOLD:", "IDENTICAL" if same_threshold else "DIFFERENT")

    recs = recordings.merge(usage, on=KEY).merge(asr[KEY + ["asr_text"]], on=KEY, how="left")
    words_by_rec = {k: g.sort_values("word_idx") for k, g in asr_words.groupby(KEY)}
    vad_by_rec = {k: g.sort_values("start_s") for k, g in vad_segments.groupby(KEY)}
    audio_recs = recs[recs["use_audio"]]
    ok = same_threshold

    # A2
    a2_cols = [c for c in feat_audio.columns if c.startswith("a2_")]
    a2 = pd.DataFrame([{"participant_id": r.participant_id, "task": r.task,
                        **timing_features(vad_by_rec.get((r.participant_id, r.task)),
                                          len(words_by_rec.get((r.participant_id, r.task), [])))}
                       for r in audio_recs.itertuples()]).set_index(KEY).reindex(columns=a2_cols)
    ok &= compare("A2 timing", feat_audio[a2_cols], a2, a2_cols)

    # T1 without embeddings
    ensure_nltk_data()
    rules = EnglishRules()
    rows = []
    for r in recs.itertuples():
        sources = {}
        if r.use_text:
            sources["manual"] = (tokens_manual(r.text_norm), r.text_patient)
        if r.use_audio:
            sources["asr"] = (tokens_asr(words_by_rec.get((r.participant_id, r.task)), rules.norm_word), r.asr_text)
        for src, (tokens, cased) in sources.items():
            row = {"participant_id": r.participant_id, "task": r.task, "source": src,
                   **common_features(tokens, with_fillers=src == "manual", fillers=FILLERS_EN)}
            row |= (fluency_features(tokens, r.task, rules)[0] if r.task in ("SFT", "PFT")
                    else ctd_features(tokens, cased, r.duration_s, rules))
            rows.append(row)
    t1_cols = [c for c in feat_text.columns if c.startswith("t1_") and c not in EMBEDDING_COLS]
    t1 = pd.DataFrame(rows).set_index(KEY + ["source"]).reindex(columns=t1_cols)
    ok &= compare("T1 text (no embeddings)", feat_text.set_index(KEY + ["source"])[t1_cols], t1, t1_cols)

    # VAD summary + A1 on a few recordings
    sample = audio_recs.sample(n=min(n_audio, len(audio_recs)), random_state=0)
    vad_cols = ["n_speech_segments", "speech_s", "pause_s", "leading_silence_s", "trailing_silence_s",
                "snr_process2_db", "snr_std_db"]
    a1_cols = [c for c in feat_audio.columns if c.startswith("a1_")]
    smile = egemaps_extractor()
    vad_rows, a1_rows = [], []
    for r in sample.itertuples():
        y, _ = load_standardized(ML_DIR / r.audio_path)
        vad_rows.append({"participant_id": r.participant_id, "task": r.task, **vad_summary(y, run_vad(y))})
        a1_rows.append({"participant_id": r.participant_id, "task": r.task, **egemaps_file(smile, ML_DIR / r.audio_path_std)})
    expected_vad = sample.set_index(KEY)[vad_cols]
    ok &= compare("VAD summary", expected_vad, pd.DataFrame(vad_rows).set_index(KEY)[vad_cols], vad_cols)
    ok &= compare("A1 eGeMAPS", feat_audio.loc[expected_vad.index, a1_cols],
                  pd.DataFrame(a1_rows).set_index(KEY)[a1_cols], a1_cols)
    return ok


def check_final_model() -> bool:
    """SessionModel on the features 05 used (verbatim T1, verbatim A2, eGeMAPS) = the saved TEST predictions."""
    sm = SessionModel.load()
    preds = pd.read_parquet(PROC_DIR / "models" / "test_predictions.parquet")
    gender = pd.read_parquet(PROC_DIR / "participants.parquet").set_index("participant_id")["gender"]
    a1 = pd.read_parquet(PROC_DIR / "features_audio.parquet").set_index(KEY)
    a2 = pd.read_parquet(PROC_DIR / "features_audio_verbatim.parquet").set_index(KEY)
    t1 = pd.read_parquet(PROC_DIR / "features_text_verbatim.parquet").set_index(KEY)
    diffs, n_tasks = [], []
    for pid, expected in zip(preds["participant_id"], preds["final"]):
        recs = {}
        for task in TASKS:
            if (pid, task) not in a1.index:
                continue
            feats = {c: v for c, v in a1.loc[(pid, task)].items() if c.startswith("a1_")}
            if (pid, task) in a2.index:
                feats |= {c: v for c, v in a2.loc[(pid, task)].items() if c.startswith("a2_")}
            if (pid, task) in t1.index:
                feats |= {c: v for c, v in t1.loc[(pid, task)].items() if c.startswith("t1_")}
            recs[task] = feats
        out = sm.predict(recs, gender[pid])
        assert set(out["task_probabilities"]) == set(recs) and all(0 <= p <= 1 for p in out["task_probabilities"].values())
        diffs.append(abs(out["probability"] - expected))
        n_tasks.append(len(recs))
    same = max(diffs) < 1e-9
    print(f"Final model on TEST: {len(diffs)} sessions ({ {int(k): int(v) for k, v in pd.Series(n_tasks).value_counts().items()} } by number of tasks), "
          f"max |diff| = {max(diffs):.1e} –", "IDENTICAL" if same else "DIFFERENT")
    return same


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--audio", type=int, default=5, help="recordings for the VAD + A1 check")
    parser.add_argument("--model-only", action="store_true", help="only the final model check")
    args = parser.parse_args()
    ok = True if args.model_only else check_features(args.audio)
    ok &= check_final_model()
    print("ALL IDENTICAL" if ok else "DIFFERENCES FOUND")
    raise SystemExit(0 if ok else 1)
