from pathlib import Path

from pydantic import field_validator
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

    # Web Push keys from `python -m app.core.vapid_keys`; without them no pushes are sent
    VAPID_PRIVATE_KEY: str | None = None
    VAPID_SUBJECT: str | None = None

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