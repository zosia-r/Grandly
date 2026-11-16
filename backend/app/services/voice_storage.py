"""Recordings of the voice exercise on the server's own disk, under VOICE_STORAGE_DIR, as
{senior_id}/{recording_id}.wav. They are kept only until the voice-worker has processed them.

The path is always made here from the ids, never taken from the phone.
"""

import os
import shutil
import wave
from pathlib import Path
from uuid import UUID

from fastapi import UploadFile

from app.core.config import settings

# The format of the training data (PROCESS-2): compression would spoil the acoustic features
SAMPLE_RATE = 16_000
CHANNELS = 1
SAMPLE_WIDTH_BYTES = 2

# The longest task (picture description) takes up to 180 s; a little room on top
MAX_DURATION_S = 200
MAX_RECORDING_BYTES = 8 * 1024 * 1024

CHUNK_BYTES = 64 * 1024


class InvalidRecording(ValueError):
    """The uploaded file is not a recording in the required format."""


def recording_path(senior_id: UUID, recording_id: UUID) -> str:
    """Where the recording is stored, relative to VOICE_STORAGE_DIR."""
    return f"{senior_id}/{recording_id}.wav"


def absolute_path(path: str) -> Path:
    return settings.VOICE_STORAGE_DIR / path


async def save_recording(upload: UploadFile, path: str) -> float:
    """Store the uploaded WAV file at path, replacing an earlier upload, and return its
    duration in seconds. Raises InvalidRecording, and then nothing is stored.

    Written to a temporary file first, so a half-written file is never taken for a recording.
    """
    target = absolute_path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    partial = target.with_name(target.name + ".part")

    try:
        size = 0
        with open(partial, "wb") as out:
            while chunk := await upload.read(CHUNK_BYTES):
                size += len(chunk)
                if size > MAX_RECORDING_BYTES:
                    raise InvalidRecording(f"The recording can be at most {MAX_RECORDING_BYTES // (1024 * 1024)} MB")
                out.write(chunk)

        duration = _check_wav(partial)
        os.replace(partial, target)
    finally:
        partial.unlink(missing_ok=True)

    return duration


def delete_recording(path: str) -> None:
    absolute_path(path).unlink(missing_ok=True)


def delete_senior_recordings(senior_id: UUID) -> None:
    """Remove every stored recording of the senior (consent withdrawn, senior deleted)."""
    shutil.rmtree(settings.VOICE_STORAGE_DIR / str(senior_id), ignore_errors=True)


def _check_wav(path: Path) -> float:
    """The duration of a WAV file in the required format, or InvalidRecording."""
    try:
        with wave.open(str(path), "rb") as recording:
            channels = recording.getnchannels()
            sample_width = recording.getsampwidth()
            sample_rate = recording.getframerate()
            frames = recording.getnframes()
    except (wave.Error, EOFError):
        raise InvalidRecording("The recording must be a WAV file") from None

    if (channels, sample_width, sample_rate) != (CHANNELS, SAMPLE_WIDTH_BYTES, SAMPLE_RATE):
        raise InvalidRecording("The recording must be 16 kHz, mono, 16-bit PCM")

    duration = frames / sample_rate
    if not 0 < duration <= MAX_DURATION_S:
        raise InvalidRecording(f"The recording must be longer than 0 and at most {MAX_DURATION_S} s")

    return duration
