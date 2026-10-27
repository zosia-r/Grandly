from fastapi import APIRouter, Depends
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.security import get_principal
from app.db.session import get_db
from app.models.caregiver import Caregiver
from app.models.senior import Senior
from app.schemas.category import CategoryResponse
from app.services.category_service import list_categories

router = APIRouter(
    prefix="/categories",
    tags=["Categories"],
)


@router.get("/", response_model=list[CategoryResponse])
async def list_categories_endpoint(
    principal: Caregiver | Senior = Depends(get_principal),
    db: AsyncSession = Depends(get_db),
) -> list[CategoryResponse]:
    """The fixed list of categories; for any signed-in caregiver or senior's phone."""
    return await list_categories(db)
