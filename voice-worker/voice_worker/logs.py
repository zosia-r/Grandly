"""Logging of the voice-worker."""

import logging


def configure_logging() -> None:
    """The worker's own messages (voice_worker.*) from INFO; the libraries only from WARNING.

    WhisperX sets its logger to INFO the first time one of its modules asks for it, unless it is set up
    already, and then logs e.g. "Performing voice activity detection using Pyannote..." for every recording;
    it does not pass its messages on to the root logger, so it is set up on its own.

    huggingface_hub has its own handler and sets its level when imported. Offline (HF_HUB_OFFLINE, the
    worker) it warns "Could not reach the Hub ... Using cached commit hash" on every model load: from ERROR.
    """
    logging.basicConfig(level=logging.WARNING, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    logging.getLogger("voice_worker").setLevel(logging.INFO)

    import whisperx  # lazy package: imports no models

    whisperx.setup_logging(level="warning")

    from huggingface_hub.utils import logging as hub_logging

    hub_logging.set_verbosity_error()
