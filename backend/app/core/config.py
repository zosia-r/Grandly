from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    PROJECT_NAME: str = "ZPI Backend"
    API_V1_STR: str = "/api/v1"

    # Baza używana przez aplikację.
    # Aplikacja korzysta z asynchronicznego SQLAlchemy + asyncpg.
    DATABASE_URL: str = (
        "postgresql+asyncpg://"
        "dev_user:dev_password@127.0.0.1:5433/zpi_db"
    )

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )


settings = Settings()