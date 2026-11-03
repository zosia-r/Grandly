# Architektura i przechowywanie danych – moduł analizy głosu (SCRUM-203, SCRUM-204)

> Definicja problemu i pipeline ML: `problem_definition.md`. Ochrona danych: `data_protection.md`.

## TL;DR
- **Senior raz w tygodniu** robi 3 zadania głosowe (SFT, PFT, CTD), każde w jednym z **5 wariantów o tej samej trudności**.
- **Telefon:** nagrywa WAV, sprawdza jakość, wysyła nagranie **prosto do Firebase Storage** (region UE) i zgłasza je do API.
- **Backend (FastAPI):** zgoda, sesje, wyniki. Zamknięta sesja trafia do kolejki zadań.
- **Voice-worker (osobny kontener):** VAD → openSMILE → WhisperX → cechy → model → norma osobista → alert. Na koniec usuwa audio i transkrypt.
- **Baza:** ten sam PostgreSQL, **osobny schemat `voice`**, cechy w **JSONB**.
- **Opiekun** widzi trend i wskaźniki. Forma UI do dyskusji.
- **Do decyzji:** technologia kolejki zadań (§3).

## 1. Schemat

```
┌──────────── TELEFON SENIORA ───────────┐
│ 1. Ćwiczenie (instrukcja TTS, 60 s)    │
│ 2. Kontrola jakości (lokalnie)         │
│ 3. Kolejka wysyłki (WorkManager)       │
└──────┬──────────────────────┬──────────┘
       │ upload WAV           │ HTTPS + Firebase ID token
       │ (Firebase SDK)       │ (metadane, zamknięcie sesji)
┌──────▼───────────────┐  ┌───▼────────────────────────────┐
│ FIREBASE STORAGE (UE)│  │ BACKEND API (FastAPI)          │
│ audio + transkrypt   │  │ zgoda, sesje, wyniki → kolejka │
│ do czasu przetworz.  │  └───┬────────────────────────────┘
└──────▲───────────────┘      │ zadanie
       │ odczyt / zapis /     │
       │ usunięcie (Admin SDK)│
┌──────┴──────────────────────▼──────────┐
│ VOICE-WORKER                           │
│ VAD → openSMILE → WhisperX → cechy     │
│ → model → norma osobista → [alert]     │
│ → usunięcie audio i transkryptu        │
└──────────────────┬─────────────────────┘
                   │
           ┌───────▼────────┐        ┌─────────────────────┐
           │ PostgreSQL     │◄───────│ Panel opiekuna      │
           │ public + voice │        │ trend + wskaźniki   │
           └────────────────┘        └─────────────────────┘
                   + FCM: „Nowa informacja w aplikacji”
```

## 2. Gdzie liczymy cechy: backend, osobny worker
- **Na serwerze**, w osobnym kontenerze `voice-worker`.
  - Ten sam kod Pythona co przy treningu na PROCESS-2, więc cechy są liczone identycznie.
  - Mamy pełny WhisperX (large-v3).
  - Ciężkie zależności (torch, WhisperX, openSMILE) nie trafiają do obrazu API.
- **Na telefonie** tylko prosta **kontrola jakości**: za krótkie, za ciche albo sama cisza → prośba o powtórzenie od razu.
- Szybkość CPU nie ma znaczenia. Przetwarzanie jest asynchroniczne, wynik może być gotowy po kilku minutach lub godzinach.

## 3. Kolejka zadań (do decyzji)

### Co już ma backend
| Kategoria | Używane |
|---|---|
| Framework | FastAPI, uvicorn, Pydantic v2, pydantic-settings |
| Baza | PostgreSQL 16 (Docker), SQLAlchemy 2.0 async + asyncpg, Alembic (+ psycopg2) |
| Firebase | `firebase-admin` – weryfikacja tokenów (opiekun: Google, senior: custom token `senior:<uuid>`); FCM jeszcze nieużywane |
| Inne | python-multipart, httpx, python-dateutil, tzdata, email-validator; `boto3`, `passlib`, `python-jose` w requirements, ale nieużywane |
| Testy | pytest, pytest-asyncio |
| Kontenery | `postgres`, `backend` |
| **Zadania w tle** | **brak** – nie ma Redisa, Celery ani schedulera. Zadania typu „oznacz MISSED” i alert `NO_WAKE_UP` też jeszcze na to czekają. |

### Opcje

| Opcja | Nowa infrastruktura | Za | Przeciw |
|---|---|---|---|
| **Celery + Redis** | kontener Redis (lub zarządzany Redis w chmurze) | standard branżowy; ponowienia; zadania okresowe (Celery beat); monitoring (Flower) | nowa usługa do utrzymania; Celery jest synchroniczne, a backend async |
| RQ / Dramatiq / ARQ + Redis | kontener Redis | lżejsze niż Celery (ARQ jest async) | jw.; mniejsza społeczność |
| **Kolejka w Postgresie** (np. biblioteka `procrastinate`) | **brak** – korzysta z istniejącej bazy | zero nowych usług; async; zadanie zapisane w tej samej transakcji co sesja; zadania okresowe | mniej popularne, mniej narzędzi do podglądu |
| Cron + skrypt | brak | najprostsze | opóźnienie, ponowienia trzeba pisać samemu |

**Rekomendacja:** skoro nie chcemy utrzymywać dodatkowych kontenerów (dlatego wybrałyśmy Firebase Storage), to **kolejka w Postgresie**. Ta sama kolejka obsłuży też zadania okresowe backendu (MISSED, `NO_WAKE_UP`, dzienne sprzątanie). Celery wybieramy, jeśli zespół woli znany standard i zgadza się na Redis.

Niezależnie od wyboru kontener `voice-worker` zostaje.

## 4. Przepływ sesji

```
TELEFON                               API                         WORKER
 │ POST /voice/sessions ─────────────►│ sprawdza zgodę,
 │◄──────── session_id + warianty ────│ tworzy sesję (CREATED)
 │
 │ (3 zadania, kontrola jakości lokalnie)
 │
 │ upload WAV → Firebase Storage
 │   voice/{senior_uid}/{recording_id}.wav
 │ POST /voice/sessions/{id}/recordings ►│ zapisuje metadane (UPLOADING)
 │ (po udanym uploadzie: usuwa plik lokalny)
 │   … × 3
 │ POST /voice/sessions/{id}/complete ─►│ zadanie do kolejki (QUEUED)
 │                                      │──────────────────────► PROCESSING
 │                                      │                        pobiera audio
 │                                      │                        VAD, openSMILE
 │                                      │                        WhisperX → zapis transkryptu
 │                                      │                        cechy → model → norma
 │                                      │                        [alert + FCM]
 │                                      │                        usuwa audio + transkrypt
 │                                      │◄────────────────────── DONE / REJECTED_QUALITY / FAILED
```

**Stany sesji:**
- `CREATED → UPLOADING → QUEUED → PROCESSING → DONE`
- `REJECTED_QUALITY` – nagranie złej jakości, nie wchodzi do normy
- `FAILED` – błąd techniczny po 3 nieudanych próbach

**Kiedy usuwamy pliki:** gdy sesja osiągnie stan końcowy (`DONE`, `REJECTED_QUALITY`, `FAILED`). Transkrypt jest zapisywany przed liczeniem cech. Jeśli ten krok się wysypie, ponowienie nie uruchamia WhisperX od nowa.

## 5. Endpointy

| Endpoint | Kto | Co |
|---|---|---|
| `GET / POST / DELETE /voice/consent` | senior | odczyt, udzielenie i wycofanie zgody (wycofanie = usunięcie danych i plików) |
| `POST /voice/sessions` | senior | nowa sesja; zwraca warianty zadań |
| `POST /voice/sessions/{id}/recordings` | senior | rejestruje wysłane nagranie: zadanie, wariant, ścieżka w Storage, długość, wynik kontroli jakości |
| `POST /voice/sessions/{id}/complete` | senior | zamyka sesję, wrzuca zadanie do kolejki |
| `GET /voice/results` | senior | własne wyniki |
| `GET /seniors/{id}/voice-trend` | opiekun | trend i wskaźniki (szczegóły do ustalenia z UI) |

Plik nie przechodzi przez API. Telefon wysyła go prosto do Firebase Storage, a API dostaje tylko metadane.

## 6. Telefon
- Nowy feature `feature/voice/`: ekran ćwiczenia, instrukcja TTS, duży przycisk start, licznik 60 s.
- Nagrywanie przez `AudioRecord`: **PCM WAV, 16 kHz, mono**, czyli format PROCESS-2. Bez kompresji, bo psułaby cechy akustyczne.
- Plik w prywatnym katalogu aplikacji. Wysyłka przez WorkManager (ponowienia, praca offline). **Plik usuwamy tylko po udanym uploadzie.**
- Upload przez Firebase Storage SDK. Senior jest już zalogowany w Firebase (custom token z parowania).
- Wymagane wcześniej:
  - HTTPS i wyłączenie `usesCleartextTraffic`
  - `baseUrl` z konfiguracji
  - parowanie przez QR i Firebase token w aplikacji (dziś go brak)

## 7. Warianty zadań
- **5 wariantów na zadanie**, losowane lub rotowane. Przy ćwiczeniu raz w tygodniu każdy wariant wraca co 5 tygodni.
- **Ta sama trudność:**
  - **litery:** podobna liczba polskich słów na daną literę (słownik / polskie normy testu fluencji)
  - **kategorie:** podobna liczba typowych odpowiedzi
  - **obrazki:** własne, z **taką samą liczbą jednostek informacyjnych** i podobną złożonością sceny (Cookie Theft jest chroniony – BDAE)
  - **weryfikacja w pilotażu:** zespół i znajomi robią wszystkie warianty, sprawdzamy, czy wyniki są podobne
- Model z PROCESS-2 widział tylko: zwierzęta, literę P, Cookie Theft. Inne warianty to dla niego nowe dane, więc alert opieramy na cechach (§8).

## 8. Norma osobista
- **Na cechach** (np. poprawne słowa w SFT, pauzy, jednostki informacyjne w CTD). **Prawdopodobieństwo z modelu** liczymy i zapisujemy jako **sygnał eksperymentalny**, dopóki nie zwalidujemy go po polsku.
- **Kalibracja:** pierwsze 4–6 sesji (przy 1 sesji/tydzień to 1–1,5 miesiąca), mediana i MAD każdej śledzonej cechy.
- **Każda kolejna sesja:** z-score = (wartość − mediana) / MAD, wygładzony średnią kroczącą (EWMA).
- **Alert `VOICE_DEVIATION`:** gdy wygładzone odchylenie przekracza próg przez **3 kolejne sesje**, czyli co najmniej 3 tygodnie.
- Sesje `REJECTED_QUALITY` i oznaczone „dziś gorzej się czuję” nie wchodzą do normy.

## 9. Model w workerze
- Wspólny pakiet **`grandly_ml`** w `zpi/ml/src/`. Te same funkcje w notebookach (trening) i w workerze (produkcja).
- Model jako plik (joblib) z wersją w nazwie.
- `pipeline_version` i `model_version` zapisujemy przy każdym wyniku. **Zakładamy jedną wersję przez cały projekt.** Zmiany pipeline'u nie obsługujemy (np. przeliczania starej normy).

---

## 10. Przechowywanie (SCRUM-204)

### Co, gdzie, jak długo

| Dane | Gdzie | Retencja |
|---|---|---|
| Audio (telefon) | prywatny katalog aplikacji | do udanego uploadu |
| Audio (serwer) | Firebase Storage `voice/{senior_uid}/{recording_id}.wav` | do przetworzenia sesji |
| Transkrypt + znaczniki czasu słów | Firebase Storage `voice/{senior_uid}/{recording_id}.json` | do przetworzenia sesji |
| Cechy, wyniki, norma, metadane, zgody | PostgreSQL, schemat `voice` | dopóki jest zgoda i konto |
| Backup bazy | – | wygasa (np. po 30 dniach), więc usunięcie propaguje się z opóźnieniem |

Nazwy plików to losowe UUID nagrań, bez imion. `senior_uid` (`senior:<uuid>`) jest potrzebny do reguł dostępu.

### Firebase Storage
- **Region UE** (np. `europe-central2` – Warszawa), wybierany przy tworzeniu bucketu i **nie da się go zmienić**.
- Wymaga planu **Blaze** (płatność za użycie). Przy naszej skali to grosze, ale trzeba podpiąć kartę (do potwierdzenia w konsoli).
- Umowa powierzenia: akceptujemy Firebase Data Processing Terms.
- **Security Rules (szkic):**

```
rules_version = '2';
service firebase.storage {
  match /b/{bucket}/o {
    match /voice/{seniorUid}/{fileName} {
      // senior może tylko wgrać własne nagranie WAV < 10 MB
      allow create: if request.auth != null
                    && request.auth.uid == seniorUid
                    && request.resource.contentType == 'audio/wav'
                    && request.resource.size < 10 * 1024 * 1024;
      // nikt nie czyta ani nie usuwa z aplikacji – tylko worker przez Admin SDK
      allow read, update, delete: if false;
    }
  }
}
```

- Worker używa `firebase-admin` (już w backendzie) z kontem serwisowym: `storage.bucket().blob(path)` do pobrania, zapisu transkryptu i usunięcia.
- `boto3` przestaje być potrzebny i można go usunąć z requirements.

### Baza: ten sam PostgreSQL, schemat `voice`
- **Obciążenie jest znikome.** 1 sesja/tydzień to 3 nagrania i 3 wiersze cech po kilka KB. Nawet przy 1000 seniorów to ok. 50 tys. sesji rocznie, czyli najwyżej kilkaset MB. Audio nie leży w bazie.
- **Dlaczego osobny schemat (a nie osobna baza):**
  - wyraźna granica modułu; usunięcie modułu to jedna migracja (`DROP SCHEMA voice CASCADE`)
  - klucze obce do `public.seniors` działają, więc usunięcie seniora kasuje jego dane głosowe automatycznie (cascade)
  - osobna baza nie pozwala na klucze obce i trzeba by ręcznie pilnować usuwania (ryzyko przy RODO)
- **Izolacja modułu w kodzie:**
  - osobny router, serwis i modele
  - osobny kontener workera
  - **feature flag**, czyli wyłączenie modułu w konfiguracji bez wpływu na resztę aplikacji

### Tabele (schemat `voice`)

```
voice.consents
  id, senior_id FK → public.seniors (CASCADE),
  consent_text_version, granted_at, withdrawn_at

voice.sessions
  id, senior_id FK (CASCADE), status, created_at, completed_at,
  self_report_unwell BOOL, app_version,
  attempts, last_error

voice.recordings
  id, session_id FK (CASCADE), task (SFT|PFT|CTD), variant,
  storage_path NULL, transcript_path NULL,   ← NULL po usunięciu plików
  duration_s, quality_status, quality_reason,
  uploaded_at, files_deleted_at

voice.features
  id, recording_id FK (CASCADE), pipeline_version, features JSONB, created_at
  UNIQUE (recording_id, pipeline_version)

voice.scores
  id, session_id FK (CASCADE), model_version,
  probability, task_probabilities JSONB, created_at

voice.baselines
  id, senior_id FK (CASCADE), metric (np. "SFT.correct_words"), pipeline_version,
  median, mad, ewma, n_sessions, state (CALIBRATING|ACTIVE),
  consecutive_deviations, updated_at
```

- Do tego migracja enumu `public.AlertType`: nowy typ **`VOICE_DEVIATION`**. Treść alertu bez szczegółów zdrowotnych.
- Pola kolejki (`attempts`, `last_error`) zależą od wybranej technologii. Przy `procrastinate` / Celery kolejka ma własne tabele lub struktury.

### JSONB
- Typ kolumny **wbudowany w PostgreSQL**. Przechowuje JSON w formie binarnej, którą można przeszukiwać i indeksować:
  ```sql
  SELECT features->>'correct_words' FROM voice.features WHERE ...;
  ```
- Bazy nie zmieniamy. Kod jest związany z Postgresem, ale już jest (np. `ARRAY` w `Category`). Testy działają na Postgresie.
- W SQLAlchemy: `from sqlalchemy.dialects.postgresql import JSONB`.
- **Dlaczego JSONB, a nie kolumna na cechę:** lista cech może się zmieniać bez migracji (eGeMAPS to 88 cech). Cechy potrzebne normie są i tak kopiowane do `voice.baselines`. Strukturę walidujemy w Pydantic.

### Usuwanie danych
- **Po przetworzeniu sesji:** worker usuwa audio i transkrypt ze Storage, ustawia `storage_path` i `transcript_path` na NULL oraz `files_deleted_at`.
- **Wycofanie zgody / usunięcie konta:** usuwamy wiersze `voice.*` seniora (cascade) i cały folder `voice/{senior_uid}/` w Storage.
- **Dzienne sprzątanie:** wyszukuje pliki osierocone (np. upload bez zamkniętej sesji) i je usuwa. Przy zadaniach okresowych z §3.

### Dostęp
- Odczyt i usuwanie plików: tylko worker (Admin SDK, konto serwisowe). Z aplikacji wolno tylko wgrać własny plik.
- Endpoint opiekuna czyta `voice.scores` i `voice.baselines` (trend i wskaźniki), nigdy ścieżek do plików.
- Logi bez transkryptów i wyników, tylko ID i statusy.
- Opcjonalnie osobna rola Postgresa dla workera, z dostępem tylko do schematu `voice`.

## 11. Gdzie w repo

```
zpi/
├── ml/
│   ├── src/grandly_ml/voice/   ← VAD, openSMILE, ASR, cechy, model, norma
│   ├── worker/                 ← pętla zadań + Dockerfile voice-worker
│   └── notebooks/              ← EDA i trening (ten sam pakiet)
├── backend/app/
│   ├── api/v1/voice.py
│   ├── models/voice.py         ← tabele w schemacie voice
│   ├── schemas/voice.py
│   └── services/voice_service.py
├── mobile-senior/…/feature/voice/
└── docker-compose.yml          ← + voice-worker (+ ewentualnie redis przy Celery)
```

## 12. Do decyzji
- [ ] Technologia kolejki: kolejka w Postgresie (rekomendacja) vs Celery + Redis
- [ ] Co dokładnie widzi opiekun (forma trendu i wskaźników)
- [ ] Lista 5 wariantów na zadanie + pilotaż trudności
- [ ] Projekt / licencja obrazków do CTD
- [ ] Które cechy śledzi norma osobista
- [ ] Podział pracy: backend (endpointy, tabele), mobile (ekran ćwiczenia, upload), web (trend), ML (pakiet, worker)
