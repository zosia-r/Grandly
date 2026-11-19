"""RAM of the Polish voice-worker pipeline, step by step, for one session (SFT, PFT, CTD). Run on the server
from zpi/ml (a few minutes):

    python scripts/measure_memory.py --compute-type int8
    python scripts/measure_memory.py --compute-type float32

Loads the models one by one as VoicePipeline.load does and prints the memory after every step:
"now" = in use at that moment, "peak" = the highest so far (Linux: VmRSS / VmHWM of this process only).
The audio is from PROCESS-2 (English) – the content does not matter for memory. Prints no participant IDs.
"""
import argparse
import json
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
    print(f"{name:<34} now {now:5.2f} GB ({now - before:+5.2f})   peak {peak:5.2f} GB   {time.time() - t0:5.1f} s", flush=True)
    return now


def main(compute_type: str) -> None:
    print(f"compute type: {compute_type}", flush=True)
    t = time.time()
    last = step("start", t, 0)
    import importlib; importlib.import_module("torch")
    from grandly_ml.asr import load_aligner, load_asr, transcribe
    from grandly_ml.audio import load_vad, run_vad
    from grandly_ml.config import ASR_CONFIG, EMBED_MODEL, VERBATIM_PROMPT
    from grandly_ml.features.acoustic import egemaps_extractor, egemaps_file
    from grandly_ml.features.text import make_embed
    from grandly_ml.pipeline import VoicePipeline
    last = step("imports (torch, whisperx, ...)", t, last)

    device = "cpu"
    t = time.time(); asr_model = load_asr(ASR_CONFIG, device, compute_type, initial_prompt=VERBATIM_PROMPT)
    last = step("Whisper large-v3 + pyannote VAD", t, last)
    t = time.time(); aligner = load_aligner(device)
    last = step("Polish aligner (wav2vec2)", t, last)
    t = time.time(); vad_model = load_vad()
    last = step("Silero VAD", t, last)
    t = time.time(); smile = egemaps_extractor()
    last = step("openSMILE", t, last)
    t = time.time(); embed = make_embed(EMBED_MODEL, device)
    last = step("embeddings (MiniLM)", t, last)

    pipeline = VoicePipeline(
        transcribe=lambda path: transcribe(path, asr_model, aligner, device,
                                           chunk_size=ASR_CONFIG["chunk_size"], batch_size=16),
        vad=lambda y: run_vad(y, model=vad_model),
        egemaps=lambda path: egemaps_file(smile, path),
        embed=embed,
    )
    variants = {r["code"]: r for r in json.loads(SEED.read_text(encoding="utf-8"))}
    for task, code in SESSION:
        t = time.time(); pipeline.rules(task, variants[code]["params"], cache_key=code)
        last = step(f"{task} rules (Morfeusz, lexicon)", t, last)
    for task, code in SESSION:
        wav = sorted((ML_DIR / "data" / "PROCESS-2").glob(f"*/*__{task}.wav"))[0]
        t = time.time(); pipeline.process(wav, task, variants[code]["params"], cache_key=code)
        last = step(f"{task} recording processed", t, last)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--compute-type", default="int8", choices=["int8", "int16", "float32"])
    main(parser.parse_args().compute_type)
