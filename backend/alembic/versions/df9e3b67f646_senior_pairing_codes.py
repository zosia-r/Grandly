"""senior pairing codes

Revision ID: df9e3b67f646
Revises: f223d65f979b
Create Date: 2026-10-19 16:12:58.697091

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = 'df9e3b67f646'
down_revision: Union[str, Sequence[str], None] = 'f223d65f979b'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Upgrade schema."""
    op.create_table('senior_pairing_codes',
    sa.Column('senior_id', sa.UUID(), nullable=False),
    sa.Column('code_hash', sa.String(length=64), nullable=False),
    sa.Column('expires_at', sa.DateTime(timezone=True), nullable=False),
    sa.ForeignKeyConstraint(['senior_id'], ['seniors.id'], ondelete='CASCADE'),
    sa.PrimaryKeyConstraint('senior_id')
    )
    op.create_index(op.f('ix_senior_pairing_codes_code_hash'), 'senior_pairing_codes', ['code_hash'], unique=True)


def downgrade() -> None:
    """Downgrade schema."""
    op.drop_index(op.f('ix_senior_pairing_codes_code_hash'), table_name='senior_pairing_codes')
    op.drop_table('senior_pairing_codes')
