"""Writes the seed of voice.task_variants (15 rows) for the backend migration 8bbd0e34090c.

Rows = reports/cognitive_tasks.md §4, with the data of §5 (sft_lexicons.json, ctd_params.json).
The output is a frozen snapshot read by the migration; after it is applied, do not change it.
A change of variants later = a new migration with a new file.

    python export_seed.py
"""

import json
from pathlib import Path

HERE = Path(__file__).parent
OUT = HERE.parents[1] / "backend" / "alembic" / "data" / "8bbd0e34090c_voice_task_variants.json"

SFT = [
    # position, category_code, category (shown on the phone), relative_yield, instruction
    (1, "ANIMALS", "zwierzęta", 1.00, "Wymień jak najwięcej zwierząt. Masz na to minutę."),
    (2, "CITIES", "nazwy miast", 0.86, "Wymień jak najwięcej nazw miast, polskich albo zagranicznych. Masz na to minutę."),
    (3, "BODY_PARTS", "części ciała", 0.97, "Wymień jak najwięcej części ciała. Masz na to minutę."),
    (4, "CLOTHES", "ubrania", 0.96, "Wymień jak najwięcej rodzajów ubrań. Masz na to minutę."),
    (5, "SUPERMARKET", "rzeczy, które można kupić w supermarkecie", 1.03,
     "Wymień jak najwięcej rzeczy, które można kupić w supermarkecie. Masz na to minutę."),
]

PFT = [
    # position, letter, relative_yield
    (1, "k", 1.00),
    (2, "l", 0.87),
    (3, "p", 0.98),
    (4, "z", 0.86),
    (5, "m", 0.92),
]

SCENE = "Opisz wszystko, co dzieje się na tym obrazku. Kiedy skończysz, naciśnij przycisk."
STORY = "Te obrazki opowiadają historię. Opowiedz ją od początku do końca. Kiedy skończysz, naciśnij przycisk."
STORY_ONE = "Ten obrazek opowiada historię. Opowiedz ją od początku do końca. Kiedy skończysz, naciśnij przycisk."
CTD = [
    # position, code, instruction
    (1, "CTD_COOKIE_THEFT", SCENE),
    (2, "CTD_BROKEN_WINDOW", STORY),
    (3, "CTD_PICNIC", SCENE),
    (4, "CTD_REFUSED_UMBRELLA", STORY),
    (5, "CTD_CAT_RESCUE", STORY_ONE),
]


def main() -> None:
    lexicons = json.loads((HERE / "sft_lexicons.json").read_text(encoding="utf-8"))
    ctd_data = json.loads((HERE / "ctd_params.json").read_text(encoding="utf-8"))

    rows = []
    for position, category_code, category, relative_yield, instruction in SFT:
        rows.append({
            "task": "SFT", "position": position, "code": f"SFT_{category_code}", "instruction_text": instruction,
            "params": {"category_code": category_code, "category": category, "time_limit_s": 60,
                       "relative_yield": relative_yield, "lexicon": lexicons[category_code]},
        })
    for position, letter, relative_yield in PFT:
        rows.append({
            "task": "PFT", "position": position, "code": f"PFT_{letter.upper()}",
            "instruction_text": f"Wymień jak najwięcej słów zaczynających się na literę {letter.upper()}. "
                                "Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
            "params": {"letter": letter, "time_limit_s": 60, "relative_yield": relative_yield},
        })
    for position, code, instruction in CTD:
        rows.append({
            "task": "CTD", "position": position, "code": code, "instruction_text": instruction,
            "params": {"image_key": code.lower(), "min_s": 15, "max_s": 180,
                       "info_units": ctd_data[code]["info_units"], "reference": ctd_data[code]["reference"]},
        })

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(rows, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"{len(rows)} rows -> {OUT}")


if __name__ == "__main__":
    main()
