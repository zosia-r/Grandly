"""Grandly voice pipeline for the voice-worker: the code of the training notebooks (01–05) as a package.

The notebooks stay unchanged; `scripts/check_grandly_ml.py` checks that this package reproduces their saved features.
Heavy libraries (torch, WhisperX, openSMILE, sentence-transformers) are imported inside the functions
that need them, so the light parts (timing, text features) work without them.
"""
