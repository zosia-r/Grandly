from pydantic import BaseModel


class SeniorCreate(BaseModel):
    name: str


class SeniorResponse(BaseModel):
    id: int
    name: str

    model_config = {
        "from_attributes": True
    }