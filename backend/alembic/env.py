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
# IMPORTY MODELI
# ============================================================

from app.db.session import Base
from app.models import Caregiver, Senior, Reminder, TaskExecution


# ============================================================
# ALEMBIC CONFIG
# ============================================================

import os

from alembic import context

config = context.config

database_url = os.getenv("ALEMBIC_DATABASE_URL")

if database_url:
    config.set_main_option("sqlalchemy.url", database_url)


# Metadata wszystkich modeli
target_metadata = Base.metadata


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
