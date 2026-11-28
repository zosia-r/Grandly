# Architektura i przechowywanie danych – moduł ML analizy głosu

> Definicja problemu i pipeline ML: `problem_definition.md`. 
> Ochrona danych: `data_protection.md`.

## TL;DR
- **Senior raz w tygodniu** wykonuje jedną sesję składającą się z 3 zadań głosowych (SFT, PFT, CTD), każde w jednym z **5 wariantów o podobnej trudności** (resztę różnic wyrównuje norma osobista, §8).
- **Telefon:** nagrywa WAV, sprawdza podstawową jakość, wysyła nagranie **do API**, które zapisuje je w Azure Blob Storage.
- **Backend (FastAPI):** zgoda, sesje, przesyłanie wyników. Zamknięta sesja dostaje status `QUEUED`.
- **Voice-worker (osobny kontener):** przetwarzanie nagrań, ekstrakcja cech, wyliczanie wyników.
- **Baza:** ten sam PostgreSQL, **osobny schemat `voice`**, cechy w **JSONB**.
- **Opiekun** widzi w panelu ogólny wskaźnik sprawności i wskaźniki zadań, każdy względem normy osobistej seniora (§8, `caregiver_indicators.md`).

## 1. Schemat

```mermaid
flowchart TB
    phone["<b>Telefon seniora</b><br/>nagrania i wysyłka"]
    panel["<b>Panel opiekuna</b><br/>trend i wskaźniki"]

    subgraph server["Serwer Grandly (Docker)"]
        api["<b>Backend API</b><br/>zgoda, sesje, wyniki"]
        worker["<b>Voice-worker</b><br/>cechy, wynik, <br/>obsługa sesji"]
        db[("<b>PostgreSQL</b><br/>dane sesji i wyniki")]
    end

    subgraph cloud["Azure"]
        storage[("<b>Azure Blob Storage</b><br/>audio do przetworzenia")]
    end

    phone -- "zgoda, sesje, plik WAV<br/>(HTTPS + Firebase ID token)" --> api
    api -- "zapis audio<br/>" --> storage
    panel -- "trend i wskaźniki<br/>(HTTPS + Firebase ID token)" --> api
    worker -- "pobranie i usunięcie audio<br/>" --> storage
    worker -- "cechy, wyniki, <br/> pobieranie sesji w kolejce" --> db
    api -- "zapisywanie sesji i zgód, <br/>odczyt wyników i norma, migracje" --> db
```

## 2. Przetwarzanie nagrania
- **Na serwerze**, w osobnym kontenerze `voice-worker` wyliczane są wszystkie cechy z nagrania.
  - Pakiet `grandly_ml` (`ml/src/`) to kod notebooków treningowych (01–05) przeniesiony do modułów, po polsku. Notebooki zostają bez zmian, a `ml/scripts/check_grandly_ml.py` sprawdza, że pakiet odtwarza ich zapisane cechy (§9).
  - Ciężkie zależności (torch, WhisperX, openSMILE) nie trafiają do obrazu API.
- **Na telefonie** tylko prosta kontrola jakości: za krótkie, za ciche albo sama cisza → prośba o powtórzenie od razu.
- Przetwarzanie jest asynchroniczne. Jedna sesja zajmuje ok. 14 min na VM (2 vCPU, `deploy/README.md`), ok. 2 min na komputerze z 10 rdzeniami; sesje czekające w kolejce idą jedna po drugiej.

## 3. Kolejka zadań

**Voice-worker co 60 s sprawdza bazę**, gdy kolejka jest pusta; niepustą przerabia bez czekania. Kolejką jest kolumna `status` w `voice.sessions` (`backend/app/services/voice_processing.py`, pętla w `voice-worker/voice_worker/worker.py`).

**Pętla:**
1. Pobiera najstarszą sesję w kolejce i ustawia `PROCESSING` oraz `processing_started_at`:
   ```sql
   SELECT … FROM voice.sessions
   WHERE status = 'QUEUED'
   ORDER BY completed_at LIMIT 1
   FOR UPDATE SKIP LOCKED;
   ```
2. Przetwarza ją i zapisuje `DONE`. Nagranie, w którym serwerowy VAD znajdzie za mało mowy (< 5 s), dostaje `quality_status = BAD` i nie wchodzi do normy; `BAD` z telefonu zostaje `BAD`. Sesja i tak kończy się `DONE`.
3. Przy błędzie: `last_error`, powrót do `QUEUED` (pobranie sesji liczy próbę w `attempts`). Po 3 próbach `FAILED`. Brak pliku nagrania w Storage → od razu `FAILED`, bo ponowienie nie pomoże.
4. Pusta kolejka → czeka do następnego obiegu.

- **Zawieszone sesje:** przy każdym obiegu worker przywraca do `QUEUED` (albo `FAILED` po 3 próbach) sesje, które są w `PROCESSING` dłużej niż 2 h (np. worker padł w trakcie). Zatrzymywany worker (`docker stop`, wdrożenie) oddaje bieżącą sesję od razu, bez liczenia próby.
- **Wygasłe sesje:** sesja niezamknięta przez 24 h (`CREATED` / `UPLOADING`) przechodzi do `QUEUED` (z ustawionym `completed_at`), jeśli ma co najmniej jedno wysłane nagranie, a bez nagrań do `EXPIRED`. Robi to worker backendu (`app/worker`, `close_abandoned_voice_sessions`), nie voice-worker.
- **Raz na dobę (i przy starcie):** worker usuwa osierocone pliki w Storage (§10, „Usuwanie danych”).

## 4. Przepływ sesji

```mermaid
sequenceDiagram
    participant T as Telefon
    participant S as Azure Blob Storage
    participant A as Backend API
    participant D as PostgreSQL
    participant W as Voice-worker

    T->>A: POST /voice/sessions
    A->>D: sprawdza zgodę, tworzy sesję (CREATED)<br/>i 3 nagrania z przydzielonym wariantem
    A-->>T: session_id + 3 × (recording_id, wariant)

    loop do 3 zadań (SFT, PFT, CTD)
        Note over T: nagranie + kontrola jakości lokalnie
        T->>A: PUT /voice/sessions/{id}/recordings/{recording_id}<br/>plik WAV + wynik kontroli jakości
        A->>S: zapis {senior_id}/{recording_id}.wav
        A->>D: metadane nagrania (UPLOADING)
        Note over T: po udanej odpowiedzi usuwa plik lokalny
    end

    T->>A: POST /voice/sessions/{id}/complete
    A->>D: status QUEUED

    Note over W: co 60 s sprawdza kolejkę
    W->>D: bierze sesję QUEUED → PROCESSING
    W->>S: pobiera audio
    Note over W: VAD, openSMILE<br/>WhisperX → transkrypt<br/>cechy → model
    Note over W: transkrypt tylko w pamięci
    W->>D: cechy, wyniki, DONE (albo ponowienie / FAILED)
    W->>S: usuwa audio sesji DONE / FAILED
    W->>D: storage_path = NULL, files_deleted_at
```

**Stany sesji:**
- `CREATED → UPLOADING → QUEUED → PROCESSING → DONE`
- `FAILED` – błąd techniczny po 3 nieudanych próbach
- `EXPIRED` – sesja bez nagrań niezamknięta przez 24 h

Sesję można zamknąć z mniej niż 3 nagraniami (co najmniej jednym). Nagrania, których senior nie wysłał, zostają puste (`uploaded_at = NULL`) i worker je pomija. Wariant jest więc zapisany od początku sesji, także po restarcie aplikacji. Audio usuwamy w stanach końcowych `DONE` i `FAILED`; sesja `EXPIRED` nie ma nagrań (z nagraniem trafiłaby do kolejki).

## 5. Endpointy

| Endpoint | Kto | Co |
|---|---|---|
| `GET / POST / DELETE /voice/consent` | senior | odczyt, udzielenie i wycofanie zgody (wycofanie = usunięcie danych i plików, §10) |
| `GET /voice/availability` | senior | **jeszcze nie ma w backendzie** (telefon już go woła, §6): czy ćwiczenie jest teraz dostępne i kiedy będzie następne |
| `POST /voice/sessions` | senior | nowa sesja; tworzy nagrania z przydzielonymi wariantami (po jednym na zadanie z aktywnym wariantem) i zwraca ich `recording_id` + warianty. Otwarta sesja seniora jest zwracana zamiast nowej (`200`). Bez ważnej zgody albo bez wariantów → `409` |
| `GET /voice/sessions/current` | senior | otwarta sesja seniora (np. po restarcie aplikacji); `404`, gdy jej nie ma |
| `PUT /voice/sessions/{id}/recordings/{recording_id}` | senior | przyjmuje plik nagrania (multipart), sprawdza format, zapisuje go w Storage i zapisuje długość oraz wynik kontroli jakości |
| `POST /voice/sessions/{id}/complete` | senior | zamyka sesję (status `QUEUED`), także z 1–2 nagraniami |
| `GET /seniors/{id}/voice/report?from=&to=` | opiekun | sesje z ogólnym wskaźnikiem sprawności i wskaźnikami zadań, każdy z normą osobistą (§8); bez prawdopodobieństwa. Szczegóły: `caregiver_indicators.md` §3 |

Plik przechodzi przez API: backend sprawdza format i długość, a dopiero potem zapisuje go w Azure Blob Storage.

## 6. Telefon
- Nowy feature `feature/voice/`: ekran ćwiczenia, instrukcja TTS, duży przycisk start, licznik czasu.
- Nagrywanie przez `AudioRecord`: **PCM WAV, 16 kHz, mono**, czyli format PROCESS-2. Bez kompresji, bo psułaby cechy akustyczne.
- Plik w prywatnym katalogu aplikacji. Wysyłka przez WorkManager (ponowienia, praca offline). **Plik usuwamy dopiero po udanym uploadzie** (`PUT …/recordings/{recording_id}`).
- Upload przez API z tokenem Firebase seniora (custom token z parowania).

### Kiedy senior robi ćwiczenie
**Stan obecny:**
- Backend nie pilnuje terminu: z ważną zgodą sesję można zacząć w każdej chwili, jedna otwarta naraz.
- Telefon pyta `GET /voice/availability`. Tego endpointu nie ma, więc telefon liczy tydzień sam (od soboty, `VoiceReminderSchedule.kt`) i pamięta lokalnie, czy w tym tygodniu ćwiczenie już było.
- Cotygodniowego przypomnienia w kalendarzu backend nie tworzy.

**Plan (niezaimplementowany):**
- Po udzieleniu zgody backend **automatycznie tworzy cotygodniowe przypomnienie w kalendarzu** (moduł przypomnień). To przypomnienie systemowe: **nie da się go usunąć ani edytować**.
- Ćwiczenie jest dostępne od chwili przypomnienia do wykonania sesji, najpóźniej do następnego przypomnienia. Jedna sesja na tydzień; poza terminem `POST /voice/sessions` → `409`.
- Poza tym czasem ekran ćwiczenia pokazuje, że **ćwiczenie nie jest teraz dostępne**, i kiedy będzie następne (`GET /voice/availability`).
- Po wycofaniu zgody przypomnienie znika. Po wygaśnięciu zgody zostaje, a ekran ćwiczenia prosi o ponowną zgodę.

## 7. Warianty zadań
- **3 zadania**:
  - **SFT** - wymień jak najwięcej słów z danej kategorii - 60s
  - **PFT** - wymień jak najwięcej słów na daną literę - 60s
  - **CTD** - opis obrazka - czas dowolny, 15–180 s
- **5 wariantów na zadanie**, rotowane w tej samej kolejności. Przy ćwiczeniu raz w tygodniu każdy wariant wraca co 5 tygodni.
- **Podobna trudność**, ale nie ta sama (`cognitive_tasks.md`):
  - **litery i kategorie:** dobrane tak, żeby dawały podobną liczbę słów. Resztę różnicy opisuje `relative_yield` w `params` wariantu (np. L: 0,87 tego, co K; miasta: 0,86 tego, co zwierzęta), a norma dzieli przez nie liczbę słów (§8).
  - **obrazki:** od 10 do 22 jednostek informacyjnych. Norma liczy część nazwanych jednostek, a nie ich liczbę (§8).
- Model z PROCESS-2 widział tylko: zwierzęta, literę P, Cookie Theft. Inne warianty to dla niego nowe dane, więc jego wynik pokazujemy tylko względem normy seniora, obok wskaźników z wybranych cech (§8).

### Przechowywanie zadań
- **Definicje w bazie, w tabeli `voice.task_variants`.** Potrzebują ich backend (wybiera wariant i zwraca go telefonowi) i worker (liczy cechy względem litery, kategorii albo jednostek informacyjnych obrazka).
- **Rotacja w backendzie:** przy `POST /voice/sessions` backend bierze **dla każdego zadania osobno** wariant o następnej pozycji (`position`) po ostatnim **wysłanym** nagraniu tego zadania, a po 5. wraca do 1. Pominięte zadanie albo wygasła sesja nie przesuwają rotacji.
- Przydzielone warianty backend od razu zapisuje jako 3 wiersze `voice.recordings` (bez pliku), a telefon dostaje ich `recording_id`.
- **Obrazki CTD w aplikacji na telefonie** (zasoby APK, po `image_key`). Działają offline, a 5 statycznych obrazków nie wymaga pobierania. Worker i panel nie potrzebują pliku, tylko jednostek informacyjnych z bazy.
- Jednostki informacyjne naszych obrazków spisujemy ręcznie przy ich projektowaniu, tak jak dla Cookie Theft w literaturze.

## 8. Norma osobista
Porównujemy seniora **z nim samym**, a nie z innymi ludźmi. Każdy ma swój zwykły poziom: ktoś naturalnie mówi wolniej, ktoś wymienia mniej słów. To jest nasz punkt odniesienia.

- **Co śledzimy:**
  - **ogólny wskaźnik sprawności**, czyli wynik modelu jako `100 × (1 − prawdopodobieństwo)`: wskaźnik główny. Samego prawdopodobieństwa opiekun nie widzi;
  - liczbę poprawnych słów (SFT, PFT), jednostki informacyjne i udział mowy w opisie obrazka (CTD).

  Wszystkie w kierunku „więcej = lepiej”. Lista i uzasadnienie: `caregiver_indicators.md` §1.
- **Jedna norma dla wszystkich wariantów** każdego wskaźnika. Różnicę trudności wariantów wyrównujemy: słowa dzielimy przez `relative_yield` wariantu, jednostki przez liczbę jednostek obrazka. Ogólnego wskaźnika nie korygujemy.
- **Poznawanie zwykłego poziomu:** pierwsze 5 poprawnych wartości, czyli pełny cykl wariantów. W tym czasie panel niczego nie ocenia, tylko pokazuje, że trwa poznawanie.
- **Kolejne sesje:** porównujemy z medianą i MAD z co najwyżej 15 poprzednich wartości. Wyniki wygładzamy (EWMA), żeby jeden gorszy dzień nie zmieniał obrazu.
- **Kiedy pokazujemy zmianę:** dopiero gdy wygładzony wynik 3 sesje z rzędu jest wyraźnie niższy niż zwykle. Panel pokazuje wtedy łagodny opis, np. „ostatnio trochę niżej niż zwykle”, nigdy ocenę ani etykietę.
- **Nagrania złej jakości** (`BAD`) nie wchodzą do normy. Ogólny wskaźnik liczy się tylko z pełnych sesji: wszystkie 3 zadania nagrane i dobrej jakości (brakujące zadanie model uzupełnia medianami z treningu).
- **Liczona przy odczycie:** backend liczy normę z `voice.features` i `voice.scores` przy każdym zapytaniu opiekuna (`backend/app/services/voice_norm.py`). Nic jej nie zapisuje, więc zmiana reguły działa od razu także wstecz. Przy jednej sesji tygodniowo to kilkadziesiąt wartości na wskaźnik.
- Opiekun widzi to tylko w panelu, bez powiadomień.

## 9. Model w workerze
- Pakiet **`grandly_ml`** w `zpi/ml/src/`: kopia kodu notebooków (trening) jako moduły dla workera (produkcja). Notebooki zostają oryginalne i go nie importują. `ml/scripts/check_grandly_ml.py` sprawdza, że pakiet (w ustawieniach angielskich) odtwarza cechy zapisane przez notebooki, a `ml/tests/` testuje go bez modeli.
- Model jako plik z wersją w nazwie (`ml/models/model_v1.1.0.joblib`, kolumny w `ml/results/05_models_info.json`), używany bez zmian.
- `pipeline_version` zapisujemy przy cechach każdego nagrania, `model_version` przy wyniku. Wersja pipeline'u zawiera precyzję Whispera (`pl-1.0.0-int16` / `-int8`), a worker sam wybiera int8 na mniejszej maszynie albo na procesorze AMD.
- **Norma liczy się osobno dla każdej wersji pipeline'u.** Wartości różnych wersji nie są porównywalne (int8 różni się od treningu nawet o 0,27 prawdopodobieństwa). Po zmianie wersji wskaźniki znów są w kalibracji, a starsze sesje zostają ocenione względem normy swojej wersji. Starych cech nie przeliczamy.

---

## 10. Przechowywanie danych

### Co, gdzie, jak długo

| Dane | Gdzie | Retencja |
|---|---|---|
| Audio (telefon) | prywatny katalog aplikacji | do udanego uploadu |
| Audio (serwer) | Azure Blob Storage `{senior_id}/{recording_id}.wav` (albo dysk serwera, `VOICE_STORAGE_BACKEND=local`) | do przetworzenia sesji |
| Kopia audio do przetwarzania | katalog tymczasowy workera | do końca przetwarzania sesji |
| Transkrypt + znaczniki czasu słów | tylko pamięć workera, nigdy na dysku ani w logach | do końca przetwarzania sesji |
| Cechy, wyniki, metadane | PostgreSQL, schemat `voice` | do wycofania zgody lub usunięcia konta (wygaśnięcie zgody ich nie usuwa) |
| Historia zgód | PostgreSQL, `voice.consents` | dopóki jest konto (zostaje też po wycofaniu) |

Nazwy plików to losowe UUID nagrań, bez imion.

### Azure Blob Storage
- **Region UE**, prywatny kontener bez anonimowego dostępu.
- Reguła cyklu życia kontenera: usuwanie po 30 dniach jako zabezpieczenie na wypadek, gdyby usunięcie audio się nie udało. Ustawiana w Azure, poza kodem; w kodzie to samo robi dzienne sprzątanie workera („Usuwanie danych”).
- Backend i worker logują się do konta magazynu danymi z konfiguracji serwera (connection string albo tożsamość maszyny).

### Baza danych: istniejący PostgreSQL, schemat `voice`
- **Obciążenie jest znikome.**
- **Dlaczego osobny schemat (a nie osobna baza):**
  - wyraźna granica modułu; usunięcie modułu to jedna migracja (`DROP SCHEMA voice CASCADE`)
  - klucze obce do `public.seniors` działają, więc usunięcie seniora kasuje jego dane głosowe automatycznie (cascade)
  - osobna baza nie pozwala na klucze obce i trzeba by ręcznie pilnować usuwania
- **Izolacja modułu w kodzie:**
  - osobny router, serwis i modele
  - osobny kontener workera

### Tabele (schemat `voice`)

```mermaid
erDiagram
    seniors ||--o{ consents : "CASCADE"
    seniors ||--o{ sessions : "CASCADE"
    sessions ||--o{ recordings : "CASCADE"
    sessions ||--o| scores : "CASCADE"
    recordings ||--o{ features : "CASCADE"
    task_variants ||--o{ recordings : "wariant"

    seniors {
        uuid id PK
    }
    task_variants {
        uuid id PK "seed w migracji"
        text task UK "SFT / PFT / CTD"
        int position UK "1–5"
        text code "np. PFT_K, unikalny"
        text instruction_text
        jsonb params "kategoria / litera / image_key + jednostki"
        bool active
    }
    consents {
        uuid id PK
        uuid senior_id FK
        text consent_text_version
        timestamptz granted_at
        timestamptz expires_at "granted_at + 6 mies."
        timestamptz withdrawn_at
    }
    sessions {
        uuid id PK
        uuid senior_id FK
        text status "CREATED … DONE / FAILED / EXPIRED"
        timestamptz created_at
        timestamptz completed_at
        int attempts "kolejka"
        text last_error "kolejka"
        timestamptz processing_started_at "kolejka"
    }
    recordings {
        uuid id PK
        uuid session_id FK
        uuid variant_id FK "zadanie wynika z wariantu"
        text storage_path "NULL przed uploadem i po usunięciu audio"
        float duration_s
        text quality_status "OK / BAD: z telefonu, worker może obniżyć"
        text quality_reason
        timestamptz uploaded_at "NULL = nie wysłane"
        timestamptz files_deleted_at
    }
    features {
        uuid id PK
        uuid recording_id FK,UK
        text pipeline_version UK "np. pl-1.0.0-int16"
        jsonb features "a1_*, a2_*, t1_*"
        jsonb audio "długość, mowa, SNR: nie cechy modelu"
        timestamptz created_at
    }
    scores {
        uuid id PK
        uuid session_id FK
        text model_version
        float probability "z dostępnych zadań"
        jsonb task_probabilities "tylko obecne zadania"
        timestamptz created_at
    }
```

`UK` oznacza klucz unikalny z dwóch kolumn: `(task, position)` w `task_variants` i `(recording_id, pipeline_version)` w `features`.

**Zgoda ważna** = jest wiersz w `consents` z `withdrawn_at IS NULL` i `expires_at > now()`. Wygasła zgoda działa jak brak zgody: nowe sesje są blokowane, a aplikacja pyta o zgodę jeszcze raz (nowy wiersz). Dotychczasowe wyniki zostają do ponownej zgody, a z nimi norma.

### JSONB
- Typ kolumny **wbudowany w PostgreSQL**. Przechowuje JSON w formie binarnej, którą można przeszukiwać i indeksować.
- W SQLAlchemy: `from sqlalchemy.dialects.postgresql import JSONB`.
- **Dlaczego JSONB, a nie kolumna na cechę:** lista cech może się zmieniać bez migracji. Normę liczymy przy odczycie z cech w `features` (§8), więc nie ma osobnej tabeli. Strukturę walidujemy w Pydantic.

### Usuwanie danych
- **Po zakończeniu sesji** (`DONE`, `FAILED`): worker usuwa audio ze Storage, ustawia `storage_path` na NULL oraz `files_deleted_at`. Kopie w katalogu tymczasowym znikają już po przetworzeniu, a transkrypt nigdy nie trafia na dysk. Sesja `EXPIRED` nie ma audio.
- **Wycofanie zgody:** backend jawnie usuwa sesje seniora (a z nimi kaskadowo nagrania, cechy i wyniki, z których liczy się norma) i pliki `{senior_id}/` w Storage. **Wiersz zgody zostaje** z ustawionym `withdrawn_at`.
- **Usunięcie konta:** usunięcie seniora kasuje kaskadowo wszystkie wiersze `voice.*`, łącznie ze zgodami. Do tego pliki w Storage.
- **Dzienne sprzątanie** (worker, `delete_orphaned_files`): usuwa pliki nagrań `{senior_id}/{recording_id}.wav` (i `.wav.part` przerwanego uploadu), do których nie odwołuje się żadne nagranie w bazie i które są starsze niż doba. To pliki po nieudanym usunięciu:
  - po wycofaniu zgody, usunięciu seniora albo konta opiekuna (pliki usuwamy po zapisie w bazie);
  - po przetworzeniu sesji, gdy Azure nie usunął pliku, a nagranie jest już oznaczone jako usunięte;
  - po uploadzie, którego zapis w bazie się nie udał.

  Pliku nowszego niż doba nie rusza (upload w toku zapisuje plik chwilę przed wpisem w bazie), a plików o innych nazwach w ogóle.

### Dostęp
- Odczyt i usuwanie plików: tylko backend i worker. Telefon nie ma bezpośredniego dostępu do magazynu.
- Endpoint opiekuna czyta `voice.sessions`, `voice.recordings`, `voice.features` i `voice.scores` (wskaźniki i norma), nigdy ścieżek do plików. Prawdopodobieństwa z `voice.scores` nie zwraca.
