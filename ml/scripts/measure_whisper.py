"""Where does the RAM of the Whisper stage go? Run on the server from zpi/ml (2-3 minutes):

    python scripts/measure_whisper.py --compute-type int8

Every part runs in its own process, so one does not inherit the memory of another:
  model only   faster-whisper WhisperModel alone (no WhisperX, no pyannote VAD)
  whisperx     the way the worker loads it: WhisperX + pyannote VAD + verbatim prompt
  batch N      WhisperX, transcribing one session (SFT, PFT, CTD) with batch_size N = 16 (now), 4, 1
For every batch size: RAM after loading, peak while transcribing, and whether the transcripts are identical to
batch_size 16 (only counts are printed – no text, no participant IDs).
"""
import argparse
import difflib
import json
import subprocess
import sys
import tempfile
from pathlib import Path

ML_DIR = Path(__file__).resolve().parents[1]
TASKS = ["SFT", "PFT", "CTD"]
BATCH_SIZES = [16, 4, 1]


def mem() -> tuple[float, float]:
    s = dict(line.split(":", 1) for line in open("/proc/self/status") if line.startswith(("VmRSS", "VmHWM")))
    return int(s["VmRSS"].split()[0]) / 1024 ** 2, int(s["VmHWM"].split()[0]) / 1024 ** 2


def reset_peak() -> None:
    Path("/proc/self/clear_refs").write_text("5")


def part(name: str, compute_type: str, std_dir: Path) -> None:
    """One measurement; prints one line per step and writes the transcripts of a batch run to std_dir."""
    import importlib
    importlib.import_module("torch")
    base = mem()[0]
    if name == "model":
        from faster_whisper import WhisperModel
        reset_peak()
        WhisperModel("large-v3", device="cpu", compute_type=compute_type)
        now, peak = mem()
        print(f"model only (faster-whisper)       loaded: now {now:5.2f} GB ({now - base:+5.2f})  peak {peak:5.2f} GB", flush=True)
        return

    from grandly_ml.asr import load_asr, recognize
    from grandly_ml.config import ASR_CONFIG, VERBATIM_PROMPT
    reset_peak()
    model = load_asr(ASR_CONFIG, "cpu", compute_type, initial_prompt=VERBATIM_PROMPT)
    now, peak = mem()
    label = "whisperx + pyannote VAD" if name == "whisperx" else f"batch {name}"
    print(f"{label:<33} loaded: now {now:5.2f} GB ({now - base:+5.2f})  peak {peak:5.2f} GB", flush=True)
    if name == "whisperx":
        return
    reset_peak()
    texts = {}
    for task in TASKS:
        r = recognize(std_dir / f"{task}.wav", model, ASR_CONFIG["chunk_size"], int(name))
        texts[task] = " ".join(s["text"].strip() for s in r["segments"])
        now, peak = mem()
        print(f"{'':<33} {task} transcribed: now {now:5.2f} GB  peak {peak:5.2f} GB", flush=True)
    (std_dir / f"texts_{name}.json").write_text(json.dumps(texts, ensure_ascii=False), encoding="utf-8")


def main(compute_type: str) -> None:
    from grandly_ml.audio import load_standardized, save_standardized
    print(f"compute type: {compute_type}", flush=True)
    with tempfile.TemporaryDirectory() as tmp:
        std_dir = Path(tmp)
        for task in TASKS:   # the standardised files, as VoicePipeline.process makes them
            wav = sorted((ML_DIR / "data" / "PROCESS-2").glob(f"*/*__{task}.wav"))[0]
            save_standardized(std_dir / f"{task}.wav", load_standardized(wav)[0])
        for name in ["model", "whisperx"] + [str(b) for b in BATCH_SIZES]:
            subprocess.run([sys.executable, __file__, "--compute-type", compute_type, "--part", name,
                            "--std-dir", str(std_dir)], check=True)

        ref = json.loads((std_dir / f"texts_{BATCH_SIZES[0]}.json").read_text(encoding="utf-8"))
        for b in BATCH_SIZES[1:]:
            texts = json.loads((std_dir / f"texts_{b}.json").read_text(encoding="utf-8"))
            for task in TASKS:
                a, c = ref[task].split(), texts[task].split()
                changed = sum(max(i2 - i1, j2 - j1) for op, i1, i2, j1, j2 in
                              difflib.SequenceMatcher(a=a, b=c).get_opcodes() if op != "equal")
                print(f"batch {b} vs 16, {task}: " + ("identical" if a == c else f"{changed} of {len(a)} words differ"),
                      flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--compute-type", default="int8", choices=["int8", "int16", "float32"])
    parser.add_argument("--part", help="used internally: one measurement in its own process")
    parser.add_argument("--std-dir", type=Path, help="used internally")
    args = parser.parse_args()
    if args.part:
        part(args.part, args.compute_type, args.std_dir)
    else:
        main(args.compute_type)
