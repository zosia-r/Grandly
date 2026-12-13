from pathlib import Path
from typing import Literal

from pydantic import field_validator, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


# Resolve absolute path to the root directory (.env file location)
ROOT_DIR = Path(__file__).resolve().parent.parent.parent.parent
ENV_PATH = ROOT_DIR / ".env"


class Settings(BaseSettings):
    PROJECT_NAME: str = "ZPI Backend"
    API_V1_STR: str = "/api/v1"

    # PostgreSQL configuration
    POSTGRES_USER: str
    POSTGRES_PASSWORD: str
    POSTGRES_HOST: str
    POSTGRES_PORT: int
    POSTGRES_DB: str

    # Origins allowed to call the API from a browser (the caregiver panel; Vite's default port)
    CORS_ORIGINS: list[str] = ["http://localhost:5173", "http://127.0.0.1:5173"]

    # Service account key of the Firebase project (the same one as VITE_FIREBASE_PROJECT_ID of the frontend).
    # A relative path is resolved against the repository root, so it works from any working directory.
    FIREBASE_CREDENTIALS_PATH: Path

    @field_validator("FIREBASE_CREDENTIALS_PATH")
    @classmethod
    def resolve_credentials_path(cls, value: Path) -> Path:
        return value if value.is_absolute() else (ROOT_DIR / value).resolve()

    # Recordings of the voice exercise until they are processed. A relative path is resolved
    # against the repository root; in the container that is /, so /data/voice
    VOICE_STORAGE_DIR: Path = Path("data/voice")

    @field_validator("VOICE_STORAGE_DIR")
    @classmethod
    def resolve_voice_storage_dir(cls, value: Path) -> Path:
        return value if value.is_absolute() else (ROOT_DIR / value).resolve()

    # Where the recordings of the voice exercise are kept: the server's disk (VOICE_STORAGE_DIR)
    # or a private Azure Blob container. The Azure backend signs in with the connection string,
    # or, without one, with the Azure identity of the machine (needs AZURE_STORAGE_ACCOUNT_URL).
    VOICE_STORAGE_BACKEND: Literal["local", "azure"] = "local"
    AZURE_STORAGE_CONNECTION_STRING: str | None = None
    AZURE_STORAGE_ACCOUNT_URL: str | None = None
    AZURE_STORAGE_CONTAINER: str = "voice-recordings"

    @field_validator("AZURE_STORAGE_CONNECTION_STRING", "AZURE_STORAGE_ACCOUNT_URL", mode="before")
    @classmethod
    def empty_azure_setting_is_unset(cls, value: str | None) -> str | None:
        # docker compose passes an unset variable as an empty string
        return value or None

    # Profile photos of seniors and caregivers: the server's disk (PHOTO_STORAGE_DIR, in the
    # container /data/photos) or a private container in the same Azure storage account
    PHOTO_STORAGE_BACKEND: Literal["local", "azure"] = "local"
    PHOTO_STORAGE_DIR: Path = Path("data/photos")
    PHOTO_STORAGE_CONTAINER: str = "profile-photos"

    @field_validator("PHOTO_STORAGE_DIR")
    @classmethod
    def resolve_photo_storage_dir(cls, value: Path) -> Path:
        return value if value.is_absolute() else (ROOT_DIR / value).resolve()

    @model_validator(mode="after")
    def azure_storage_needs_credentials(self) -> "Settings":
        for name in ("VOICE_STORAGE_BACKEND", "PHOTO_STORAGE_BACKEND"):
            if (
                getattr(self, name) == "azure"
                and not self.AZURE_STORAGE_CONNECTION_STRING
                and not self.AZURE_STORAGE_ACCOUNT_URL
            ):
                raise ValueError(
                    f"{name}=azure needs AZURE_STORAGE_CONNECTION_STRING or AZURE_STORAGE_ACCOUNT_URL"
                )
        return self

    # Web Push keys from `python -m app.core.vapid_keys`; without them no pushes are sent
    VAPID_PRIVATE_KEY: str | None = None
    VAPID_SUBJECT: str | None = None

    # Without a key image generation answers 503
    GEMINI_API_KEY: str | None = None
    GEMINI_IMAGE_MODEL: str = "gemini-3.1-flash-image"
    IMAGE_DAILY_LIMIT: int = 10
    # Seniors without a caregiver register by themselves, so they get less, and all of
    # them together at most the global limit per UTC day
    IMAGE_STANDALONE_DAILY_LIMIT: int = 3
    IMAGE_STANDALONE_GLOBAL_DAILY_LIMIT: int = 300

    @field_validator("GEMINI_API_KEY", mode="before")
    @classmethod
    def empty_gemini_key_is_unset(cls, value: str | None) -> str | None:
        return value or None

    # Separate database for tests
    POSTGRES_TEST_DB: str = "zpi_test"

    @property
    def DATABASE_URL(self) -> str:
        """Asynchronous database URL."""
        return (
            f"postgresql+asyncpg://{self.POSTGRES_USER}:{self.POSTGRES_PASSWORD}"
            f"@{self.POSTGRES_HOST}:{self.POSTGRES_PORT}/{self.POSTGRES_DB}"
        )

    @property
    def TEST_DATABASE_URL(self) -> str:
        """Asynchronous database URL for automated tests."""
        return (
            f"postgresql+asyncpg://{self.POSTGRES_USER}:{self.POSTGRES_PASSWORD}"
            f"@{self.POSTGRES_HOST}:{self.POSTGRES_PORT}/{self.POSTGRES_TEST_DB}"
        )

    @property
    def SYNC_DATABASE_URL(self) -> str:
        """Synchronous database URL for Alembic migrations."""
        return (
            f"postgresql+psycopg2://{self.POSTGRES_USER}:{self.POSTGRES_PASSWORD}"
            f"@{self.POSTGRES_HOST}:{self.POSTGRES_PORT}/{self.POSTGRES_DB}"
        )

    model_config = SettingsConfigDict(
        env_file=ENV_PATH,
        env_file_encoding="utf-8",
        extra="ignore",
    )


settings = Settings()