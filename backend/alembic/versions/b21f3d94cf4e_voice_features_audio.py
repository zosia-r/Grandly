"""voice features audio

Revision ID: b21f3d94cf4e
Revises: 8bbd0e34090c
Create Date: 2026-11-20 16:00:00.000000

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql


# revision identifiers, used by Alembic.
revision: str = 'b21f3d94cf4e'
down_revision: Union[str, Sequence[str], None] = '8bbd0e34090c'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Upgrade schema."""
    op.add_column(
        'features',
        sa.Column('audio', postgresql.JSONB(astext_type=sa.Text()), nullable=True),
        schema='voice',
    )


def downgrade() -> None:
    """Downgrade schema."""
    op.drop_column('features', 'audio', schema='voice')
