"""How much does a lower Whisper precision on the CPU (int16, int8) change the transcripts, the features and the
final model, compared with float32 and with the training (GPU float16)? Run on the server from zpi/ml
(about 20-40 min per precision for 15 participants):

    python scripts/compare_asr_precision.py            # the precisions without a saved run (each in its own process) + summary
    python scripts/compare_asr_precision.py --rerun    # all precisions again
    python scripts/compare_asr_precision.py --n 30     # more participants (with --rerun)
    python scripts/compare_asr_precision.py --summary  # only rebuild the summary from saved runs

All precisions use batch_size 16 and all models loaded at once (as in the first run), so their times and RAM
compare with each other; the worker setting (stages, batch 1) is measured by scripts/measure_memory.py.

Same participants for both: TRAIN only (TEST stays untouched), equal numbers of HC / MCI / dementia, all 3
recordings with a manual transcript. English pipeline exactly as in training (03b + 04: verbatim prompt, leakage
filter, EnglishRules), so the only difference from the training features is the ASR precision.
Reference = the saved training features (GPU, float16).

Output:
    data/processed/asr_precision/   per recording, with transcripts – server only (participant data)
    results/asr_precision.json      aggregates only, no IDs or text – can be committed
    results/asr_precision.md        the same as tables
"""
import argparse
import json
import os
import subprocess
import sys
import time
from datetime import datetime, timezone
from importlib.metadata import version
from pathlib import Path

import numpy as np
import pandas as pd

ML_DIR = Path(__file__).resolve().parents[1]
PROC_DIR = ML_DIR / "data" / "processed"
OUT_DIR = PROC_DIR / "asr_precision"
RESULTS = ML_DIR / "results"
KEY = ["participant_id", "task"]
TASKS = ["SFT", "PFT", "CTD"]
GROUPS = ["HC", "MCI", "Dementia"]
COMPUTE_TYPES = ["float32", "int16", "int8"]
REFERENCE = "gpu_float16"   # the training features


def mem_gb() -> dict:
    s = dict(line.split(":", 1) for line in open("/proc/self/status") if line.startswith(("VmRSS", "VmHWM")))
    return {k: round(int(v.split()[0]) / 1024 ** 2, 2) for k, v in s.items()}


def sample_participants(n: int, seed: int) -> pd.DataFrame:
    """TRAIN participants with 3 usable recordings and manual transcripts, n // 3 per diagnosis group."""
    participants = pd.read_parquet(PROC_DIR / "participants.parquet")
    recs = pd.read_parquet(PROC_DIR / "recordings.parquet").merge(
        pd.read_parquet(PROC_DIR / "recording_usage.parquet"), on=KEY)
    ok = recs[recs["use_audio"] & recs["use_text"] & (recs["text_norm"].fillna("").str.len() > 0)]
    complete = ok.groupby("participant_id")["task"].nunique().loc[lambda s: s == 3].index
    pool = participants[(participants["Split"] == "TRAIN") & participants["participant_id"].isin(complete)]
    per_group = max(n // len(GROUPS), 1)
    picks = [g.sample(n=min(per_group, len(g)), random_state=seed)
             for _, g in pool.groupby("diagnosis_group") if len(g)]
    return pd.concat(picks).sort_values("participant_id").reset_index(drop=True)


# ------------------------------------------------------------------ one precision (own process)
def run(compute_type: str, n: int, seed: int) -> None:
    from grandly_ml.asr import PromptLeakFilter, load_aligner, load_asr, transcribe, words_frame
    from grandly_ml.config import (ASR_CONFIG, ASR_LANGUAGE_EN, EMBED_MODEL, FILLERS_EN, LEAK_MIN_TRIGRAMS,
                                   SEM_THRESHOLD, VERBATIM_PROMPT_EN)
    from grandly_ml.features.acoustic import timing_features
    from grandly_ml.features.text import (CTD_REFERENCE, EnglishRules, common_features, consecutive_similarities,
                                          ctd_features, ensure_nltk_data, fluency_features, make_embed,
                                          sequence_features, text_embedding, tokens_asr)
    from grandly_ml.textnorm import norm_word, normalize

    device = "cpu"
    sample = sample_participants(n, seed)
    recs = pd.read_parquet(PROC_DIR / "recordings.parquet").set_index(KEY)
    vad = {k: g.sort_values("start_s") for k, g in pd.read_parquet(PROC_DIR / "vad_segments.parquet").groupby(KEY)}

    t0 = time.time()
    asr_model = load_asr(ASR_CONFIG, device, compute_type, language=ASR_LANGUAGE_EN, initial_prompt=VERBATIM_PROMPT_EN)
    aligner = load_aligner(device, ASR_LANGUAGE_EN)
    load_asr_s = time.time() - t0
    mem_after_asr = mem_gb()
    ensure_nltk_data()
    rules = EnglishRules()
    embed = make_embed(EMBED_MODEL, device)
    fillers_like = FILLERS_EN | {"umm"}
    leak = PromptLeakFilter(VERBATIM_PROMPT_EN, fillers_like, LEAK_MIN_TRIGRAMS, normalize=normalize, norm_word=norm_word)
    ref = embed([CTD_REFERENCE])[0]
    print(f"[{compute_type}] models loaded in {load_asr_s:.0f} s, RAM {mem_after_asr}", flush=True)

    rows = []
    for i, (pid, task) in enumerate([(p, t) for p in sample["participant_id"] for t in TASKS]):
        r = recs.loc[(pid, task)]
        t = time.time()
        res = transcribe(ML_DIR / r["audio_path_std"], asr_model, aligner, device, chunk_size=ASR_CONFIG["chunk_size"],
                         batch_size=16, language=ASR_LANGUAGE_EN)
        asr_s = time.time() - t
        words, n_leak = leak.clean_words(words_frame(res["words"]))
        text = " ".join(str(w).strip() for w in words["word"])
        tokens = tokens_asr(words, norm_word)
        feats = common_features(tokens, with_fillers=True, fillers=FILLERS_EN)
        if task in ("SFT", "PFT"):
            fl, items = fluency_features(tokens, task, rules)
            seq = [t_["w"] for t_ in items]
            vocab = sorted(set(seq))
            emb = dict(zip(vocab, embed([w.replace("_", " ") for w in vocab]))) if vocab else {}
            feats |= fl | sequence_features(seq, consecutive_similarities(seq, emb), task, SEM_THRESHOLD)
        else:
            feats |= ctd_features(tokens, text, r["duration_s"], rules)
            v = text_embedding([t_["w"] for t_ in tokens if t_["w"] not in FILLERS_EN], embed)
            feats["t1_informativeness"] = float(v @ ref) if v is not None else np.nan
        feats |= timing_features(vad.get((pid, task)), sum(t_["w"] not in FILLERS_EN for t_ in tokens))
        rows.append({"participant_id": pid, "task": task, "asr_s": asr_s, "total_s": time.time() - t,
                     "audio_s": r["duration_s"], "leak_runs": n_leak, "text_norm": normalize(text), **feats})
        print(f"[{compute_type}] {i + 1}/{len(sample) * 3} {task} {asr_s:.0f} s", flush=True)

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    pd.DataFrame(rows).to_parquet(OUT_DIR / f"{compute_type}_recordings.parquet", index=False)
    run_info = {"compute_type": compute_type, "device": device, "cores": os.cpu_count(), "load_s": round(load_asr_s, 1),
                "ram_after_asr_load_gb": mem_after_asr["VmRSS"], "ram_end_gb": mem_gb()["VmRSS"],
                "ram_peak_gb": mem_gb()["VmHWM"], "n_participants": len(sample), "seed": seed}
    (OUT_DIR / f"{compute_type}_run.json").write_text(json.dumps(run_info, indent=2), encoding="utf-8")
    print(f"[{compute_type}] done: {run_info}", flush=True)


# ------------------------------------------------------------------ summary
def model_probabilities(sm, features: pd.DataFrame, a1: pd.DataFrame, gender: pd.Series) -> pd.DataFrame:
    """SessionModel per participant: session + per-task probabilities."""
    out = []
    for pid, g in features.groupby("participant_id"):
        recs = {}
        for _, row in g.iterrows():
            f = {c: v for c, v in row.items() if c.startswith(("t1_", "a2_"))}
            recs[row["task"]] = f | {c: v for c, v in a1.loc[(pid, row["task"])].items() if c.startswith("a1_")}
        res = sm.predict(recs, gender[pid])
        out.append({"participant_id": pid, "p_session": res["probability"],
                    **{f"p_{t}": p for t, p in res["task_probabilities"].items()}})
    return pd.DataFrame(out).set_index("participant_id")


def summary(seed: int) -> None:
    import jiwer
    from grandly_ml.model import SessionModel

    types = [ct for ct in COMPUTE_TYPES if (OUT_DIR / f"{ct}_run.json").exists()]
    runs = {ct: json.loads((OUT_DIR / f"{ct}_run.json").read_text(encoding="utf-8")) for ct in types}
    feats = {ct: pd.read_parquet(OUT_DIR / f"{ct}_recordings.parquet") for ct in types}
    pids = sorted(set(feats[types[0]]["participant_id"]))
    assert all(sorted(set(f["participant_id"])) == pids for f in feats.values()), "runs used different participants"

    participants = pd.read_parquet(PROC_DIR / "participants.parquet").set_index("participant_id")
    recs = pd.read_parquet(PROC_DIR / "recordings.parquet").set_index(KEY)
    a1 = pd.read_parquet(PROC_DIR / "features_audio.parquet").set_index(KEY)
    ref_t1 = pd.read_parquet(PROC_DIR / "features_text_verbatim.parquet").set_index(KEY)
    ref_a2 = pd.read_parquet(PROC_DIR / "features_audio_verbatim.parquet").set_index(KEY)
    ref_txt = pd.read_parquet(PROC_DIR / "asr_transcripts_verbatim.parquet").set_index(KEY)["asr_text_norm"]
    idx = pd.MultiIndex.from_tuples([(p, t) for p in pids for t in TASKS], names=KEY)
    reference = ref_t1.loc[idx, [c for c in ref_t1.columns if c.startswith("t1_")]].join(
        ref_a2.loc[idx, [c for c in ref_a2.columns if c.startswith("a2_")]]).reset_index()
    reference["text_norm"] = ref_txt.loc[idx].fillna("").to_numpy()
    all_feats = {REFERENCE: reference, **feats}

    # ASR
    manual = recs.loc[idx, "text_norm"].fillna("")
    asr = {}
    for name, f in all_feats.items():
        hyp = f.set_index(KEY).loc[idx, "text_norm"].fillna("")
        row = {}
        for task in TASKS + ["all"]:
            m = idx.get_level_values("task") == task if task != "all" else np.ones(len(idx), bool)
            row[f"wer_vs_manual_{task}"] = jiwer.wer(list(manual[m]), list(hyp[m]))
        if name != REFERENCE:
            ref_h = all_feats[REFERENCE].set_index(KEY).loc[idx, "text_norm"].fillna("")
            row["wer_vs_gpu_float16_all"] = jiwer.wer([r or "-" for r in ref_h], [h or "-" for h in hyp])
        row["words_vs_manual"] = hyp.str.split().str.len().sum() / manual.str.split().str.len().sum()
        asr[name] = row

    # features: differences from the training features
    cols = [c for c in reference.columns if c.startswith(("t1_", "a2_"))]
    feature_diff = {}
    for ct in types:
        a = reference.set_index(KEY).loc[idx, cols].astype(float)
        b = feats[ct].set_index(KEY).loc[idx].reindex(columns=cols).astype(float)
        both = a.notna() & b.notna()
        diff = (a - b).abs().where(both)
        feature_diff[ct] = {c: {"n": int(both[c].sum()),
                                "identical_pct": round(100 * float(((diff[c] < 1e-9) & both[c]).sum() / max(both[c].sum(), 1)), 1),
                                "mean_abs_diff": round(float(diff[c].mean()), 4) if both[c].any() else None,
                                "reference_mean": round(float(a[c].mean()), 4) if a[c].notna().any() else None}
                            for c in cols if both[c].any()}

    # final model
    sm = SessionModel.load()
    gender = participants["gender"]
    probs = {name: model_probabilities(sm, f, a1, gender).loc[pids] for name, f in all_feats.items()}
    thr85 = sm.threshold_spec85
    model = {}
    for ct in types:
        ref_p, p = probs[REFERENCE], probs[ct]
        row = {}
        for c in ["p_session"] + [f"p_{t}" for t in TASKS]:
            d = (p[c] - ref_p[c]).abs()
            row[c] = {"mean_abs_diff": round(float(d.mean()), 4), "max_abs_diff": round(float(d.max()), 4)}
        for name, thr in [("0.5", 0.5), ("spec85", thr85)]:
            row[f"decision_flips_at_{name}"] = int(((p["p_session"] >= thr) != (ref_p["p_session"] >= thr)).sum())
        model[ct] = row

    timing = {}
    for ct in types:
        f = feats[ct]
        timing[ct] = {**runs[ct], "asr_s_per_recording": round(float(f["asr_s"].mean()), 1),
                      "total_s_per_recording": round(float(f["total_s"].mean()), 1),
                      "total_s_per_session": round(float(f.groupby("participant_id")["total_s"].sum().mean()), 1),
                      "asr_x_realtime": round(float(f["asr_s"].sum() / f["audio_s"].sum()), 2),
                      **{f"total_s_{t}": round(float(f.loc[f["task"] == t, "total_s"].mean()), 1) for t in TASKS}}

    groups = participants.loc[pids, "diagnosis_group"].value_counts().reindex(GROUPS).fillna(0).astype(int).to_dict()
    out = {"created_at": datetime.now(timezone.utc).isoformat(timespec="seconds"), "compute_types": types,
           "setup": {"participants": len(pids), "recordings": len(idx), "by_group": groups, "split": "TRAIN", "seed": seed,
                     "pipeline": "English, as in training (03b verbatim prompt + leakage filter, 04 features)",
                     "reference": "saved training features (GPU float16)",
                     "versions": {p: version(p) for p in ["whisperx", "faster-whisper", "ctranslate2", "torch"]}},
           "resources": timing, "asr": {k: {m: round(v, 4) for m, v in r.items()} for k, r in asr.items()},
           "model": model, "features": feature_diff}
    RESULTS.mkdir(exist_ok=True)
    (RESULTS / "asr_precision.json").write_text(json.dumps(out, indent=2, ensure_ascii=False), encoding="utf-8")
    (RESULTS / "asr_precision.md").write_text(markdown(out), encoding="utf-8")
    print(markdown(out))


def markdown(o: dict) -> str:
    s, types = o["setup"], o["compute_types"]
    head = "| | " + " | ".join(types) + " |"
    rule = "|---|" + "---|" * len(types)
    lines = ["# Whisper on the CPU: " + " vs ".join(types), "",
             f"{s['participants']} TRAIN participants ({s['by_group']}), {s['recordings']} recordings. "
             f"Reference: {s['reference']}. Pipeline: {s['pipeline']}. Created {o['created_at']}.", "",
             "RAM and times here: all models loaded at once, batch 16. The worker (stages, batch 1) is measured by "
             "scripts/measure_memory.py.", "",
             "## Resources", "", head, rule]
    for k, label in [("ram_after_asr_load_gb", "RAM after loading Whisper + aligner (GB)"),
                     ("ram_peak_gb", "RAM peak (GB)"), ("load_s", "loading (s)"),
                     ("asr_s_per_recording", "ASR per recording (s)"), ("total_s_per_session", "one session, 3 recordings (s)"),
                     ("asr_x_realtime", "ASR time / audio time"), ("cores", "CPU cores")]:
        lines.append(f"| {label} | " + " | ".join(str(o["resources"][ct][k]) for ct in types) + " |")
    lines += ["", "## ASR (WER, lower is better)", "", "| | " + " | ".join(o["asr"]) + " |", "|---|" + "---|" * len(o["asr"])]
    for m in [f"wer_vs_manual_{t}" for t in TASKS + ["all"]] + ["wer_vs_gpu_float16_all", "words_vs_manual"]:
        lines.append(f"| {m} | " + " | ".join(str(o["asr"][k].get(m, "–")) for k in o["asr"]) + " |")
    lines += ["", "## Final model (difference from the training features)", "", head, rule]
    for c in ["p_session", "p_SFT", "p_PFT", "p_CTD"]:
        lines.append(f"| {c}: mean / max abs diff | " + " | ".join(
            f"{o['model'][ct][c]['mean_abs_diff']} / {o['model'][ct][c]['max_abs_diff']}" for ct in types) + " |")
    for name in ["0.5", "spec85"]:
        lines.append(f"| session decisions flipped at threshold {name} (of {s['participants']}) | " + " | ".join(
            str(o["model"][ct][f"decision_flips_at_{name}"]) for ct in types) + " |")
    lines += ["", "## Features: identical to training (%) / mean abs diff", "",
              "| feature | reference mean | " + " | ".join(types) + " |", "|---|---|" + "---|" * len(types)]
    for c, v in o["features"][types[0]].items():
        cells = [o["features"][ct].get(c, {}) for ct in types]
        lines.append(f"| {c} | {v['reference_mean']} | " + " | ".join(
            f"{w.get('identical_pct')}% / {w.get('mean_abs_diff')}" for w in cells) + " |")
    return "\n".join(lines) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--n", type=int, default=15, help="participants (equal per diagnosis group)")
    parser.add_argument("--seed", type=int, default=0)
    parser.add_argument("--compute-type", choices=COMPUTE_TYPES, help="run one precision only (used internally)")
    parser.add_argument("--summary", action="store_true", help="only rebuild the summary")
    parser.add_argument("--rerun", action="store_true", help="run also the precisions with a saved run")
    args = parser.parse_args()
    if args.compute_type:
        run(args.compute_type, args.n, args.seed)
    else:
        if not args.summary:
            todo = [ct for ct in COMPUTE_TYPES if args.rerun or not (OUT_DIR / f"{ct}_run.json").exists()]
            print("precisions to run:", todo or "none (all saved)", flush=True)
            for ct in todo:   # separate processes: each gets its own RAM measurement
                subprocess.run([sys.executable, __file__, "--compute-type", ct, "--n", str(args.n),
                                "--seed", str(args.seed)], check=True)
        summary(args.seed)
