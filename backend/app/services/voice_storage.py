"""Recordings of the voice exercise, kept only until the voice-worker has processed them.

Where they go is up to a storage backend (now only LocalVoiceStorage: the server's own disk,
under VOICE_STORAGE_DIR). A recording is always addressed by a path made here from the ids,
{senior_id}/{recording_id}.wav, never taken from the phone.
"""

import os
import shutil
import wave
from abc import ABC, abstractmethod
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
    """Where the recording is stored, relative to the storage root."""
    return f"{senior_id}/{recording_id}.wav"


class VoiceStorage(ABC):
    """Where the recordings are kept. Paths are the ones made by recording_path."""

    @abstractmethod
    async def save(self, upload: UploadFile, path: str) -> float:
        """Store the uploaded WAV file at path, replacing an earlier upload, and return its
        duration in seconds. Raises InvalidRecording, and then nothing is stored.
        """

    @abstractmethod
    async def delete(self, path: str) -> None:
        """Remove one recording; no error if it is not there."""

    @abstractmethod
    async def delete_senior(self, senior_id: UUID) -> None:
        """Remove every stored recording of the senior (consent withdrawn, senior deleted)."""


class LocalVoiceStorage(VoiceStorage):
    """Files on the server's own disk, under VOICE_STORAGE_DIR."""

    @staticmethod
    def _absolute(path: str) -> Path:
        # Read on every call, so a changed setting (e.g. in tests) takes effect at once
        return settings.VOICE_STORAGE_DIR / path

    async def save(self, upload: UploadFile, path: str) -> float:
        target = self._absolute(path)
        target.parent.mkdir(parents=True, exist_ok=True)
        # A half-written file is never taken for a recording: it only gets its name when complete
        partial = target.with_name(target.name + ".part")

        try:
            duration = await receive_recording(upload, partial)
            os.replace(partial, target)
        finally:
            partial.unlink(missing_ok=True)

        return duration

    async def delete(self, path: str) -> None:
        self._absolute(path).unlink(missing_ok=True)

    async def delete_senior(self, senior_id: UUID) -> None:
        shutil.rmtree(settings.VOICE_STORAGE_DIR / str(senior_id), ignore_errors=True)


def get_storage() -> VoiceStorage:
    """The storage backend in use."""
    return LocalVoiceStorage()


async def save_recording(upload: UploadFile, path: str) -> float:
    """Store the uploaded recording and return its duration in seconds (see VoiceStorage.save)."""
    return await get_storage().save(upload, path)


async def delete_recording(path: str) -> None:
    await get_storage().delete(path)


async def delete_senior_recordings(senior_id: UUID) -> None:
    await get_storage().delete_senior(senior_id)


async def receive_recording(upload: UploadFile, destination: Path) -> float:
    """Stream the upload to the local file destination and check it; return the duration in
    seconds. Raises InvalidRecording; the caller removes the file then.

    Shared by the backends: the format can only be checked on a local file.
    """
    size = 0
    with open(destination, "wb") as out:
        while chunk := await upload.read(CHUNK_BYTES):
            size += len(chunk)
            if size > MAX_RECORDING_BYTES:
                raise InvalidRecording(f"The recording can be at most {MAX_RECORDING_BYTES // (1024 * 1024)} MB")
            out.write(chunk)

    return _check_wav(destination)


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
