"""profile photos

Revision ID: 4b7e1d9c2a6f
Revises: e5b8d2f47a13
Create Date: 2026-11-30 12:00:00.000000

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = '4b7e1d9c2a6f'
down_revision: Union[str, Sequence[str], None] = 'e5b8d2f47a13'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Upgrade schema."""
    op.add_column('seniors', sa.Column('photo_updated_at', sa.DateTime(timezone=True), nullable=True))
    op.add_column('caregivers', sa.Column('photo_updated_at', sa.DateTime(timezone=True), nullable=True))


def downgrade() -> None:
    """Downgrade schema."""
    op.drop_column('caregivers', 'photo_updated_at')
    op.drop_column('seniors', 'photo_updated_at')
