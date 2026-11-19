"""The shape of voice.task_variants.params per task (schemas only, no database)."""

import pytest
from pydantic import ValidationError

from app.models.voice import VoiceTask
from app.schemas.voice import CtdParams, PftParams, SftParams, validate_variant_params

SFT = {
    "category_code": "ANIMALS",
    "category": "zwierzęta",
    "time_limit_s": 60,
    "relative_yield": 1.0,
    "lexicon": ["kot", "pies"],
}
PFT = {"letter": "k", "time_limit_s": 60, "relative_yield": 0.87}
CTD = {
    "image_key": "ctd_cookie_theft",
    "min_s": 15,
    "max_s": 180,
    "info_units": {"chłopiec": ["chłopiec", "syn"], "ciastko": ["ciastko"]},
    "reference": "Chłopiec stoi na taborecie i podaje ciastko siostrze.",
}


@pytest.mark.parametrize(
    ("task", "params", "schema"),
    [(VoiceTask.SFT, SFT, SftParams), (VoiceTask.PFT, PFT, PftParams), (VoiceTask.CTD, CTD, CtdParams)],
)
def test_valid_params(task, params, schema):
    assert isinstance(validate_variant_params(task, params), schema)


def test_params_of_another_task_are_rejected():
    with pytest.raises(ValidationError):
        validate_variant_params(VoiceTask.SFT, PFT)


@pytest.mark.parametrize(
    ("task", "params"),
    [
        # Unknown field
        (VoiceTask.PFT, {**PFT, "extra": 1}),
        # Missing field
        (VoiceTask.SFT, {key: value for key, value in SFT.items() if key != "lexicon"}),
        (VoiceTask.SFT, {**SFT, "lexicon": []}),
        (VoiceTask.SFT, {**SFT, "category_code": "animals"}),
        (VoiceTask.SFT, {**SFT, "relative_yield": 0}),
        (VoiceTask.PFT, {**PFT, "letter": "K"}),
        (VoiceTask.PFT, {**PFT, "letter": "ka"}),
        (VoiceTask.PFT, {**PFT, "time_limit_s": 0}),
        (VoiceTask.CTD, {**CTD, "min_s": 180, "max_s": 15}),
        (VoiceTask.CTD, {**CTD, "info_units": {}}),
        (VoiceTask.CTD, {**CTD, "info_units": {"chłopiec": []}}),
        (VoiceTask.CTD, {**CTD, "image_key": "Cookie Theft.png"}),
        (VoiceTask.CTD, {**CTD, "reference": ""}),
    ],
)
def test_invalid_params_are_rejected(task, params):
    with pytest.raises(ValidationError):
        validate_variant_params(task, params)


def test_polish_letter_is_valid():
    assert validate_variant_params(VoiceTask.PFT, {**PFT, "letter": "ż"}).letter == "ż"
