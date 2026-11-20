"""Downloads the models of the pipeline into the voice_models volume, once per volume (and again after
PIPELINE_VERSION changes):

    docker compose run --rm voice-worker python -m voice_worker.download_models

Whisper large-v3 (~3 GB), the Polish wav2vec2 aligner (~1.3 GB), the multilingual embeddings (~0.5 GB);
Silero VAD, the pyannote VAD and openSMILE come with their packages. The worker itself runs offline
(HF_HUB_OFFLINE=1 in the Dockerfile): no requests to Hugging Face, no model changing under it, and it
refuses to start until this has been run.

After downloading, every model is loaded once more in a separate offline process, as the worker will load
it, and only then the volume is marked ready.

The aligner has no safetensors in its main revision: online, transformers takes them from the conversion
pull request (refs/pr/1), offline it loads pytorch_model.bin of main. Both are downloaded; their weights
were compared tensor by tensor and are identical.
"""

import os
import subprocess
import sys
from pathlib import Path

# Written after the offline check; holds the pipeline version the models were checked for
MARKER = Path(os.environ.get("HF_HOME", "/cache/models/hf")) / "voice-worker-models.txt"


def _pipeline_version() -> str:
    from grandly_ml.config import PIPELINE_VERSION

    return PIPELINE_VERSION


def models_ready() -> bool:
    """Whether this command has been run for the current pipeline version."""
    return MARKER.exists() and MARKER.read_text().strip() == _pipeline_version()


def download() -> None:
    from faster_whisper.utils import download_model
    from huggingface_hub import snapshot_download
    from whisperx.alignment import DEFAULT_ALIGN_MODELS_HF

    from grandly_ml.asr import load_aligner
    from grandly_ml.config import ASR_LANGUAGE, ASR_MODEL_NAME, EMBED_MODEL
    from grandly_ml.features.text import make_embed

    print(f"Whisper {ASR_MODEL_NAME}", flush=True)
    download_model(ASR_MODEL_NAME)

    aligner = DEFAULT_ALIGN_MODELS_HF[ASR_LANGUAGE]
    print(f"Aligner {aligner}", flush=True)
    # main: what loads offline (see the module docstring)
    snapshot_download(aligner, allow_patterns=["*.json", "pytorch_model.bin"])
    # as the pipeline loads it online
    load_aligner("cpu")

    print(f"Embeddings {EMBED_MODEL}", flush=True)
    make_embed(EMBED_MODEL, "cpu")


def check_offline() -> None:
    """Load every model from the volume only, as the worker does, then mark the volume ready."""
    from faster_whisper.utils import download_model

    from grandly_ml.asr import load_aligner
    from grandly_ml.config import ASR_MODEL_NAME, EMBED_MODEL
    from grandly_ml.features.text import make_embed

    # Whisper is only looked up, not loaded (~7 GB for a moment)
    download_model(ASR_MODEL_NAME, local_files_only=True)
    load_aligner("cpu")
    make_embed(EMBED_MODEL, "cpu")

    MARKER.parent.mkdir(parents=True, exist_ok=True)
    MARKER.write_text(_pipeline_version())
    print(f"Models ready for pipeline {_pipeline_version()}", flush=True)


if __name__ == "__main__":
    from voice_worker.logs import configure_logging

    if "--check" in sys.argv:
        configure_logging()
        check_offline()
    else:
        # The image sets HF_HUB_OFFLINE=1; huggingface_hub reads it when imported, i.e. after this
        os.environ["HF_HUB_OFFLINE"] = "0"
        configure_logging()
        download()
        offline = {**os.environ, "HF_HUB_OFFLINE": "1"}
        subprocess.run([sys.executable, "-m", "voice_worker.download_models", "--check"], env=offline, check=True)
