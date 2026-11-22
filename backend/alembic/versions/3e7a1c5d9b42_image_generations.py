"""image generations

Revision ID: 3e7a1c5d9b42
Revises: b21f3d94cf4e
Create Date: 2026-11-22 12:00:00.000000

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = '3e7a1c5d9b42'
down_revision: Union[str, Sequence[str], None] = 'b21f3d94cf4e'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Upgrade schema."""
    op.create_table('image_generations',
    sa.Column('id', sa.UUID(), nullable=False),
    sa.Column('senior_id', sa.UUID(), nullable=False),
    sa.Column('created_at', sa.DateTime(timezone=True), server_default=sa.text('now()'), nullable=False),
    sa.ForeignKeyConstraint(['senior_id'], ['seniors.id'], name='image_generations_senior_id_fkey', ondelete='CASCADE'),
    sa.PrimaryKeyConstraint('id', name='image_generations_pkey')
    )
    op.create_index('ix_image_generations_senior_id_created_at', 'image_generations', ['senior_id', 'created_at'], unique=False)


def downgrade() -> None:
    """Downgrade schema."""
    op.drop_index('ix_image_generations_senior_id_created_at', table_name='image_generations')
    op.drop_table('image_generations')
