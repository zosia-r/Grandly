# ml – moduł analizy głosu

Trening modelu na zbiorze PROCESS-2 (angielski) i pakiet `grandly_ml`, z którego voice-worker liczy cechy i wynik sesji po polsku.

## Co gdzie jest

| Katalog | Zawartość |
|---|---|
| `notebooks/` | trening: `00_setup` → `01_preprocessing` → `02_eda` → `03_asr` / `03b_verbatim_prompt` → `04_features` / `04b_pronoun_diagnostics` → `05_models`. Notebooki zostają oryginalne. |
| `src/grandly_ml/` | kod notebooków jako pakiet dla voice-workera (`pip install -e ml`): audio, ASR, cechy (z polskimi regułami zadań), model. Domyślnie po polsku. |
| `models/` | ostateczny model `model_v1.1.0.joblib` (używany przez workera bez zmian) |
| `results/` | wyniki: `05_models_info.json` (kolumny i próg modelu, czyta go `grandly_ml.model`), CV, porównanie precyzji Whispera |
| `reports/` | dokumentacja modułu (niżej) |
| `scripts/` | sprawdzenie pakietu względem notebooków i pomiary pamięci / czasu workera; uruchamiane na serwerze z danymi PROCESS-2 |
| `task_variants/` | dane wariantów zadań (leksykony SFT, jednostki obrazków CTD) i eksport seeda migracji backendu |
| `tests/` | szybkie testy `grandly_ml` bez modeli |
| `data/`, `notes/` | poza repozytorium (`.gitignore`): PROCESS-2 i wyniki pośrednie notebooków |

## Dokumentacja (`reports/`)

- `problem_definition.md` – zadanie, metryki, walidacja (plan sprzed eksperymentów)
- `model_comparison.md` – eksperymenty i wybór ostatecznego modelu
- `PROCESS-2_raport.md` – zbiór danych (streszczenie artykułu)
- `cognitive_tasks.md` – zadania i ich polskie warianty
- `voice_architecture.md` – architektura: telefon, backend, voice-worker, baza, przechowywanie danych
- `caregiver_indicators.md` – co widzi opiekun: wskaźniki, norma osobista, API raportu
- `data_protection.md` – zgoda, retencja, etyka
- `links.md` – źródła

## Zgodność pakietu z notebookami

`grandly_ml` jest kopią kodu notebooków, a nie odwrotnie: notebooki go nie importują. `scripts/check_grandly_ml.py` (na serwerze, z danymi PROCESS-2) sprawdza, że pakiet w ustawieniach angielskich odtwarza cechy zapisane przez notebooki i wynik modelu. Zmiana w liczeniu cech = nowa `PIPELINE_VERSION` w `src/grandly_ml/config.py`.

## Testy

Z katalogu `ml/`, w środowisku z `requirements.txt`:

```
python -m pytest -q
```

Testy, które potrzebują Morfeusza albo innych ciężkich pakietów, pomijają się same, gdy ich nie ma.

Testy pętli voice-workera (bez bazy, modeli i Storage), z katalogu głównego repozytorium:

```
python -m pytest -q voice-worker/tests
```

Oba zestawy puszcza CI (`.github/workflows/ml-tests.yml`) przy każdej zmianie w `ml/src`, `ml/tests`, modelu, `voice-worker/` albo `backend/app/`.

## Voice-worker

Obraz, uruchamianie i logi: `voice-worker/Dockerfile`, `docker-compose.yml` (profil `voice`) i `deploy/README.md` („Voice-worker”).
