"""RAM and time of the Whisper stage (WhisperX + pyannote VAD, as the worker loads it) for one session
(SFT, PFT, CTD). Run on the server from zpi/ml (3-5 minutes):

    python scripts/measure_whisper.py --compute-type int8

Variants, each in its own process (so one does not inherit the memory of another):
  b16              batch_size 16 (before)
  b1               batch_size 1 – the same transcripts, lower peak (previous measurement)
  b1+trim          + malloc_trim right after loading: gives the memory freed while loading back to the system
  b1+env           + glibc settings at process start: MALLOC_ARENA_MAX=2 (fewer per-thread memory pools),
                   MALLOC_MMAP_THRESHOLD_=65536 (large blocks always mmap-ed, so they go back to the system when freed)
  b1+env+trim      both
For every variant: RAM after loading, peak while transcribing, transcription time, and whether the transcripts
are identical to b16 (only counts are printed – no text, no participant IDs).
None of these settings changes the model or the computation, only how freed memory is handled.
"""
import argparse
import ctypes
import difflib
import json
import os
import subprocess
import sys
import tempfile
import time
from pathlib import Path

ML_DIR = Path(__file__).resolve().parents[1]
TASKS = ["SFT", "PFT", "CTD"]
ALLOCATOR_ENV = {"MALLOC_ARENA_MAX": "2", "MALLOC_MMAP_THRESHOLD_": "65536"}
# name -> (batch_size, trim after loading, allocator env)
VARIANTS = {
    "b16": (16, False, False),
    "b1": (1, False, False),
    "b1+trim": (1, True, False),
    "b1+env": (1, False, True),
    "b1+env+trim": (1, True, True),
}


def mem() -> tuple[float, float]:
    s = dict(line.split(":", 1) for line in open("/proc/self/status") if line.startswith(("VmRSS", "VmHWM")))
    return int(s["VmRSS"].split()[0]) / 1024 ** 2, int(s["VmHWM"].split()[0]) / 1024 ** 2


def reset_peak() -> None:
    Path("/proc/self/clear_refs").write_text("5")


def part(name: str, compute_type: str, std_dir: Path) -> None:
    """One variant; prints its measurements and writes its transcripts to std_dir."""
    import importlib
    importlib.import_module("torch")
    from grandly_ml.asr import load_asr, recognize
    from grandly_ml.config import ASR_CONFIG, VERBATIM_PROMPT

    batch_size, trim, _ = VARIANTS[name]
    reset_peak()
    t = time.time()
    model = load_asr(ASR_CONFIG, "cpu", compute_type, initial_prompt=VERBATIM_PROMPT)
    load_s = time.time() - t
    now, load_peak = mem()
    if trim:
        ctypes.CDLL("libc.so.6").malloc_trim(0)
    after_trim = mem()[0]
    reset_peak()
    texts, t = {}, time.time()
    for task in TASKS:
        r = recognize(std_dir / f"{task}.wav", model, ASR_CONFIG["chunk_size"], batch_size)
        texts[task] = " ".join(s["text"].strip() for s in r["segments"])
    asr_s = time.time() - t
    end, peak = mem()
    print(f"{name:<12} loaded {now:5.2f} GB (peak {load_peak:5.2f}, {load_s:4.1f} s)"
          + (f" -> after trim {after_trim:5.2f} GB" if trim else "")
          + f" | transcribing: peak {peak:5.2f} GB, end {end:5.2f} GB, {asr_s:5.1f} s", flush=True)
    (std_dir / f"texts_{name}.json").write_text(json.dumps(texts, ensure_ascii=False), encoding="utf-8")


def main(compute_type: str) -> None:
    from grandly_ml.audio import load_standardized, save_standardized
    print(f"compute type: {compute_type}", flush=True)
    with tempfile.TemporaryDirectory() as tmp:
        std_dir = Path(tmp)
        for task in TASKS:   # the standardised files, as VoicePipeline.process makes them
            wav = sorted((ML_DIR / "data" / "PROCESS-2").glob(f"*/*__{task}.wav"))[0]
            save_standardized(std_dir / f"{task}.wav", load_standardized(wav)[0])
        import soundfile as sf
        print(f"recording lengths (s): { {t: round(sf.info(std_dir / f'{t}.wav').duration, 1) for t in TASKS} }", flush=True)
        for name, (_, _, use_env) in VARIANTS.items():
            env = {**os.environ, **(ALLOCATOR_ENV if use_env else {})}
            subprocess.run([sys.executable, __file__, "--compute-type", compute_type, "--part", name,
                            "--std-dir", str(std_dir)], check=True, env=env)

        ref = json.loads((std_dir / "texts_b16.json").read_text(encoding="utf-8"))
        for name in list(VARIANTS)[1:]:
            texts = json.loads((std_dir / f"texts_{name}.json").read_text(encoding="utf-8"))
            result = []
            for task in TASKS:
                a, c = ref[task].split(), texts[task].split()
                changed = sum(max(i2 - i1, j2 - j1) for op, i1, i2, j1, j2 in
                              difflib.SequenceMatcher(a=a, b=c).get_opcodes() if op != "equal")
                result.append(f"{task} " + ("identical" if a == c else f"{changed}/{len(a)} words differ"))
            print(f"transcripts {name} vs b16: " + ", ".join(result), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--compute-type", default="int8", choices=["int8", "int16", "float32"])
    parser.add_argument("--part", choices=list(VARIANTS), help="used internally: one variant in its own process")
    parser.add_argument("--std-dir", type=Path, help="used internally")
    args = parser.parse_args()
    if args.part:
        part(args.part, args.compute_type, args.std_dir)
    else:
        main(args.compute_type)
