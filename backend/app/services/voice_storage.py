"""Recordings of the voice exercise, kept only until the voice-worker has processed them.

Where they go is up to a storage backend, chosen by VOICE_STORAGE_BACKEND: LocalVoiceStorage
(the server's own disk, under VOICE_STORAGE_DIR) or AzureVoiceStorage (a private Blob
container). A recording is always addressed by a path made here from the ids,
{senior_id}/{recording_id}.wav, never taken from the phone.
"""

import logging
import os
import shutil
import tempfile
import wave
from abc import ABC, abstractmethod
from collections.abc import AsyncIterator
from contextlib import AsyncExitStack, asynccontextmanager
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from uuid import UUID

from azure.core.exceptions import AzureError, ResourceNotFoundError
from azure.identity.aio import DefaultAzureCredential
from azure.storage.blob.aio import BlobServiceClient, ContainerClient
from fastapi import UploadFile

from app.core.config import settings

logger = logging.getLogger(__name__)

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


class StorageUnavailable(RuntimeError):
    """The recording could not be stored: the storage service is unreachable or refuses access."""


class RecordingNotFound(LookupError):
    """There is no recording at the path."""


def recording_path(senior_id: UUID, recording_id: UUID) -> str:
    """Where the recording is stored, relative to the storage root."""
    return f"{senior_id}/{recording_id}.wav"


@dataclass(frozen=True)
class StoredFile:
    # Relative to the storage root, as recording_path makes it
    path: str
    modified_at: datetime


class VoiceStorage(ABC):
    """Where the recordings are kept. Paths are the ones made by recording_path."""

    @abstractmethod
    async def save(self, upload: UploadFile, path: str) -> float:
        """Store the uploaded WAV file at path, replacing an earlier upload, and return its
        duration in seconds. Raises InvalidRecording, and then nothing is stored.
        """

    @abstractmethod
    async def download(self, path: str, destination: Path) -> None:
        """Copy the recording at path to the local file destination (the voice-worker).
        Raises RecordingNotFound or StorageUnavailable, and then destination is not left behind.
        """

    @abstractmethod
    async def delete(self, path: str) -> None:
        """Remove one recording; no error if it is not there."""

    @abstractmethod
    async def delete_senior(self, senior_id: UUID) -> None:
        """Remove every stored recording of the senior (consent withdrawn, senior deleted)."""

    @abstractmethod
    async def list_files(self) -> list[StoredFile]:
        """Every stored file with the time it was last written, to find the ones nothing refers
        to any more. Raises StorageUnavailable.
        """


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

    async def download(self, path: str, destination: Path) -> None:
        try:
            shutil.copyfile(self._absolute(path), destination)
        except FileNotFoundError:
            raise RecordingNotFound(path) from None

    async def delete(self, path: str) -> None:
        self._absolute(path).unlink(missing_ok=True)

    async def delete_senior(self, senior_id: UUID) -> None:
        shutil.rmtree(settings.VOICE_STORAGE_DIR / str(senior_id), ignore_errors=True)

    async def list_files(self) -> list[StoredFile]:
        root = settings.VOICE_STORAGE_DIR
        files = []
        for file in root.rglob("*") if root.is_dir() else ():
            try:
                if file.is_file():
                    modified_at = datetime.fromtimestamp(file.stat().st_mtime, timezone.utc)
                    files.append(StoredFile(file.relative_to(root).as_posix(), modified_at))
            except FileNotFoundError:
                # Deleted meanwhile
                continue
        return files


class AzureVoiceStorage(VoiceStorage):
    """A private Azure Blob container; the blob name is the path.

    The upload is checked on a local temporary file first, so a bad file never reaches Azure.
    Azure being unreachable or refusing access is reported as StorageUnavailable.
    """

    @asynccontextmanager
    async def _container(self) -> AsyncIterator[ContainerClient]:
        async with AsyncExitStack() as stack:
            if settings.AZURE_STORAGE_CONNECTION_STRING:
                service = BlobServiceClient.from_connection_string(settings.AZURE_STORAGE_CONNECTION_STRING)
            else:
                # The identity of the machine (or `az login` on a developer's computer)
                credential = await stack.enter_async_context(DefaultAzureCredential())
                service = BlobServiceClient(settings.AZURE_STORAGE_ACCOUNT_URL, credential=credential)

            await stack.enter_async_context(service)
            yield service.get_container_client(settings.AZURE_STORAGE_CONTAINER)

    async def save(self, upload: UploadFile, path: str) -> float:
        with tempfile.TemporaryDirectory() as directory:
            local = Path(directory) / "upload.wav"
            duration = await receive_recording(upload, local)

            try:
                async with self._container() as container:
                    with open(local, "rb") as data:
                        await container.upload_blob(path, data, overwrite=True)
            except AzureError as error:
                logger.error("Could not upload a voice recording to Azure: %s", type(error).__name__)
                raise StorageUnavailable from error

        return duration

    async def download(self, path: str, destination: Path) -> None:
        try:
            async with self._container() as container:
                stream = await container.download_blob(path)
                with open(destination, "wb") as out:
                    await stream.readinto(out)
        except ResourceNotFoundError:
            destination.unlink(missing_ok=True)
            raise RecordingNotFound(path) from None
        except AzureError as error:
            destination.unlink(missing_ok=True)
            logger.error("Could not download a voice recording from Azure: %s", type(error).__name__)
            raise StorageUnavailable from error

    async def delete(self, path: str) -> None:
        # Called after the database is already up to date, so a failure is logged and the
        # leftover blob is left to the container's lifecycle rule instead of failing the request
        try:
            async with self._container() as container:
                await _delete_blob(container, path)
        except AzureError as error:
            logger.error("Could not delete a voice recording from Azure: %s", type(error).__name__)

    async def delete_senior(self, senior_id: UUID) -> None:
        try:
            async with self._container() as container:
                names = [blob.name async for blob in container.list_blobs(name_starts_with=f"{senior_id}/")]
                for name in names:
                    await _delete_blob(container, name)
        except AzureError as error:
            logger.error(
                "Could not delete the voice recordings of senior %s from Azure: %s", senior_id, type(error).__name__
            )

    async def list_files(self) -> list[StoredFile]:
        try:
            async with self._container() as container:
                return [StoredFile(blob.name, blob.last_modified) async for blob in container.list_blobs()]
        except AzureError as error:
            logger.error("Could not list the voice recordings in Azure: %s", type(error).__name__)
            raise StorageUnavailable from error


async def _delete_blob(container: ContainerClient, name: str) -> None:
    try:
        await container.delete_blob(name)
    except ResourceNotFoundError:
        pass


def get_storage() -> VoiceStorage:
    """The storage backend in use."""
    if settings.VOICE_STORAGE_BACKEND == "azure":
        return AzureVoiceStorage()

    return LocalVoiceStorage()


async def save_recording(upload: UploadFile, path: str) -> float:
    """Store the uploaded recording and return its duration in seconds (see VoiceStorage.save)."""
    return await get_storage().save(upload, path)


async def download_recording(path: str, destination: Path) -> None:
    """Copy a stored recording to a local file (see VoiceStorage.download)."""
    await get_storage().download(path, destination)


async def delete_recording(path: str) -> None:
    await get_storage().delete(path)


async def delete_senior_recordings(senior_id: UUID) -> None:
    await get_storage().delete_senior(senior_id)


async def list_stored_files() -> list[StoredFile]:
    return await get_storage().list_files()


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
