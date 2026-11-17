# Warianty zadań kognitywnych

## 2. PFT – wydajność liter

| Litera | M (SD) | Względem K | Decyzja |
|---|---|---|---|
| **K** | 10,5 (3,0) | 1,00 | ✅ wariant 1 |
| **P** | 10,3 (3,5) | 0,98 | ✅ – też PROCESS-2 |
| **M** | 9,7 (2,8) | 0,92 | ✅ – rekomendowana przez autorów |
| W | 9,3 (3,8) | 0,89 | ❌ – *w* przed bezdźwięczną czytane jak *f* |
| S | 9,1 (3,4) | 0,87 | ❌ dwuznaki sz, si |
| **L** | 9,1 (3,5) | 0,87 | ✅ – rekomendowana przez autorów |
| **Z** | 9,0 (3,5) | 0,86 | ✅ – rekomendowana przez autorów |
| F | 7,6 (3,2) | 0,72 | ❌ wyraźnie trudniejsza |
| A | 6,8 (3,4) | 0,65 | ❌ wyraźnie trudniejsza |


## 3. SFT – wydajność kategorii
Każde badanie podało zwierzęta i co najmniej jedną inną kategorię u tych samych osób. Dlatego wydajność kategorii liczymy **względem zwierząt w tym samym badaniu**.

| Kategoria | Wynik (60 s) | Zwierzęta w tym badaniu | Względem zwierząt |
|---|---|---|---|
| **zwierzęta** | 14,9 – 22,4 | – | 1,00 |
| **rzeczy, które można kupić w supermarkecie** | 19,2 | 18,6 | **1,03** |
| **części ciała** | 17,7 | 18,3 | **0,97** |
| **ubrania** | 17,8 – ale w **90 s** | 18,6 | ≤ 0,96 |
| **nazwy miast** | 19,3 | 22,4 | **0,86** |
| *nazwy rzek* | 14,7 | 22,4 | 0,66 |
| *przedmioty ostre* | 7,6 / 12,6 | 14,9 / 22,4 | 0,51 / 0,56 |
| *wyroby skórzane* | 9,5 | 18,6 | 0,51 |
---

## 4. Wiersze w `voice.task_variants`

10 wierszy z migracji seedującej. W każdym wierszu `id` to nowe `uuid4`, a `active` = `true`. Pozostałe kolumny są niżej.

### SFT

```json
[
  {
    "task": "SFT", "position": 1, "code": "SFT_ANIMALS",
    "instruction_text": "Wymień jak najwięcej zwierząt. Masz na to minutę.",
    "params": {"category_code": "ANIMALS", "category": "zwierzęta", "time_limit_s": 60, "relative_yield": 1.00, "lexicon": [...]}
  },
  {
    "task": "SFT", "position": 2, "code": "SFT_CITIES",
    "instruction_text": "Wymień jak najwięcej nazw miast, polskich albo zagranicznych. Masz na to minutę.",
    "params": {"category_code": "CITIES", "category": "nazwy miast", "time_limit_s": 60, "relative_yield": 0.86, "lexicon": [...]}
  },
  {
    "task": "SFT", "position": 3, "code": "SFT_BODY_PARTS",
    "instruction_text": "Wymień jak najwięcej części ciała. Masz na to minutę.",
    "params": {"category_code": "BODY_PARTS", "category": "części ciała", "time_limit_s": 60, "relative_yield": 0.97, "lexicon": [...]}
  },
  {
    "task": "SFT", "position": 4, "code": "SFT_CLOTHES",
    "instruction_text": "Wymień jak najwięcej rodzajów ubrań. Masz na to minutę.",
    "params": {"category_code": "CLOTHES", "category": "ubrania", "time_limit_s": 60, "relative_yield": 0.96, "lexicon": [...]}
  },
  {
    "task": "SFT", "position": 5, "code": "SFT_SUPERMARKET",
    "instruction_text": "Wymień jak najwięcej rzeczy, które można kupić w supermarkecie. Masz na to minutę.",
    "params": {"category_code": "SUPERMARKET", "category": "rzeczy, które można kupić w supermarkecie", "time_limit_s": 60, "relative_yield": 1.03, "lexicon": [...]}
  }
]
```

| Pole `params` | Typ | 📱 | Znaczenie |
|---|---|---|---|
| `category_code` | str | | stały kod kategorii (= sufiks `code`) |
| `category` | str | 📱 | nazwa kategorii do wyświetlenia na ekranie |
| `time_limit_s` | int | 📱 | czas zadania w sekundach |
| `relative_yield` | float > 0 | | oczekiwana liczba poprawnych słów względem zwierząt (§3) |
| `lexicon` | list[str], niepusta | | lematy kategorii (małe litery, z polskimi znakami); listy przygotowujemy w osobnym kroku |

### PFT

```json
[
  {
    "task": "PFT", "position": 1, "code": "PFT_K",
    "instruction_text": "Wymień jak najwięcej słów zaczynających się na literę K. Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
    "params": {"letter": "k", "time_limit_s": 60, "relative_yield": 1.00}
  },
  {
    "task": "PFT", "position": 2, "code": "PFT_L",
    "instruction_text": "Wymień jak najwięcej słów zaczynających się na literę L. Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
    "params": {"letter": "l", "time_limit_s": 60, "relative_yield": 0.87}
  },
  {
    "task": "PFT", "position": 3, "code": "PFT_P",
    "instruction_text": "Wymień jak najwięcej słów zaczynających się na literę P. Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
    "params": {"letter": "p", "time_limit_s": 60, "relative_yield": 0.98}
  },
  {
    "task": "PFT", "position": 4, "code": "PFT_Z",
    "instruction_text": "Wymień jak najwięcej słów zaczynających się na literę Z. Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
    "params": {"letter": "z", "time_limit_s": 60, "relative_yield": 0.86}
  },
  {
    "task": "PFT", "position": 5, "code": "PFT_M",
    "instruction_text": "Wymień jak najwięcej słów zaczynających się na literę M. Nie podawaj imion ani nazw miejsc. Masz na to minutę.",
    "params": {"letter": "m", "time_limit_s": 60, "relative_yield": 0.92}
  }
]
```

| Pole `params` | Typ | 📱 | Znaczenie |
|---|---|---|---|
| `letter` | str, 1 znak, mała litera | 📱 | litera zadania |
| `time_limit_s` | int | 📱 | czas zadania w sekundach |
| `relative_yield` | float > 0 | | oczekiwana liczba poprawnych słów względem K (§2) |

`params` sprawdza Pydantic, osobno dla każdego zadania. Telefon dostaje tylko pola z 📱, pozostałe czyta tylko worker.

`instruction_text` czyta TTS na telefonie. Jest w formie „ty”, jak reszta aplikacji. W PFT polecenie zabrania tylko nazw własnych, tak jak u Ponichtery-Kasprzykowskiej i in. (2019). Pozostałe zasady oceny stosuje worker.

---

## Źródła
- Budkowska M. (2021). Fluencja słowna w ocenie logopedycznej. Badania porównawcze w grupie osób młodych i osób w wieku senioralnym. *Logopaedica Lodziensia*, 5, 9–23. [doi:10.18778/2544-7238.05.01](https://doi.org/10.18778/2544-7238.05.01)
- Gliwa R. (2019). Fluencja słowna w zakresie wybranych kategorii nazw własnych i pospolitych w przebiegu otępienia w chorobie Alzheimera. *Polonica*, 39, 45–70. [doi:10.17651/POLON.39.3](https://doi.org/10.17651/POLON.39.3)
- Ponichtera-Kasprzykowska M., Sobów T., Kaźmierski J. (2019). Warianty testu fluencji słownej w diagnostyce otępień – czy wybór liter ma znaczenie? *Psychiatria i Psychologia Kliniczna*, 19(2), 149–157. [doi:10.15557/PiPK.2019.0015](https://doi.org/10.15557/PiPK.2019.0015)
