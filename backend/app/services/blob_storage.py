"""What the stores of files (voice recordings, profile photos) share: the Azure Blob sign-in."""

from collections.abc import AsyncIterator
from contextlib import AsyncExitStack, asynccontextmanager

from azure.identity.aio import DefaultAzureCredential
from azure.storage.blob.aio import BlobServiceClient, ContainerClient

from app.core.config import settings


class StorageUnavailable(RuntimeError):
    """The storage service is unreachable or refuses access."""


@asynccontextmanager
async def azure_container(name: str) -> AsyncIterator[ContainerClient]:
    """A client of the container in the storage account, signed in with the connection string,
    or, without one, with the identity of the machine (or `az login` on a developer's computer).
    """
    async with AsyncExitStack() as stack:
        if settings.AZURE_STORAGE_CONNECTION_STRING:
            service = BlobServiceClient.from_connection_string(settings.AZURE_STORAGE_CONNECTION_STRING)
        else:
            credential = await stack.enter_async_context(DefaultAzureCredential())
            service = BlobServiceClient(settings.AZURE_STORAGE_ACCOUNT_URL, credential=credential)

        await stack.enter_async_context(service)
        yield service.get_container_client(name)
