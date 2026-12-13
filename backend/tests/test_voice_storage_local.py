"""The local-disk backend of the voice recordings (VOICE_STORAGE_DIR)."""

import os
from datetime import datetime, timezone
from uuid import uuid4

import pytest

from app.core.config import settings
from app.services.voice_storage import LocalVoiceStorage, RecordingNotFound, download_recording, recording_path


@pytest.fixture
def storage_dir(tmp_path, monkeypatch):
    directory = tmp_path / "voice"
    monkeypatch.setattr(settings, "VOICE_STORAGE_DIR", directory)
    monkeypatch.setattr(settings, "VOICE_STORAGE_BACKEND", "local")
    return directory


async def test_download_copies_the_recording_and_keeps_it(storage_dir, tmp_path):
    path = recording_path(uuid4(), uuid4())
    stored = storage_dir / path
    stored.parent.mkdir(parents=True)
    stored.write_bytes(b"RIFF audio")
    destination = tmp_path / "copy.wav"

    await download_recording(path, destination)

    assert destination.read_bytes() == b"RIFF audio"
    # The recording stays until the worker deletes it
    assert stored.exists()


async def test_download_of_a_missing_recording_raises_not_found(storage_dir, tmp_path):
    destination = tmp_path / "copy.wav"

    with pytest.raises(RecordingNotFound):
        await LocalVoiceStorage().download(recording_path(uuid4(), uuid4()), destination)

    assert not destination.exists()


async def test_list_files_gives_every_file_with_its_time(storage_dir):
    path = recording_path(uuid4(), uuid4())
    stored = storage_dir / path
    stored.parent.mkdir(parents=True)
    stored.write_bytes(b"RIFF audio")
    written = datetime(2027, 1, 1, tzinfo=timezone.utc)
    os.utime(stored, (written.timestamp(), written.timestamp()))

    files = await LocalVoiceStorage().list_files()

    assert [(f.path, f.modified_at) for f in files] == [(path, written)]


async def test_list_files_of_a_storage_not_created_yet(storage_dir):
    assert await LocalVoiceStorage().list_files() == []
