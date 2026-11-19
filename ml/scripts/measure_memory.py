"""RAM of the Polish voice-worker pipeline for one session (SFT, PFT, CTD). Run on the server from zpi/ml
(1-2 minutes):

    python scripts/measure_memory.py --compute-type int8                 # all models loaded at once
    python scripts/measure_memory.py --compute-type int8 --sequential    # one model at a time

--sequential processes the session in stages and frees each model before loading the next:
  1. Whisper (+ pyannote VAD): transcribe the 3 recordings -> free
  2. wav2vec2 aligner: word timestamps of the 3 recordings -> free
  3. Silero VAD, openSMILE, embeddings, Morfeusz: features of the 3 recordings

Prints the memory after every step: "now" = in use at that moment, "peak" = the highest so far
(Linux: VmRSS / VmHWM of this process only). With --sequential the peak is reset at the start of every
stage, so it is the peak of that stage. The audio is from PROCESS-2 (English) – the content does not matter
for memory. Prints no participant IDs.
"""
import argparse
import ctypes
import gc
import importlib
import json
import tempfile
import time
from pathlib import Path

ML_DIR = Path(__file__).resolve().parents[1]
SEED = ML_DIR.parent / "backend" / "alembic" / "data" / "8bbd0e34090c_voice_task_variants.json"
SESSION = [("SFT", "SFT_ANIMALS"), ("PFT", "PFT_K"), ("CTD", "CTD_COOKIE_THEFT")]


def mem() -> tuple[float, float]:
    s = dict(line.split(":", 1) for line in open("/proc/self/status") if line.startswith(("VmRSS", "VmHWM")))
    return int(s["VmRSS"].split()[0]) / 1024 ** 2, int(s["VmHWM"].split()[0]) / 1024 ** 2


def step(name: str, t0: float, before: float) -> float:
    now, peak = mem()
    print(f"{name:<38} now {now:5.2f} GB ({now - before:+5.2f})   peak {peak:5.2f} GB   {time.time() - t0:5.1f} s", flush=True)
    return now


def reset_peak() -> None:
    """Start a new peak (VmHWM) – Linux: write 5 to /proc/self/clear_refs."""
    try:
        Path("/proc/self/clear_refs").write_text("5")
    except OSError:
        print("(peak cannot be reset here – it stays the peak of the whole run)", flush=True)


def release() -> None:
    """Free a deleted model: garbage collection + give the freed memory back to the system (glibc)."""
    gc.collect()
    try:
        ctypes.CDLL("libc.so.6").malloc_trim(0)
    except OSError:
        pass


def wavs() -> dict[str, Path]:
    return {task: sorted((ML_DIR / "data" / "PROCESS-2").glob(f"*/*__{task}.wav"))[0] for task, _ in SESSION}


def all_at_once(compute_type: str, variants: dict, last: float) -> None:
    from grandly_ml.pipeline import VoicePipeline
    t = time.time(); pipeline = VoicePipeline.load(device="cpu", compute_type=compute_type)
    last = step("all models loaded", t, last)
    for task, code in SESSION:
        t = time.time(); pipeline.process(wavs()[task], task, variants[code]["params"], cache_key=code)
        last = step(f"{task} recording processed", t, last)


def sequential(compute_type: str, variants: dict, last: float) -> None:
    from grandly_ml.asr import align, load_aligner, load_asr, recognize
    from grandly_ml.audio import load_standardized, load_vad, run_vad, save_standardized
    from grandly_ml.config import ASR_CONFIG, EMBED_MODEL, VERBATIM_PROMPT
    from grandly_ml.features.acoustic import egemaps_extractor, egemaps_file
    from grandly_ml.features.text import make_embed
    from grandly_ml.pipeline import VoicePipeline

    device = "cpu"
    with tempfile.TemporaryDirectory() as tmp:
        std = {}
        for task, path in wavs().items():   # standardised files, as VoicePipeline.process makes them
            std[task] = Path(tmp) / f"{task}.wav"
            save_standardized(std[task], load_standardized(path)[0])

        print("--- stage 1: Whisper", flush=True)
        reset_peak()
        t = time.time(); asr_model = load_asr(ASR_CONFIG, device, compute_type, initial_prompt=VERBATIM_PROMPT)
        last = step("Whisper large-v3 + pyannote VAD loaded", t, last)
        recognized = {}
        for task, _ in SESSION:
            t = time.time(); recognized[task] = recognize(std[task], asr_model, ASR_CONFIG["chunk_size"], 16)
            last = step(f"{task} transcribed", t, last)
        t = time.time(); del asr_model; release()
        last = step("Whisper freed", t, last)

        print("--- stage 2: aligner", flush=True)
        reset_peak()
        t = time.time(); aligner = load_aligner(device)
        last = step("Polish aligner (wav2vec2) loaded", t, last)
        asr = {}
        for task, _ in SESSION:
            t = time.time(); asr[task] = align(recognized[task], aligner, device)
            last = step(f"{task} aligned", t, last)
        t = time.time(); del aligner, recognized; release()
        last = step("aligner freed", t, last)

        print("--- stage 3: features", flush=True)
        reset_peak()
        t = time.time(); vad_model, smile, embed = load_vad(), egemaps_extractor(), make_embed(EMBED_MODEL, device)
        last = step("Silero VAD, openSMILE, embeddings", t, last)
        current = {}
        pipeline = VoicePipeline(transcribe=lambda path: current["asr"], vad=lambda y: run_vad(y, model=vad_model),
                                 egemaps=lambda path: egemaps_file(smile, path), embed=embed)
        for task, code in SESSION:
            current["asr"] = asr[task]
            t = time.time(); pipeline.process(wavs()[task], task, variants[code]["params"], cache_key=code)
            last = step(f"{task} features (incl. Morfeusz rules)", t, last)


def main(compute_type: str, is_sequential: bool) -> None:
    print(f"compute type: {compute_type} | {'sequential' if is_sequential else 'all models at once'}", flush=True)
    t = time.time()
    last = step("start", t, 0)
    importlib.import_module("torch")
    importlib.import_module("whisperx")
    last = step("imports (torch, whisperx)", t, last)
    variants = {r["code"]: r for r in json.loads(SEED.read_text(encoding="utf-8"))}
    (sequential if is_sequential else all_at_once)(compute_type, variants, last)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--compute-type", default="int8", choices=["int8", "int16", "float32"])
    parser.add_argument("--sequential", action="store_true", help="one model at a time, freed after its stage")
    args = parser.parse_args()
    main(args.compute_type, args.sequential)
