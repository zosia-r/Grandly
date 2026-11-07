from urllib.parse import urlsplit

from pydantic import BaseModel, Field, field_validator

# The backend sends requests to the endpoint, so only the browsers' own push services are
# accepted, not any address (e.g. one inside our network)
PUSH_SERVICE_HOSTS = (
    "fcm.googleapis.com",  # Chrome, Edge on Android, Opera, Samsung Internet
    "push.services.mozilla.com",  # Firefox
    "push.apple.com",  # Safari
    "notify.windows.com",  # Edge on Windows
)


class PushSubscriptionKeys(BaseModel):
    p256dh: str = Field(min_length=1, max_length=200)
    auth: str = Field(min_length=1, max_length=100)


class PushSubscriptionEndpoint(BaseModel):
    endpoint: str = Field(max_length=2048)

    @field_validator("endpoint")
    @classmethod
    def validate_endpoint(cls, value: str) -> str:
        url = urlsplit(value)
        host = url.hostname or ""
        known = any(host == known or host.endswith(f".{known}") for known in PUSH_SERVICE_HOSTS)

        if url.scheme != "https" or not known:
            raise ValueError("endpoint must be an https address of a browser push service")

        return value


class PushSubscriptionCreate(PushSubscriptionEndpoint):
    """The browser's PushSubscription as JSON.stringify gives it; expirationTime is ignored."""

    keys: PushSubscriptionKeys
