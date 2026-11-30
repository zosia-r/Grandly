"""Profile photos of seniors and caregivers, already processed into small WebP images.

Where they go is chosen by PHOTO_STORAGE_BACKEND: LocalPhotoStorage (the server's own disk,
under PHOTO_STORAGE_DIR) or AzurePhotoStorage (a private Blob container). A photo is always
addressed by a path made here from the owner's id, never taken from the client.
"""

import enum
import logging
import os
from abc import ABC, abstractmethod
from contextlib import AbstractAsyncContextManager
from pathlib import Path
from uuid import UUID

from azure.core.exceptions import AzureError, ResourceNotFoundError
from azure.storage.blob.aio import ContainerClient

from app.core.config import settings
from app.services.blob_storage import StorageUnavailable, azure_container

logger = logging.getLogger(__name__)


class PhotoOwner(str, enum.Enum):
    SENIOR = "seniors"
    CAREGIVER = "caregivers"


def photo_path(owner: PhotoOwner, owner_id: UUID) -> str:
    """Where the photo is stored, relative to the storage root."""
    return f"{owner.value}/{owner_id}.webp"


class PhotoStorage(ABC):
    """Where the photos are kept. Paths are the ones made by photo_path."""

    @abstractmethod
    async def save(self, path: str, data: bytes) -> None:
        """Store the photo, replacing an earlier one. Raises StorageUnavailable."""

    @abstractmethod
    async def load(self, path: str) -> bytes | None:
        """The stored photo, None if there is none. Raises StorageUnavailable."""

    @abstractmethod
    async def delete(self, path: str) -> None:
        """Remove the photo; no error if it is not there.

        Called after the database is already up to date, so a failure is only logged.
        """


class LocalPhotoStorage(PhotoStorage):
    """Files on the server's own disk, under PHOTO_STORAGE_DIR."""

    @staticmethod
    def _absolute(path: str) -> Path:
        # Read on every call, so a changed setting (e.g. in tests) takes effect at once
        return settings.PHOTO_STORAGE_DIR / path

    async def save(self, path: str, data: bytes) -> None:
        target = self._absolute(path)
        target.parent.mkdir(parents=True, exist_ok=True)
        # A half-written file is never served: it only gets its name when complete
        partial = target.with_name(target.name + ".part")
        try:
            partial.write_bytes(data)
            os.replace(partial, target)
        finally:
            partial.unlink(missing_ok=True)

    async def load(self, path: str) -> bytes | None:
        try:
            return self._absolute(path).read_bytes()
        except FileNotFoundError:
            return None

    async def delete(self, path: str) -> None:
        self._absolute(path).unlink(missing_ok=True)


class AzurePhotoStorage(PhotoStorage):
    """A private Azure Blob container; the blob name is the path."""

    def _container(self) -> AbstractAsyncContextManager[ContainerClient]:
        return azure_container(settings.PHOTO_STORAGE_CONTAINER)

    async def save(self, path: str, data: bytes) -> None:
        try:
            async with self._container() as container:
                await container.upload_blob(path, data, overwrite=True)
        except AzureError as error:
            logger.error("Could not upload a profile photo to Azure: %s", type(error).__name__)
            raise StorageUnavailable from error

    async def load(self, path: str) -> bytes | None:
        try:
            async with self._container() as container:
                stream = await container.download_blob(path)
                return await stream.readall()
        except ResourceNotFoundError:
            return None
        except AzureError as error:
            logger.error("Could not download a profile photo from Azure: %s", type(error).__name__)
            raise StorageUnavailable from error

    async def delete(self, path: str) -> None:
        try:
            async with self._container() as container:
                await container.delete_blob(path)
        except ResourceNotFoundError:
            pass
        except AzureError as error:
            logger.error("Could not delete a profile photo from Azure: %s", type(error).__name__)


def get_photo_storage() -> PhotoStorage:
    """The storage backend in use."""
    if settings.PHOTO_STORAGE_BACKEND == "azure":
        return AzurePhotoStorage()

    return LocalPhotoStorage()


async def delete_photos(owner: PhotoOwner, owner_ids: list[UUID]) -> None:
    """Remove the photos of deleted seniors or caregivers; a missing one is fine."""
    storage = get_photo_storage()
    for owner_id in owner_ids:
        await storage.delete(photo_path(owner, owner_id))
