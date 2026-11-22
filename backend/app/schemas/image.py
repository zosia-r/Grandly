import enum
from typing import Annotated, Self

from pydantic import BaseModel, BeforeValidator, ConfigDict, Field, model_validator


class ImageCategory(str, enum.Enum):
    MORNING = "MORNING"
    EVENING = "EVENING"
    BIRTHDAY = "BIRTHDAY"
    NAME_DAY = "NAME_DAY"
    CHRISTMAS = "CHRISTMAS"
    EASTER = "EASTER"
    WELL_WISHES = "WELL_WISHES"
    THANKS = "THANKS"
    OTHER = "OTHER"


class ImageLanguage(str, enum.Enum):
    PL = "pl"
    EN = "en"


def _clean_text(value: object) -> object:
    if not isinstance(value, str):
        return value
    return " ".join(value.split()) or None


def _optional_text(max_length: int):
    return Annotated[Annotated[str, Field(max_length=max_length)] | None, BeforeValidator(_clean_text)]


class ImageGenerationRequest(BaseModel):
    category: ImageCategory
    # Caption on the image; the category's default caption when not given
    text: _optional_text(60) = None
    notes: _optional_text(200) = None
    character: _optional_text(60) = None
    # Language of the default caption
    language: ImageLanguage = ImageLanguage.PL

    model_config = ConfigDict(extra="forbid")

    @model_validator(mode="after")
    def _other_needs_notes(self) -> Self:
        if self.category == ImageCategory.OTHER and self.notes is None:
            raise ValueError("notes are required for the OTHER category")
        return self
