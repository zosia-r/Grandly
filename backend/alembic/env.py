from logging.config import fileConfig
from pathlib import Path
import sys

from sqlalchemy import engine_from_config
from sqlalchemy import pool

from alembic import context


# ============================================================
# PATH
# ============================================================

BASE_DIR = Path(__file__).resolve().parent.parent

if str(BASE_DIR) not in sys.path:
    sys.path.insert(0, str(BASE_DIR))


# ============================================================
# MODELS
# ============================================================

from app.db.session import Base
import app.models  # noqa: F401  (registers all models on Base.metadata)


# ============================================================
# ALEMBIC CONFIG
# ============================================================

import os

from app.core.config import settings

config = context.config

# Same database as the app (from .env); ALEMBIC_DATABASE_URL overrides it,
# e.g. to run the migrations on a temporary database
database_url = os.getenv("ALEMBIC_DATABASE_URL") or settings.SYNC_DATABASE_URL

# "%" has a special meaning in the ini config, a password containing it must be escaped
config.set_main_option("sqlalchemy.url", database_url.replace("%", "%%"))


# Metadata wszystkich modeli
target_metadata = Base.metadata

# Our schemas: public and the voice module's own one
SCHEMAS = {None, "public", "voice"}


def include_name(name, type_, parent_names) -> bool:
    """Compare only our schemas with the models, not every schema in the database."""
    if type_ == "schema":
        return name in SCHEMAS
    return True


# ============================================================
# OFFLINE
# ============================================================

def run_migrations_offline() -> None:
    """
    Uruchamia migracje w trybie offline.
    """

    url = config.get_main_option("sqlalchemy.url")

    context.configure(
        url=url,
        target_metadata=target_metadata,
        literal_binds=True,
        dialect_opts={"paramstyle": "named"},
        compare_type=True,
        include_schemas=True,
        include_name=include_name,
    )

    with context.begin_transaction():
        context.run_migrations()


# ============================================================
# ONLINE
# ============================================================

def run_migrations_online() -> None:
    """
    Uruchamia migracje bezpośrednio na PostgreSQL.
    """

    connectable = engine_from_config(
        config.get_section(config.config_ini_section, {}),
        prefix="sqlalchemy.",
        poolclass=pool.NullPool,
    )

    with connectable.connect() as connection:
        context.configure(
            connection=connection,
            target_metadata=target_metadata,
            compare_type=True,
            include_schemas=True,
            include_name=include_name,
        )

        with context.begin_transaction():
            context.run_migrations()

    connectable.dispose()


# ============================================================
# START
# ============================================================

if context.is_offline_mode():
    run_migrations_offline()
else:
    run_migrations_online()
