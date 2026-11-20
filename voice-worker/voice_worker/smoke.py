"""Smoke test of the container: processes up to 3 local recordings as one session, without the queue.

Checks that the image works (the models load, the database with the task variants is reachable) and how
much memory a session takes under the container's limit. Needs the models downloaded first
(python -m voice_worker.download_models):

    docker compose run --rm -v ./voice-worker/samples:/samples voice-worker python -m voice_worker.smoke /samples

The directory holds SFT.wav, PFT.wav and/or CTD.wav (16 kHz, mono, 16-bit). The task variants come from
voice.task_variants – the first of each task unless chosen with --variants, e.g. --variants SFT_CITIES PFT_L.
Prints numbers only (no transcript), and the memory after every stage: "now" = in use, "peak" = the highest
since the previous line (this process only).
"""

import argparse
import asyncio
import time
from pathlib import Path

from sqlalchemy import select

import app.models  # noqa: F401  (registers all models, so their relationships resolve)
from app.db.session import AsyncSessionLocal, engine
from app.models.voice import VoiceTaskVariant
from voice_worker.logs import configure_logging

TASKS = ("SFT", "PFT", "CTD")


def memory_gb() -> tuple[float, float]:
    """(in use, peak) of this process, from /proc/self/status."""
    with open("/proc/self/status") as status:
        values = dict(line.split(":", 1) for line in status if line.startswith(("VmRSS", "VmHWM")))
    return int(values["VmRSS"].split()[0]) / 1024**2, int(values["VmHWM"].split()[0]) / 1024**2


class Meter:
    """on_stage callback of VoicePipeline: memory and time of every stage."""

    def __init__(self):
        self.started = self.last_time = time.time()
        self.last = 0.0
        self.max_peak = 0.0

    def __call__(self, stage: str) -> None:
        now, peak = memory_gb()
        self.max_peak = max(self.max_peak, peak)
        print(
            f"{stage:<36} now {now:5.2f} GB ({now - self.last:+5.2f})   peak {peak:5.2f} GB   "
            f"{time.time() - self.last_time:5.1f} s",
            flush=True,
        )
        self.last, self.last_time = now, time.time()
        # Resets the peak, so the next line shows the peak of its own stage
        Path("/proc/self/clear_refs").write_text("5")


async def load_variants(codes: list[str]) -> dict[str, VoiceTaskVariant]:
    """Task -> variant: the chosen codes, otherwise the first active variant of the task."""
    async with AsyncSessionLocal() as db:
        variants = (await db.scalars(select(VoiceTaskVariant).order_by(VoiceTaskVariant.position))).all()
    await engine.dispose()

    by_code = {variant.code: variant for variant in variants}
    unknown = [code for code in codes if code not in by_code]
    if unknown:
        raise SystemExit(f"Unknown variants {unknown}; there are {sorted(by_code)}")

    chosen = {}
    for task in TASKS:
        picked = [by_code[code] for code in codes if by_code[code].task.value == task]
        first = next((v for v in variants if v.task.value == task and v.active), None)
        if picked or first:
            chosen[task] = picked[0] if picked else first
    return chosen


def main(samples: Path, sex: str, codes: list[str]) -> None:
    from grandly_ml.model import SessionModel
    from grandly_ml.pipeline import Recording, VoicePipeline

    files = {task: samples / f"{task}.wav" for task in TASKS if (samples / f"{task}.wav").exists()}
    if not files:
        raise SystemExit(f"No SFT.wav, PFT.wav or CTD.wav in {samples}")

    variants = asyncio.run(load_variants(codes))
    missing = [task for task in files if task not in variants]
    if missing:
        raise SystemExit(f"No task variants of {missing} in the database (are the migrations applied?)")

    recordings = [
        Recording(path, task, variants[task].params, cache_key=variants[task].id) for task, path in files.items()
    ]
    for r in recordings:
        print(f"{r.task}: {r.wav_path.name}, variant {variants[r.task].code}", flush=True)

    meter = Meter()
    meter("start")
    pipeline = VoicePipeline.cpu(on_stage=meter)
    started = time.time()
    results = pipeline.process_session(recordings)
    seconds = time.time() - started

    model = SessionModel.load()
    meter("model")
    scores = model.predict({r.task: result.features for r, result in zip(recordings, results)}, sex)

    print(f"\npipeline {pipeline.version}, model {model.version}")
    for r, result in zip(recordings, results):
        n_missing = sum(value != value for value in result.features.values())  # NaN
        reason = f" ({result.quality_reason})" if result.quality_reason else ""
        print(
            f"{r.task}: {len(result.features)} features ({n_missing} NaN), quality {result.quality_status}{reason}, "
            f"{result.audio['duration_s']:.1f} s, speech {result.audio['speech_s']:.1f} s"
        )
    print(f"probability {scores['probability']:.3f} (threshold spec85 {model.threshold_spec85:.3f})")
    print("per task " + ", ".join(f"{task} {p:.3f}" for task, p in scores["task_probabilities"].items()))
    print(f"session processed in {seconds:.0f} s | highest peak {meter.max_peak:.2f} GB")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("samples", type=Path, help="directory with SFT.wav, PFT.wav, CTD.wav")
    parser.add_argument("--sex", choices=["FEMALE", "MALE"], default="FEMALE")
    parser.add_argument("--variants", nargs="*", default=[], help="variant codes, e.g. SFT_CITIES PFT_L")
    args = parser.parse_args()
    configure_logging()
    main(args.samples, args.sex, args.variants)
