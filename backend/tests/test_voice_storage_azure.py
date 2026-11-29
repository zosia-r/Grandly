"""The Azure Blob backend of the voice recordings, against an in-memory stand-in for the container."""

import io
import wave
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from uuid import uuid4

import pytest
from azure.core.exceptions import ResourceNotFoundError, ServiceRequestError
from fastapi import UploadFile

from app.core.config import Settings, settings
from app.services.voice_storage import (
    AzureVoiceStorage,
    InvalidRecording,
    LocalVoiceStorage,
    RecordingNotFound,
    StorageUnavailable,
    get_storage,
    recording_path,
)


WRITTEN = datetime(2027, 1, 1, tzinfo=timezone.utc)


class FakeBlob:
    def __init__(self, name: str, last_modified: datetime):
        self.name = name
        self.last_modified = last_modified


class FakeDownload:
    def __init__(self, content: bytes):
        self.content = content

    async def readinto(self, stream):
        stream.write(self.content)
        return len(self.content)


class FakeContainer:
    """The few calls of a ContainerClient the backend uses, keeping the blobs in a dict."""

    def __init__(self):
        self.blobs: dict[str, bytes] = {}
        self.modified: dict[str, datetime] = {}
        self.fail_with: Exception | None = None

    def _check(self):
        if self.fail_with is not None:
            raise self.fail_with

    async def upload_blob(self, name, data, overwrite=False):
        self._check()
        if name in self.blobs and not overwrite:
            raise AssertionError("the backend must overwrite")
        self.blobs[name] = data.read()
        self.modified[name] = datetime.now(timezone.utc)

    async def download_blob(self, name):
        self._check()
        if name not in self.blobs:
            raise ResourceNotFoundError("no such blob")
        return FakeDownload(self.blobs[name])

    async def delete_blob(self, name):
        self._check()
        if name not in self.blobs:
            raise ResourceNotFoundError("no such blob")
        del self.blobs[name]

    async def list_blobs(self, name_starts_with=""):
        self._check()
        for name in list(self.blobs):
            if name.startswith(name_starts_with):
                yield FakeBlob(name, self.modified.get(name, WRITTEN))


@pytest.fixture
def container(monkeypatch) -> FakeContainer:
    fake = FakeContainer()

    @asynccontextmanager
    async def fake_container(self):
        yield fake

    monkeypatch.setattr(AzureVoiceStorage, "_container", fake_container)
    return fake


def wav(seconds: float = 2.0) -> bytes:
    out = io.BytesIO()
    with wave.open(out, "wb") as recording:
        recording.setnchannels(1)
        recording.setsampwidth(2)
        recording.setframerate(16_000)
        recording.writeframes(b"\x00\x00" * int(16_000 * seconds))
    return out.getvalue()


def upload(content: bytes) -> UploadFile:
    return UploadFile(io.BytesIO(content), filename="recording.wav")


async def test_save_uploads_the_blob_and_returns_the_duration(container):
    path = recording_path(uuid4(), uuid4())

    duration = await AzureVoiceStorage().save(upload(wav(seconds=2.5)), path)

    assert duration == 2.5
    assert container.blobs == {path: wav(seconds=2.5)}


async def test_save_again_replaces_the_blob(container):
    path = recording_path(uuid4(), uuid4())
    await AzureVoiceStorage().save(upload(wav(seconds=2)), path)

    await AzureVoiceStorage().save(upload(wav(seconds=3)), path)

    assert container.blobs == {path: wav(seconds=3)}


async def test_save_does_not_upload_an_invalid_recording(container):
    with pytest.raises(InvalidRecording):
        await AzureVoiceStorage().save(upload(b"not a recording"), recording_path(uuid4(), uuid4()))

    assert container.blobs == {}


async def test_save_reports_an_azure_failure_as_storage_unavailable(container):
    container.fail_with = ServiceRequestError("unreachable")

    with pytest.raises(StorageUnavailable):
        await AzureVoiceStorage().save(upload(wav()), recording_path(uuid4(), uuid4()))

    assert container.blobs == {}


async def test_download_copies_the_blob_to_a_local_file(container, tmp_path):
    path = recording_path(uuid4(), uuid4())
    container.blobs = {path: wav(seconds=2)}
    destination = tmp_path / "recording.wav"

    await AzureVoiceStorage().download(path, destination)

    assert destination.read_bytes() == wav(seconds=2)
    # The blob stays until the worker deletes it
    assert path in container.blobs


async def test_download_of_a_missing_blob_raises_not_found(container, tmp_path):
    destination = tmp_path / "recording.wav"

    with pytest.raises(RecordingNotFound):
        await AzureVoiceStorage().download(recording_path(uuid4(), uuid4()), destination)

    assert not destination.exists()


async def test_download_reports_an_azure_failure_as_storage_unavailable(container, tmp_path):
    path = recording_path(uuid4(), uuid4())
    container.blobs = {path: wav()}
    container.fail_with = ServiceRequestError("unreachable")
    destination = tmp_path / "recording.wav"

    with pytest.raises(StorageUnavailable):
        await AzureVoiceStorage().download(path, destination)

    assert not destination.exists()


async def test_delete_removes_one_blob(container):
    kept, removed = recording_path(uuid4(), uuid4()), recording_path(uuid4(), uuid4())
    container.blobs = {kept: b"a", removed: b"b"}

    await AzureVoiceStorage().delete(removed)

    assert container.blobs == {kept: b"a"}


async def test_delete_of_a_missing_blob_is_not_an_error(container):
    await AzureVoiceStorage().delete(recording_path(uuid4(), uuid4()))


async def test_delete_senior_removes_only_the_seniors_blobs(container):
    senior_id, other_id = uuid4(), uuid4()
    mine = [recording_path(senior_id, uuid4()) for _ in range(3)]
    theirs = recording_path(other_id, uuid4())
    container.blobs = {**{name: b"x" for name in mine}, theirs: b"y"}

    await AzureVoiceStorage().delete_senior(senior_id)

    assert container.blobs == {theirs: b"y"}


async def test_list_files_gives_every_blob_with_its_time(container):
    names = [recording_path(uuid4(), uuid4()) for _ in range(2)]
    container.blobs = {name: b"x" for name in names}

    files = await AzureVoiceStorage().list_files()

    assert sorted((f.path, f.modified_at) for f in files) == sorted((name, WRITTEN) for name in names)


async def test_list_files_reports_an_azure_failure_as_storage_unavailable(container):
    container.fail_with = ServiceRequestError("unreachable")

    with pytest.raises(StorageUnavailable):
        await AzureVoiceStorage().list_files()


async def test_a_failed_delete_is_logged_not_raised(container, caplog):
    container.blobs = {"a/b.wav": b"x"}
    container.fail_with = ServiceRequestError("unreachable")

    await AzureVoiceStorage().delete("a/b.wav")
    await AzureVoiceStorage().delete_senior(uuid4())

    assert container.blobs == {"a/b.wav": b"x"}
    assert "Could not delete" in caplog.text


def test_the_backend_follows_the_setting(monkeypatch):
    monkeypatch.setattr(settings, "VOICE_STORAGE_BACKEND", "local")
    assert isinstance(get_storage(), LocalVoiceStorage)

    monkeypatch.setattr(settings, "VOICE_STORAGE_BACKEND", "azure")
    assert isinstance(get_storage(), AzureVoiceStorage)


def settings_with(**values) -> Settings:
    # Without the .env file: only what the test says
    return Settings(
        _env_file=None,
        POSTGRES_USER="u",
        POSTGRES_PASSWORD="p",
        POSTGRES_HOST="h",
        POSTGRES_PORT=5432,
        POSTGRES_DB="d",
        FIREBASE_CREDENTIALS_PATH="/dev/null",
        **values,
    )


def test_azure_backend_needs_credentials():
    with pytest.raises(ValueError, match="AZURE_STORAGE"):
        settings_with(VOICE_STORAGE_BACKEND="azure")

    # An unset variable passed by docker compose is an empty string
    with pytest.raises(ValueError, match="AZURE_STORAGE"):
        settings_with(VOICE_STORAGE_BACKEND="azure", AZURE_STORAGE_CONNECTION_STRING="")


def test_azure_backend_accepts_a_connection_string_or_an_account_url():
    settings_with(VOICE_STORAGE_BACKEND="azure", AZURE_STORAGE_CONNECTION_STRING="UseDevelopmentStorage=true")
    settings_with(VOICE_STORAGE_BACKEND="azure", AZURE_STORAGE_ACCOUNT_URL="https://x.blob.core.windows.net")


def test_local_backend_needs_no_azure_settings():
    assert settings_with().VOICE_STORAGE_BACKEND == "local"
