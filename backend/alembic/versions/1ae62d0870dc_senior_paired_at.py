"""senior paired_at

Revision ID: 1ae62d0870dc
Revises: df9e3b67f646
Create Date: 2026-10-20 22:54:03.300745

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = '1ae62d0870dc'
down_revision: Union[str, Sequence[str], None] = 'df9e3b67f646'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Upgrade schema."""
    op.add_column('seniors', sa.Column('paired_at', sa.DateTime(timezone=True), nullable=True))


def downgrade() -> None:
    """Downgrade schema."""
    op.drop_column('seniors', 'paired_at')
