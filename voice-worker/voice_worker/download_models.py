"""Downloads the models of the pipeline into the voice_models volume, once per volume (and again after
PIPELINE_VERSION changes). The worker runs it by itself on its first start; by hand:

    docker compose run --rm voice-worker python -m voice_worker.download_models

Whisper large-v3 (~3 GB), the Polish wav2vec2 aligner (~1.3 GB), the multilingual embeddings (~0.5 GB);
Silero VAD, the pyannote VAD and openSMILE come with their packages. The worker itself runs offline
(HF_HUB_OFFLINE=1 in the Dockerfile): no requests to Hugging Face, no model changing under it.

After downloading, every model is loaded once more in a separate offline process, as the worker will load
it, and only then the volume is marked ready.

The aligner has no safetensors in its main revision: online, transformers takes them from the conversion
pull request (refs/pr/1), offline it loads pytorch_model.bin of main. Both are downloaded; their weights
were compared tensor by tensor and are identical.
"""

import logging
import os
import subprocess
import sys
from pathlib import Path

logger = logging.getLogger("voice_worker")

# Written after the offline check; holds the pipeline version the models were checked for
MARKER = Path(os.environ.get("HF_HOME", "/cache/models/hf")) / "voice-worker-models.txt"

# The models (~4.5 GB) and some room for the download's temporary files
MIN_FREE_DISK_GB = 7.0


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

    logger.info("Downloading Whisper %s", ASR_MODEL_NAME)
    download_model(ASR_MODEL_NAME)

    aligner = DEFAULT_ALIGN_MODELS_HF[ASR_LANGUAGE]
    logger.info("Downloading the aligner %s", aligner)
    # main: what loads offline (see the module docstring)
    snapshot_download(aligner, allow_patterns=["*.json", "pytorch_model.bin"])
    # as the pipeline loads it online
    load_aligner("cpu")

    logger.info("Downloading the embeddings %s", EMBED_MODEL)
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
    logger.info("Models ready for pipeline %s", _pipeline_version())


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
