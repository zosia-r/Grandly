"""standalone seniors

Revision ID: 7c4e2b9f1a58
Revises: 6f2c8e1a4d37
Create Date: 2026-11-28 12:00:00.000000

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = '7c4e2b9f1a58'
down_revision: Union[str, Sequence[str], None] = '6f2c8e1a4d37'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Upgrade schema."""
    op.create_table('standalone_seniors',
    sa.Column('id', sa.UUID(), nullable=False),
    sa.Column('firebase_uid', sa.String(length=128), nullable=False),
    sa.Column('timezone', sa.String(length=64), server_default='Europe/Warsaw', nullable=False),
    sa.Column('created_at', sa.DateTime(timezone=True), server_default=sa.text('now()'), nullable=False),
    sa.Column('blocked_at', sa.DateTime(timezone=True), nullable=True),
    sa.PrimaryKeyConstraint('id', name='standalone_seniors_pkey')
    )
    op.create_index('ix_standalone_seniors_firebase_uid', 'standalone_seniors', ['firebase_uid'], unique=True)

    op.add_column('image_generations', sa.Column('standalone_senior_id', sa.UUID(), nullable=True))
    op.alter_column('image_generations', 'senior_id', existing_type=sa.UUID(), nullable=True)
    op.create_foreign_key(
        'image_generations_standalone_senior_id_fkey', 'image_generations', 'standalone_seniors',
        ['standalone_senior_id'], ['id'], ondelete='CASCADE',
    )
    op.create_index(
        'ix_image_generations_standalone_senior_id_created_at', 'image_generations',
        ['standalone_senior_id', 'created_at'], unique=False,
    )
    op.create_check_constraint(
        'ck_image_generations_one_requester', 'image_generations',
        'num_nonnulls(senior_id, standalone_senior_id) = 1',
    )


def downgrade() -> None:
    """Downgrade schema."""
    op.execute('DELETE FROM image_generations WHERE senior_id IS NULL')
    op.drop_constraint('ck_image_generations_one_requester', 'image_generations', type_='check')
    op.drop_index('ix_image_generations_standalone_senior_id_created_at', table_name='image_generations')
    op.drop_constraint('image_generations_standalone_senior_id_fkey', 'image_generations', type_='foreignkey')
    op.alter_column('image_generations', 'senior_id', existing_type=sa.UUID(), nullable=False)
    op.drop_column('image_generations', 'standalone_senior_id')
    op.drop_index('ix_standalone_seniors_firebase_uid', table_name='standalone_seniors')
    op.drop_table('standalone_seniors')
