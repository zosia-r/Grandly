"""Generate a VAPID key pair for Web Push:

    python -m app.core.vapid_keys

The private key goes into the root .env of the backend, the public one into
web-caregiver/.env. A new pair makes every saved browser subscription invalid.
"""

from base64 import urlsafe_b64encode

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import ec


def _b64url(data: bytes) -> str:
    return urlsafe_b64encode(data).rstrip(b"=").decode()


def generate_vapid_keys() -> tuple[str, str]:
    """A new (private, public) pair as URL-safe Base64, the format browsers and pywebpush take."""
    key = ec.generate_private_key(ec.SECP256R1())
    private = key.private_numbers().private_value.to_bytes(32, "big")
    public = key.public_key().public_bytes(
        serialization.Encoding.X962, serialization.PublicFormat.UncompressedPoint
    )
    return _b64url(private), _b64url(public)


if __name__ == "__main__":
    private_key, public_key = generate_vapid_keys()
    print("# .env (backend), keep it secret")
    print(f"VAPID_PRIVATE_KEY={private_key}")
    print()
    print("# web-caregiver/.env")
    print(f"VITE_VAPID_PUBLIC_KEY={public_key}")
