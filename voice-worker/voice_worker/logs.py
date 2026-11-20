"""Logging of the voice-worker."""

import logging
import time
import warnings
from pathlib import Path

logger = logging.getLogger("voice_worker")


def configure_logging() -> None:
    """The worker's own messages (voice_worker.*) from INFO; the libraries only from WARNING.

    WhisperX sets its logger to INFO the first time one of its modules asks for it, unless it is set up
    already, and then logs e.g. "Performing voice activity detection using Pyannote..." for every recording;
    it does not pass its messages on to the root logger, so it is set up on its own.

    huggingface_hub has its own handler and sets its level when imported. Offline (HF_HUB_OFFLINE, the
    worker) it warns "Could not reach the Hub ... Using cached commit hash" on every model load: from ERROR.

    Python warnings go through logging (with the time). pyloudnorm's "Possible clipped samples in output"
    is left out: it warns after raising the loudness to -23 LUFS, and grandly_ml scales the peaks back
    below 1 right after (audio.load_standardized), so nothing clipped is saved.

    The progress bars of transformers are off: they are not logging, and repeat for every session.
    """
    logging.basicConfig(level=logging.WARNING, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    logging.getLogger("voice_worker").setLevel(logging.INFO)

    logging.captureWarnings(True)
    warnings.filterwarnings("ignore", message="Possible clipped samples in output", module="pyloudnorm")

    import whisperx  # lazy package: imports no models

    whisperx.setup_logging(level="warning")

    from huggingface_hub.utils import logging as hub_logging

    hub_logging.set_verbosity_error()

    # "Loading weights: 100%|████|" of the aligner and the embeddings, for every session
    from transformers.utils import logging as transformers_logging

    transformers_logging.disable_progress_bar()


def memory_gb() -> tuple[float, float]:
    """(in use, peak) of this process in GB, from /proc/self/status (Linux)."""
    with open("/proc/self/status") as status:
        values = dict(line.split(":", 1) for line in status if line.startswith(("VmRSS", "VmHWM")))
    return int(values["VmRSS"].split()[0]) / 1024**2, int(values["VmHWM"].split()[0]) / 1024**2


def reset_memory_peak() -> None:
    """Start the peak of memory_gb() again from the current use."""
    Path("/proc/self/clear_refs").write_text("5")


class StageLog:
    """on_stage callback of VoicePipeline: one line per stage of a session, with its time and the memory
    (in use after the stage, and the peak during it - the 8 GB VM)."""

    def __init__(self):
        self.last = time.monotonic()

    def start(self) -> None:
        """At the start of a session."""
        self.last = time.monotonic()
        reset_memory_peak()

    def __call__(self, stage: str) -> None:
        now, peak = memory_gb()
        logger.info("  %-34s %5.0f s   memory %.2f GB, peak %.2f GB", stage, time.monotonic() - self.last, now, peak)
        self.start()
