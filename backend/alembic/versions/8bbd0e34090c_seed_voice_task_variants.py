"""seed voice task variants

Revision ID: 8bbd0e34090c
Revises: a700b7c6c39f
Create Date: 2026-11-17 23:31:10.946832

"""
import json
import uuid
from pathlib import Path
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql


# revision identifiers, used by Alembic.
revision: str = '8bbd0e34090c'
down_revision: Union[str, Sequence[str], None] = 'a700b7c6c39f'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None

# The 15 variants (5 per task) chosen in ml/reports/cognitive_tasks.md, written by
# ml/task_variants/export_seed.py. A frozen snapshot: this migration must keep producing the same
# rows, so the file is never edited; changing variants later = a new migration (active = false
# for the old row + a new row, because recordings keep pointing at the variant they used).
DATA_FILE = Path(__file__).resolve().parents[1] / "data" / "8bbd0e34090c_voice_task_variants.json"

task_variants = sa.table(
    "task_variants",
    sa.column("id", sa.UUID()),
    sa.column("task", postgresql.ENUM(name="voice_task", schema="voice", create_type=False)),
    sa.column("position", sa.Integer()),
    sa.column("code", sa.Text()),
    sa.column("instruction_text", sa.Text()),
    sa.column("params", postgresql.JSONB()),
    sa.column("active", sa.Boolean()),
    schema="voice",
)


def _rows() -> list[dict]:
    return json.loads(DATA_FILE.read_text(encoding="utf-8"))


def upgrade() -> None:
    """Upgrade schema."""
    op.bulk_insert(task_variants, [{"id": uuid.uuid4(), "active": True, **row} for row in _rows()])


def downgrade() -> None:
    """Downgrade schema."""
    # Fails while recordings point at these variants (ON DELETE RESTRICT), so used variants stay
    codes = [row["code"] for row in _rows()]
    op.execute(task_variants.delete().where(task_variants.c.code.in_(codes)))
