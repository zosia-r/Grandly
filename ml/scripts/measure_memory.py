"""RAM of the voice-worker for one session (SFT, PFT, CTD), exactly as the worker runs it:
VoicePipeline.cpu() (Whisper int16 or VOICE_ASR_COMPUTE_TYPE, batch 1), one model at a time, glibc allocator settings (config.ALLOCATOR_ENV).
Run on the server from zpi/ml (2-3 minutes):

    python scripts/measure_memory.py
    python scripts/measure_memory.py --no-allocator-env      # without the glibc settings, for comparison
    python scripts/measure_memory.py --compute-type float32  # another Whisper precision

Prints the memory after every stage: "now" = in use at that moment, "peak" = the highest since the previous line
(Linux: VmRSS / VmHWM of this process only). The audio is from PROCESS-2 (English) – the content does not matter
for memory. Prints no participant IDs.
"""
import argparse
import json
import os
import sys
import time
from pathlib import Path

ML_DIR = Path(__file__).resolve().parents[1]
SEED = ML_DIR.parent / "backend" / "alembic" / "data" / "8bbd0e34090c_voice_task_variants.json"
SESSION = [("SFT", "SFT_ANIMALS"), ("PFT", "PFT_K"), ("CTD", "CTD_COOKIE_THEFT")]


def mem() -> tuple[float, float]:
    s = dict(line.split(":", 1) for line in open("/proc/self/status") if line.startswith(("VmRSS", "VmHWM")))
    return int(s["VmRSS"].split()[0]) / 1024 ** 2, int(s["VmHWM"].split()[0]) / 1024 ** 2


class Meter:
    """on_stage callback: memory and time since the previous stage; the peak is reset after every line."""

    def __init__(self):
        self.t, self.last, self.max_peak = time.time(), 0.0, 0.0

    def __call__(self, name: str) -> None:
        now, peak = mem()
        self.max_peak = max(self.max_peak, peak)
        print(f"{name:<36} now {now:5.2f} GB ({now - self.last:+5.2f})   peak {peak:5.2f} GB   "
              f"{time.time() - self.t:5.1f} s", flush=True)
        self.t, self.last = time.time(), now
        Path("/proc/self/clear_refs").write_text("5")   # new peak for the next stage


def main(compute_type: str | None) -> None:
    from grandly_ml.config import ALLOCATOR_ENV
    env = {k: os.environ.get(k) for k in ALLOCATOR_ENV}
    print(f"allocator env: {env}", flush=True)
    meter = Meter()
    meter("start")
    import importlib
    importlib.import_module("torch")
    from grandly_ml.pipeline import Recording, VoicePipeline
    meter("imports (torch, grandly_ml)")

    variants = {r["code"]: r for r in json.loads(SEED.read_text(encoding="utf-8"))}
    session = [Recording(sorted((ML_DIR / "data" / "PROCESS-2").glob(f"*/*__{task}.wav"))[0], task,
                         variants[code]["params"], code) for task, code in SESSION]
    pipeline = VoicePipeline.cpu(compute_type, on_stage=meter)
    t = time.time()
    pipeline.process_session(session)
    print(f"session processed in {time.time() - t:.0f} s | highest peak {meter.max_peak:.2f} GB", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--compute-type", choices=["int8", "int16", "float32"], help="default: the worker setting")
    parser.add_argument("--no-allocator-env", action="store_true", help="run without the glibc settings")
    args = parser.parse_args()
    from grandly_ml.config import ALLOCATOR_ENV
    missing = any(os.environ.get(k) != v for k, v in ALLOCATOR_ENV.items())
    if missing and not args.no_allocator_env:
        # the settings only work when set before the process starts: run this script again with them
        os.execve(sys.executable, [sys.executable, __file__, *sys.argv[1:]], {**os.environ, **ALLOCATOR_ENV})
    main(args.compute_type)
