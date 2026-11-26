"""drop voice baselines

The personal norm is computed from the features when the caregiver reads the report,
so the stored statistics are not needed.

Revision ID: 6f2c8e1a4d37
Revises: 3e7a1c5d9b42
Create Date: 2026-11-26 12:00:00.000000

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = '6f2c8e1a4d37'
down_revision: Union[str, Sequence[str], None] = '3e7a1c5d9b42'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Upgrade schema."""
    op.drop_table('baselines', schema='voice')
    op.execute("DROP TYPE voice.voice_baseline_state")


def downgrade() -> None:
    """Downgrade schema."""
    # The table comes back empty, as before the first session
    op.create_table('baselines',
    sa.Column('id', sa.UUID(), nullable=False),
    sa.Column('senior_id', sa.UUID(), nullable=False),
    sa.Column('metric', sa.Text(), nullable=False),
    sa.Column('pipeline_version', sa.Text(), nullable=False),
    sa.Column('median', sa.Float(), nullable=True),
    sa.Column('mad', sa.Float(), nullable=True),
    sa.Column('ewma', sa.Float(), nullable=True),
    sa.Column('n_sessions', sa.Integer(), server_default='0', nullable=False),
    sa.Column('state', sa.Enum('CALIBRATING', 'ACTIVE', name='voice_baseline_state', schema='voice'), server_default='CALIBRATING', nullable=False),
    sa.Column('consecutive_deviations', sa.Integer(), server_default='0', nullable=False),
    sa.Column('updated_at', sa.DateTime(timezone=True), server_default=sa.text('now()'), nullable=False),
    sa.ForeignKeyConstraint(['senior_id'], ['seniors.id'], ondelete='CASCADE'),
    sa.PrimaryKeyConstraint('id'),
    sa.UniqueConstraint('senior_id', 'metric', 'pipeline_version', name='uq_baselines_senior_id_metric_pipeline_version'),
    schema='voice'
    )
