from sqlalchemy import select
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.ext.asyncio import AsyncSession

from app.models.standalone_senior import StandaloneSenior
from app.schemas.standalone_senior import StandaloneSeniorRegister


async def register_standalone_senior(
    db: AsyncSession,
    firebase_uid: str,
    data: StandaloneSeniorRegister,
) -> tuple[StandaloneSenior, bool]:
    """Create the account of an anonymous Firebase user, or update the timezone of an existing one.

    The second value tells whether the account has just been created.
    """
    try:
        # Upsert, so two parallel first registrations of the same phone cannot conflict
        created = await db.scalar(
            insert(StandaloneSenior)
            .values(firebase_uid=firebase_uid, timezone=data.timezone)
            .on_conflict_do_nothing(index_elements=["firebase_uid"])
            .returning(StandaloneSenior.id)
        )
        standalone_senior = await db.scalar(
            select(StandaloneSenior)
            .where(StandaloneSenior.firebase_uid == firebase_uid)
            .execution_options(populate_existing=True)
        )
        standalone_senior.timezone = data.timezone
        await db.commit()
        await db.refresh(standalone_senior)
    except SQLAlchemyError:
        await db.rollback()
        raise

    return standalone_senior, created is not None


async def delete_standalone_senior(db: AsyncSession, standalone_senior: StandaloneSenior) -> None:
    """Delete the account; its image history goes with it."""
    try:
        await db.delete(standalone_senior)
        await db.commit()
    except SQLAlchemyError:
        await db.rollback()
        raise
