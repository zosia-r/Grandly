"""merge standalone seniors and senior sex required

Both revisions came from 6f2c8e1a4d37 on separate branches and touch different tables, so nothing
is changed here; this only joins them into one head.

Revision ID: e5b8d2f47a13
Revises: 7c4e2b9f1a58, 7c4e9b2a1f58
Create Date: 2026-11-29 12:00:00.000000

"""
from typing import Sequence, Union


# revision identifiers, used by Alembic.
revision: str = 'e5b8d2f47a13'
down_revision: Union[str, Sequence[str], None] = ('7c4e2b9f1a58', '7c4e9b2a1f58')
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Upgrade schema."""


def downgrade() -> None:
    """Downgrade schema."""
