"""The Azure Blob backend of the profile photos, against an in-memory stand-in for the container."""

from contextlib import asynccontextmanager
from uuid import uuid4

import pytest
from azure.core.exceptions import ResourceNotFoundError, ServiceRequestError

from app.core.config import Settings, settings
from app.services.blob_storage import StorageUnavailable
from app.services.photo_storage import (
    AzurePhotoStorage,
    LocalPhotoStorage,
    PhotoOwner,
    delete_photos,
    get_photo_storage,
    photo_path,
)


class FakeDownload:
    def __init__(self, content: bytes):
        self.content = content

    async def readall(self) -> bytes:
        return self.content


class FakeContainer:
    """The few calls of a ContainerClient the backend uses, keeping the blobs in a dict."""

    def __init__(self):
        self.blobs: dict[str, bytes] = {}
        self.fail_with: Exception | None = None

    def _check(self):
        if self.fail_with is not None:
            raise self.fail_with

    async def upload_blob(self, name, data, overwrite=False):
        self._check()
        if name in self.blobs and not overwrite:
            raise AssertionError("the backend must overwrite")
        self.blobs[name] = data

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


@pytest.fixture
def container(monkeypatch) -> FakeContainer:
    fake = FakeContainer()

    @asynccontextmanager
    async def fake_container(self):
        yield fake

    monkeypatch.setattr(AzurePhotoStorage, "_container", fake_container)
    return fake


def test_photo_path_is_made_from_the_kind_and_the_id():
    owner_id = uuid4()

    assert photo_path(PhotoOwner.SENIOR, owner_id) == f"seniors/{owner_id}.webp"
    assert photo_path(PhotoOwner.CAREGIVER, owner_id) == f"caregivers/{owner_id}.webp"


async def test_save_and_load(container):
    path = photo_path(PhotoOwner.SENIOR, uuid4())

    await AzurePhotoStorage().save(path, b"photo")

    assert container.blobs == {path: b"photo"}
    assert await AzurePhotoStorage().load(path) == b"photo"


async def test_save_again_replaces_the_blob(container):
    path = photo_path(PhotoOwner.SENIOR, uuid4())
    await AzurePhotoStorage().save(path, b"old")

    await AzurePhotoStorage().save(path, b"new")

    assert container.blobs == {path: b"new"}


async def test_load_of_a_missing_photo_returns_none(container):
    assert await AzurePhotoStorage().load(photo_path(PhotoOwner.CAREGIVER, uuid4())) is None


@pytest.mark.parametrize("call", ["save", "load"])
async def test_azure_failure_is_reported_as_storage_unavailable(container, call):
    container.fail_with = ServiceRequestError("unreachable")
    path = photo_path(PhotoOwner.SENIOR, uuid4())

    with pytest.raises(StorageUnavailable):
        if call == "save":
            await AzurePhotoStorage().save(path, b"photo")
        else:
            await AzurePhotoStorage().load(path)


async def test_delete_removes_the_blob_and_ignores_a_missing_one(container):
    path = photo_path(PhotoOwner.SENIOR, uuid4())
    await AzurePhotoStorage().save(path, b"photo")

    await AzurePhotoStorage().delete(path)
    await AzurePhotoStorage().delete(path)

    assert container.blobs == {}


async def test_delete_only_logs_an_azure_failure(container, caplog):
    path = photo_path(PhotoOwner.SENIOR, uuid4())
    await AzurePhotoStorage().save(path, b"photo")
    container.fail_with = ServiceRequestError("unreachable")

    await AzurePhotoStorage().delete(path)

    assert path in container.blobs
    assert "Could not delete a profile photo from Azure" in caplog.text


async def test_delete_photos_removes_each_owners_photo(monkeypatch, container):
    monkeypatch.setattr(settings, "PHOTO_STORAGE_BACKEND", "azure")
    kept, removed = uuid4(), [uuid4(), uuid4()]
    for owner_id in [kept, *removed]:
        await AzurePhotoStorage().save(photo_path(PhotoOwner.SENIOR, owner_id), b"photo")

    await delete_photos(PhotoOwner.SENIOR, removed)

    assert list(container.blobs) == [photo_path(PhotoOwner.SENIOR, kept)]


def test_get_photo_storage_follows_the_setting(monkeypatch):
    assert isinstance(get_photo_storage(), LocalPhotoStorage)

    monkeypatch.setattr(settings, "PHOTO_STORAGE_BACKEND", "azure")

    assert isinstance(get_photo_storage(), AzurePhotoStorage)


def test_azure_photo_storage_needs_credentials():
    with pytest.raises(ValueError, match="PHOTO_STORAGE_BACKEND=azure needs"):
        Settings(
            VOICE_STORAGE_BACKEND="local",
            PHOTO_STORAGE_BACKEND="azure",
            AZURE_STORAGE_CONNECTION_STRING="",
            AZURE_STORAGE_ACCOUNT_URL="",
        )
