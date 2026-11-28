# Wskaźniki głosowe na panelu opiekuna

> Kod: `backend/app/services/voice_norm.py` (norma, wskaźniki), `voice_report.py` (raport), endpoint w `api/v1/seniors.py`.
> Architektura modułu: `voice_architecture.md`.

## TL;DR
- **Główny wskaźnik: „Ogólny wskaźnik sprawności”**, wynik modelu ML w skali 0–100 (więcej = lepiej).
- **4 wskaźniki zadań:** słowa z kategorii (SFT), słowa na literę (PFT), elementy opisanego obrazka (CTD), udział mowy w opisie (CTD).
- **Wszystkie w tym samym kierunku: więcej = lepiej.**
- **Każdy wskaźnik porównujemy z normą osobistą seniora**, a nie z innymi ludźmi ani z progiem. Opiekun widzi „jak zwykle” albo „ostatnio trochę niżej niż zwykle”, nigdy ocenę ani diagnozę.
- **Prawdopodobieństwo choroby nie trafia do API.** Zostaje w `voice.scores`.
- **Normę liczymy przy odczycie** raportu, z zapisanych cech i wyników. Nic jej nie zapisuje w bazie.
- **Endpoint:** `GET /seniors/{senior_id}/voice/report`, tylko dla opiekuna seniora.

## 1. Wskaźniki

| Klucz w API | Nazwa dla opiekuna | Z czego | Wartość w API | `max` |
|---|---|---|---|---|
| `OVERALL.index` | **Ogólny wskaźnik sprawności** | `voice.scores.probability` | `100 × (1 − probability)` | 100 |
| `SFT.correct_words` | Słowa z kategorii | `t1_n_correct` | liczba poprawnych słów, np. 18 | – |
| `PFT.correct_words` | Słowa na literę | `t1_n_correct` | liczba poprawnych słów, np. 11 | – |
| `CTD.info_units` | Opis obrazka | `t1_n_info_units` | liczba nazwanych elementów, np. 14 | liczba elementów obrazka (10–22) |
| `CTD.speech_share` | Płynność opisu | `1 − a2_silence_ratio` | część opisu, która jest mową, 0–1 | 1 |

Dlaczego te:
- **Ogólny wskaźnik sprawności** to model z trzech modalności (tekst, pauzy, głos) ze wszystkich zadań sesji, czyli najpełniejsza informacja, jaką mamy. Pokazujemy go jako główny, ale tylko względem normy seniora: samo prawdopodobieństwo nie jest skalibrowane, a model uczył się na nagraniach angielskich i jednym wariancie każdego zadania (`model_comparison.md`).
- **Fluencja słowna (SFT, PFT)** to klasyczny test przesiewowy. Spadek fluencji kategorialnej jest jednym z najwcześniejszych objawów.
- **Jednostki informacyjne** w opisie obrazka to standardowa miara treści mowy w Cookie Theft.
- **Udział mowy** to odwrotność pauz: najsilniejszej grupy cech czasowych w literaturze. Nie zależy od transkrypcji, tylko od VAD. Pokazujemy mowę, a nie ciszę, żeby wszystkie wskaźniki rosły w tę samą stronę.

### Warianty
Warianty zadań nie są równie trudne: litera L daje średnio 0,87 tego, co K, a miasta 0,86 tego, co zwierzęta (`cognitive_tasks.md` §1–2). Obrazki mają od 10 do 22 jednostek. Dlatego norma liczy się w skali, w której warianty są porównywalne:
- słowa ÷ `relative_yield` wariantu (z `task_variants.params`);
- jednostki ÷ liczba jednostek obrazka.

API pokazuje jednak **surowe liczby** („11 słów na L”), a pasmo normy przelicza z powrotem na skalę wariantu danej sesji („zwykle około 12 na L”). Ogólnego wskaźnika nie korygujemy, bo nie mamy dla modelu trudności wariantów; różnice między wariantami poszerzają jego pasmo.

## 2. Norma osobista

Dla każdego wskaźnika osobno, z jego **poprawnych wartości**: nagranie dobrej jakości i policzona cecha. Ogólny wskaźnik liczy się tylko z **pełnej sesji**: wszystkie 3 zadania nagrane i każde dobrej jakości. Brakujące zadanie model uzupełnia medianami z treningu, więc wynik sesji niepełnej przesuwa się z powodu, który nie dotyczy seniora.

| Krok | Reguła | Stała w `voice_norm.py` |
|---|---|---|
| Kalibracja | pierwsze 5 wartości (pełny cykl wariantów): stan `CALIBRATING`, nic nie oceniamy | `CALIBRATION_SESSIONS = 5` |
| Zwykły poziom | mediana z co najwyżej 15 **poprzednich** wartości (bez bieżącej) | `WINDOW = 15` |
| Pasmo | mediana ± 1,5 × 1,4826 × MAD; połowa pasma co najmniej 10% mediany | `LOWER_SPREADS`, `MIN_RELATIVE_SPREAD` |
| Wygładzenie | EWMA, α = 0,4: jeden gorszy dzień nie zmienia obrazu | `EWMA_ALPHA` |
| „Niżej niż zwykle” | EWMA pod pasmem 3 razy z rzędu → `LOWER`; powrót do pasma → `USUAL` | `LOWER_STREAK = 3` |

- Sesja bez wartości danego wskaźnika (pominięte zadanie, BAD) nie przerywa ani nie wydłuża serii.
- **Każda wersja pipeline'u ma własną normę** (`voice.features.pipeline_version`, np. inna precyzja Whispera po zmianie maszyny). Wartości różnych wersji nie są porównywalne. Po zmianie wersji `summary` znów pokazuje kalibrację, a starsze sesje zachowują stan względem normy swojej wersji.
- Okno 15 wartości sprawia, że po długiej, trwałej zmianie zwykły poziom się do niej dostosuje. Wcześniej, przez kilka sesji, pokaże ją jako `LOWER`.
- Wartości wyższe niż zwykle nie mają osobnego stanu.
- **Progi są założeniem.** Bez danych od prawdziwych seniorów nie wiemy, ile fałszywych „niżej” dadzą. Do przejrzenia po pierwszych miesiącach.

## 3. API

`GET /seniors/{senior_id}/voice/report?from=&to=`

- Tylko opiekun seniora; każdy inny dostaje 404.
- `from` / `to` (daty, włącznie, w strefie czasowej seniora, opcjonalne) wybierają, **które sesje są na liście**. Norma liczy się zawsze z całej historii.

```jsonc
{
  "consent": "ACTIVE",                     // NONE / ACTIVE / EXPIRED / WITHDRAWN
  "summary": [                             // ogólny wskaźnik pierwszy, potem wskaźniki zadań
    {"key": "OVERALL.index", "task": null, "state": "USUAL", "sessions_to_calibrate": 0},
    {"key": "SFT.correct_words", "task": "SFT", "state": "CALIBRATING", "sessions_to_calibrate": 2}
  ],
  "sessions": [{                           // od najstarszej
    "id": "…", "status": "DONE", "completed_at": "2026-11-16T09:12:00Z",
    "overall": {"key": "OVERALL.index", "value": 78, "max": 100,
                "state": "USUAL", "usual": 80, "low": 68, "high": 92},
    "tasks": [
      {"task": "PFT", "variant_code": "PFT_L", "quality_status": "OK",
       "metrics": [{"key": "PFT.correct_words", "value": 11, "max": null,
                    "state": "USUAL", "usual": 12.2, "low": 9.5, "high": 14.9}]},
      {"task": "CTD", "variant_code": "CTD_PICNIC", "quality_status": "BAD", "metrics": []}
    ]
  }]
}
```

| Pole | Znaczenie |
|---|---|
| `summary[].state` | stan z najnowszej poprawnej wartości: to jest opis na kafelku |
| `summary[].sessions_to_calibrate` | ile poprawnych wartości jeszcze brakuje, np. „poznajemy zwykły poziom: jeszcze 2 ćwiczenia” |
| `sessions[].status` | `QUEUED` / `PROCESSING`: wyniki za kilka minut; `FAILED`: nie udało się przetworzyć; `DONE` |
| `sessions[].overall` | `null`, gdy sesja nie ma jeszcze wyniku modelu (`QUEUED`, `PROCESSING`, `FAILED`), gdy brakuje któregoś zadania albo gdy któreś nagranie było złej jakości. Model potrzebuje płci seniora, dlatego jest ona obowiązkowa |
| `tasks[]` | tylko wysłane zadania, w kolejności SFT, PFT, CTD |
| `tasks[].variant_code` | np. `PFT_L`, `CTD_PICNIC`; nazwę wariantu tłumaczy front (panel ma PL i EN) |
| `tasks[].quality_status` | wynik kontroli telefonu od uploadu (`OK`, jeśli telefon nie podał), worker może go potem obniżyć do `BAD` (za mało mowy). `BAD`: za krótko, za cicho, za mało mowy, bez wskaźników |
| `metrics[].usual`, `low`, `high` | pasmo normy w skali wariantu tej sesji; `null` w czasie kalibracji; przycięte do 0…`max` |

Sesje `CREATED` / `UPLOADING` (jeszcze na telefonie) i `EXPIRED` (bez nagrań) nie są na liście.

## 4. Przedstawienie graficzne (propozycja dla zespołu panelu)

### Karta na dashboardzie
```
┌ Ćwiczenie głosowe ─────────────────────── ostatnio: 18 lis ┐
│                                                            │
│  Ogólny wskaźnik sprawności        78      jak zwykle      │
│  ▁▂▂▃▂▂▃▂▂▃▂▂   ░░ zwykły poziom                           │
│                                                            │
│  Słowa z kategorii   17 ubrań            jak zwykle        │
│  Słowa na literę     11 na L             jak zwykle        │
│  Opis obrazka        14 z 21 (Piknik)    trochę niżej      │
│  Płynność opisu      72% mowy            jak zwykle        │
└────────────────────────────────────────────────────────────┘
```
- **Ogólny wskaźnik sprawności na górze i największy:** wartość, opis stanu, sparkline z pasmem.
- **Opis stanu, nie liczba odchylenia:**
  - `CALIBRATING`: „Poznajemy zwykły poziom (jeszcze 2 ćwiczenia)”;
  - `USUAL`: „Jak zwykle”;
  - `LOWER`: „Ostatnio trochę niżej niż zwykle”.
- **Neutralne kolory.** `LOWER` co najwyżej łagodnym akcentem, bez czerwieni, ikon ostrzeżeń i słowa „ryzyko”.
- **Przy każdej wartości wariant** („na L”, „Piknik”), bo surowe liczby różnią się między wariantami.

### Opis ogólnego wskaźnika (tekst do i18n)
> Ogólny wskaźnik sprawności łączy wyniki wszystkich trzech ćwiczeń: co senior mówi, jak płynnie i jak brzmi jego głos. Wylicza go model uczenia maszynowego. Liczy się porównanie ze zwykłym poziomem seniora, a nie sama liczba. To nie jest diagnoza. Jeśli coś Cię niepokoi, porozmawiaj z lekarzem.

### Wykres wskaźnika, po kliknięciu
```
Słowa na literę
 20 ┤
 15 ┤░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░░    ░ zwykły poziom (pasmo normy)
 10 ┤●──●──●──●──●──●──●  ●──●          ○ nagranie złej jakości
  5 ┤                   ○
    └──┬──┬──┬──┬──┬──┬──┬──┬──┬──
      wrz         paź         lis
```
- Linia z surowymi wartościami, pasmo `low`–`high` w tle (od 6. sesji).
- Dymek: data, wariant, wartość i zwykły poziom, np. „4 lis · litera L · 11 słów (zwykle ok. 12)”.
- Tydzień bez sesji to przerwa w linii, a nie zero.

### Czego unikać
- **Prawdopodobieństwa i procentu ryzyka.** API ich nie zwraca.
- **Progów i stref** („Próg”, „Konsultacja”): ocena jest tylko względem normy seniora.
- **„Zmiana vs. ubiegły tydzień”:** kolejne tygodnie mają różne warianty; zmianę pokazuje stan normy.

## 5. Nie na panel (na razie)

| Kandydat | Dlaczego nie |
|---|---|
| **Prawdopodobieństwo z modelu**, także per zadanie | nieskalibrowane; sugeruje diagnozę. Pokazujemy tylko ogólny wskaźnik względem normy |
| **eGeMAPS** (F0, jitter, shimmer, MFCC…) | niezrozumiałe; zależą od telefonu i otoczenia bardziej niż od seniora |
| **Powtórzenia, przebieg minuty, tempo mowy, „yyy”, MATTR** | zrozumiałe, ale to kolejne liczby na karcie. Można je dodać do API później jako szczegóły |
| **Stosunek zaimków** (`pronoun_ratio`) | po polsku podmiot zwykle się pomija, więc cecha z angielskiego słabo się przenosi |
| **Informatywność, klastry i przełączenia** | abstrakcyjne, wymagają wyjaśnienia |
| **Czas do pierwszego słowa** | zależy od tego, kiedy senior nacisnął start względem instrukcji TTS |

## 6. Do sprawdzenia
1. **Progi normy** (§2) na pierwszych miesiącach danych: ile sesji dostaje `LOWER` bez powodu.
2. **Weryfikacja na polskich nagraniach (krok 7):**
   - czy `n_correct` nie gubi poprawnych słów przez leksykon i lematyzację;
   - czy jednostki informacyjne działają na wszystkich 5 obrazkach;
   - jak bardzo ogólny wskaźnik zależy od wariantu.
