"""senior sex required

The voice exercise model needs the senior's sex. Seniors added before it was required get FEMALE;
the caregiver can change it in the senior's profile.

Revision ID: 7c4e9b2a1f58
Revises: 6f2c8e1a4d37
Create Date: 2026-11-28 12:00:00.000000

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql


# revision identifiers, used by Alembic.
revision: str = '7c4e9b2a1f58'
down_revision: Union[str, Sequence[str], None] = '6f2c8e1a4d37'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None

SEX = postgresql.ENUM('FEMALE', 'MALE', name='sex', create_type=False)


def upgrade() -> None:
    """Upgrade schema."""
    op.execute("UPDATE seniors SET sex = 'FEMALE' WHERE sex IS NULL")
    op.alter_column('seniors', 'sex', existing_type=SEX, nullable=False)


def downgrade() -> None:
    """Downgrade schema."""
    op.alter_column('seniors', 'sex', existing_type=SEX, nullable=True)
