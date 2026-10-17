"""category code

Revision ID: f832ed0ec2ec
Revises: cb8dcc81d1a5
Create Date: 2026-10-17 21:48:58.655123

"""
from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa


# revision identifiers, used by Alembic.
revision: str = 'f832ed0ec2ec'
down_revision: Union[str, Sequence[str], None] = 'cb8dcc81d1a5'
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    """Upgrade schema."""
    # Existing rows need a value before the column can be NOT NULL
    op.add_column('categories', sa.Column('code', sa.String(length=50), nullable=True))
    op.execute("UPDATE categories SET code = upper(name)")
    op.alter_column('categories', 'code', nullable=False)

    op.drop_constraint('categories_name_key', 'categories', type_='unique')
    op.create_unique_constraint('categories_code_key', 'categories', ['code'])
    op.drop_column('categories', 'icon')
    op.drop_column('categories', 'name')
    op.drop_column('categories', 'color')


def downgrade() -> None:
    """Downgrade schema."""
    op.add_column('categories', sa.Column('color', sa.VARCHAR(length=7), nullable=True))
    op.add_column('categories', sa.Column('icon', sa.VARCHAR(length=50), nullable=True))

    # "MEDICATION" -> "Medication"
    op.add_column('categories', sa.Column('name', sa.VARCHAR(length=100), nullable=True))
    op.execute("UPDATE categories SET name = initcap(code)")
    op.alter_column('categories', 'name', nullable=False)

    op.drop_constraint('categories_code_key', 'categories', type_='unique')
    op.create_unique_constraint('categories_name_key', 'categories', ['name'])
    op.drop_column('categories', 'code')
