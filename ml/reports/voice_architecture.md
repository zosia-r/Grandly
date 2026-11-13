# Architektura i przechowywanie danych – moduł ML analizy głosu

> Definicja problemu i pipeline ML: `problem_definition.md`. 
> Ochrona danych: `data_protection.md`.

## TL;DR
- **Senior raz w tygodniu** wykonuje jedną sesję składającą się z 3 zadań głosowych (SFT, PFT, CTD), każde w jednym z **5 wariantów o tej samej trudności**.
- **Telefon:** nagrywa WAV, sprawdza podstawową jakość, wysyła nagranie **prosto do Firebase Storage** i zgłasza je do API.
- **Backend (FastAPI):** zgoda, sesje, przesyłanie wyników. Zamknięta sesja dostaje status `QUEUED`.
- **Voice-worker (osobny kontener):** przetwarzanie nagrań, ekstrakcja cech, wyliczanie wyników.
- **Baza:** ten sam PostgreSQL, **osobny schemat `voice`**, cechy w **JSONB**.
- **Opiekun** widzi trend i wskaźniki po wejściu do panelu. Forma UI do dyskusji.

## 1. Schemat

```mermaid
flowchart TB
    phone["<b>Telefon seniora</b><br/>nagrania i wysyłka"]
    panel["<b>Panel opiekuna</b><br/>trend i wskaźniki"]

    subgraph server["Serwer Grandly (Docker)"]
        api["<b>Backend API</b><br/>zgoda, sesje, wyniki"]
        worker["<b>Voice-worker</b><br/>cechy, wynik, norma, <br/>obsługa sesji"]
        db[("<b>PostgreSQL</b><br/>dane sesji i wyniki")]
    end

    subgraph cloud["Firebase"]
        storage[("<b>Firebase Storage</b><br/>audio do przetworzenia")]
    end

    phone -- "plik WAV<br/>" --> storage
    phone -- "zgoda, sesje, metadane nagrań<br/>(HTTPS + Firebase ID token)" --> api
    panel -- "trend i wskaźniki<br/>(HTTPS + Firebase ID token)" --> api
    worker -- "pobranie i usunięcie audio<br/>" --> storage
    worker -- "cechy, wyniki, norma, <br/> pobieranie sesji w kolejce" --> db
    api -- "zapisywanie sesji i zgód, <br/>odczyt wyników, migracje" --> db
```

## 2. Przetwarzanie nagrania
- **Na serwerze**, w osobnym kontenerze `voice-worker` wyliczane są wszystkie cechy z nagrania.
  - Ten sam kod Pythona co przy treningu na PROCESS-2, więc cechy są liczone identycznie.
  - Ciężkie zależności (torch, WhisperX, openSMILE) nie trafiają do obrazu API.
- **Na telefonie** tylko prosta kontrola jakości: za krótkie, za ciche albo sama cisza → prośba o powtórzenie od razu.
- Przetwarzanie jest asynchroniczne, wynik może być gotowy po kilku minutach lub godzinach.

## 3. Kolejka zadań

**Voice-worker co 180(?) s sprawdza bazę**. Kolejką jest kolumna `status` w `voice.sessions`.

**Pętla:**
1. Pobiera najstarszą sesję w kolejce i ustawia `PROCESSING` oraz `processing_started_at`:
   ```sql
   SELECT … FROM voice.sessions
   WHERE status = 'QUEUED'
   ORDER BY completed_at LIMIT 1
   FOR UPDATE SKIP LOCKED;
   ```
2. Przetwarza ją i zapisuje `DONE`. Nagranie, w którym serwerowy VAD znajdzie za mało mowy, dostaje `quality_status = BAD` i nie wchodzi do normy. Sesja i tak kończy się `DONE`.
3. Przy błędzie: `attempts + 1`, `last_error`, powrót do `QUEUED`. Po 3 próbach `FAILED`.
4. Pusta kolejka → czeka do następnego obiegu.

- **Zawieszone sesje:** przy starcie worker przywraca do `QUEUED` sesje, które są w `PROCESSING` dłużej niż 30 min (np. worker padł w trakcie).
- **Wygasłe sesje:** sesja niezamknięta przez 24 h (`CREATED` / `UPLOADING`) przechodzi do `QUEUED` (z ustawionym `completed_at`), jeśli ma co najmniej jedno wysłane nagranie, a bez nagrań do `EXPIRED`.
- **Raz na dobę:** sprzątanie osieroconych plików w Storage.

## 4. Przepływ sesji

```mermaid
sequenceDiagram
    participant T as Telefon
    participant S as Firebase Storage
    participant A as Backend API
    participant D as PostgreSQL
    participant W as Voice-worker

    T->>A: POST /voice/sessions
    A->>D: sprawdza zgodę, tworzy sesję (CREATED)<br/>i 3 nagrania z przydzielonym wariantem
    A-->>T: session_id + 3 × (recording_id, wariant)

    loop do 3 zadań (SFT, PFT, CTD)
        Note over T: nagranie + kontrola jakości lokalnie
        T->>S: upload WAV<br/>voice/{senior_uid}/{recording_id}.wav
        T->>A: POST /voice/sessions/{id}/recordings
        A->>D: metadane nagrania (UPLOADING)
        Note over T: po udanym POST usuwa plik lokalny
    end

    T->>A: POST /voice/sessions/{id}/complete
    A->>D: status QUEUED

    Note over W: co 180 s sprawdza kolejkę
    W->>D: bierze sesję QUEUED → PROCESSING
    W->>S: pobiera audio
    Note over W: VAD, openSMILE<br/>WhisperX → transkrypt<br/>cechy → model → norma
    W->>D: cechy, wyniki, norma
    W->>S: usuwa audio
    Note over W: usuwa lokalny transkrypt
    W->>D: DONE / FAILED
```

**Stany sesji:**
- `CREATED → UPLOADING → QUEUED → PROCESSING → DONE`
- `FAILED` – błąd techniczny po 3 nieudanych próbach
- `EXPIRED` – sesja bez nagrań niezamknięta przez 24 h

Sesję można zamknąć z mniej niż 3 nagraniami (co najmniej jednym). Nagrania, których senior nie wysłał, zostają puste (`uploaded_at = NULL`) i worker je pomija. Wariant jest więc zapisany od początku sesji, także po restarcie aplikacji. Audio usuwamy w każdym stanie końcowym (`DONE`, `FAILED`, `EXPIRED`).

## 5. Endpointy

| Endpoint | Kto | Co |
|---|---|---|
| `GET / POST / DELETE /voice/consent` | senior | odczyt, udzielenie i wycofanie zgody (wycofanie = usunięcie danych i plików, §10) |
| `GET /voice/availability` | senior | czy ćwiczenie jest teraz dostępne i kiedy będzie następne (§6) |
| `POST /voice/sessions` | senior | nowa sesja; tworzy 3 nagrania z przydzielonymi wariantami i zwraca ich `recording_id` + warianty. Bez ważnej zgody albo poza terminem → `409` |
| `POST /voice/sessions/{id}/recordings` | senior | uzupełnia nagranie po uploadzie: `recording_id`, ścieżka w Storage, długość, wynik kontroli jakości |
| `POST /voice/sessions/{id}/complete` | senior | zamyka sesję (status `QUEUED`), także z 1–2 nagraniami |
| `GET /seniors/{id}/voice-trend` | opiekun | trend i wskaźniki (szczegóły do ustalenia) |

Plik nie przechodzi przez API. Telefon wysyła go prosto do Firebase Storage, a API dostaje tylko metadane.

## 6. Telefon
- Nowy feature `feature/voice/`: ekran ćwiczenia, instrukcja TTS, duży przycisk start, licznik czasu.
- Nagrywanie przez `AudioRecord`: **PCM WAV, 16 kHz, mono**, czyli format PROCESS-2. Bez kompresji, bo psułaby cechy akustyczne.
- Plik w prywatnym katalogu aplikacji. Wysyłka przez WorkManager (ponowienia, praca offline). **Plik usuwamy dopiero po udanym uploadzie i zarejestrowaniu nagrania w API** (`POST …/recordings`).
- Upload przez Firebase Storage SDK. Senior jest już zalogowany w Firebase (custom token z parowania).

### Kiedy senior robi ćwiczenie
- Po udzieleniu zgody backend **automatycznie tworzy cotygodniowe przypomnienie w kalendarzu** (moduł przypomnień). To przypomnienie systemowe: **nie da się go usunąć ani edytować**.
- Ćwiczenie jest dostępne od chwili przypomnienia do wykonania sesji, najpóźniej do następnego przypomnienia. Jedna sesja na tydzień.
- Poza tym czasem ekran ćwiczenia pokazuje, że **ćwiczenie nie jest teraz dostępne**, i kiedy będzie następne (`GET /voice/availability`).
- Po wycofaniu zgody przypomnienie znika. Po wygaśnięciu zgody zostaje, a ekran ćwiczenia prosi o ponowną zgodę.

## 7. Warianty zadań
- **3 zadania**:
  - **SFT** - wymień jak najwięcej słów z danej kategorii - 60s
  - **PFT** - wymień jak najwięcej słów na daną literę - 60s
  - **CTD** - opis obrazka - czas dowolny, 15–180 s
- **5 wariantów na zadanie**, rotowane w tej samej kolejności. Przy ćwiczeniu raz w tygodniu każdy wariant wraca co 5 tygodni.
- **Ta sama trudność:**
  - **litery:** podobna liczba polskich słów na daną literę
  - **kategorie:** podobna liczba typowych odpowiedzi
  - **obrazki:**  z **taką samą liczbą jednostek informacyjnych** i podobną złożonością sceny
- Model z PROCESS-2 widział tylko: zwierzęta, literę P, Cookie Theft. Inne warianty to dla niego nowe dane, więc wskaźniki dla opiekuna opieramy na wybranych cechach.

### Przechowywanie zadań
- **Definicje w bazie, w tabeli `voice.task_variants`.** Potrzebują ich backend (wybiera wariant i zwraca go telefonowi) i worker (liczy cechy względem litery, kategorii albo jednostek informacyjnych obrazka).
- **Rotacja w backendzie:** przy `POST /voice/sessions` backend bierze **dla każdego zadania osobno** wariant o następnej pozycji (`position`) po ostatnim **wysłanym** nagraniu tego zadania, a po 5. wraca do 1. Pominięte zadanie albo wygasła sesja nie przesuwają rotacji.
- Przydzielone warianty backend od razu zapisuje jako 3 wiersze `voice.recordings` (bez pliku), a telefon dostaje ich `recording_id`.
- **Obrazki CTD w aplikacji na telefonie** (zasoby APK, po `image_key`). Działają offline, a 5 statycznych obrazków nie wymaga pobierania. Worker i panel nie potrzebują pliku, tylko jednostek informacyjnych z bazy.
- Jednostki informacyjne naszych obrazków spisujemy ręcznie przy ich projektowaniu, tak jak dla Cookie Theft w literaturze.

## 8. Norma osobista
Porównujemy seniora **z nim samym**, a nie z innymi ludźmi. Każdy ma swój zwykły poziom: ktoś naturalnie mówi wolniej, ktoś wymienia mniej słów. To jest nasz punkt odniesienia.

- **Co śledzimy:** kilka wybranych cech, np. liczbę poprawnych słów, pauzy i jednostki informacyjne w opisie obrazka. Prawdopodobieństwo z modelu zapisujemy i pokazujemy opiekunowi jako sygnał pomocniczy. Liczymy je też z niepełnej sesji, z tych zadań, które są (1–3).
- **Jedna norma dla wszystkich wariantów** każdej cechy. Zakładamy, że warianty są równie trudne (§7).
- **Poznawanie zwykłego poziomu:** pierwsze 5 sesji, czyli pełny cykl wariantów, żeby każdy wariant był w normie. W tym czasie panel niczego nie ocenia, tylko pokazuje, że trwa poznawanie.
- **Kolejne sesje:** sprawdzamy, jak wynik ma się do zwykłego poziomu seniora. Wyniki wygładzamy, żeby jeden gorszy dzień nie zmieniał obrazu.
- **Kiedy pokazujemy zmianę:** dopiero gdy wynik przez kilka kolejnych sesji jest wyraźnie niższy niż zwykle. Panel pokazuje wtedy łagodny opis, np. „ostatnio trochę niżej niż zwykle”, nigdy ocenę ani etykietę.
- Opiekun widzi to tylko w panelu, bez powiadomień.

## 9. Model w workerze
- Wspólny pakiet **`grandly_ml`** w `zpi/ml/src/`. Te same funkcje w notebookach (trening) i w workerze (produkcja).
- Model jako plik z wersją w nazwie.
- `pipeline_version` i `model_version` zapisujemy przy każdym wyniku, ale zakładamy jedną wersję przez cały projekt. Zmiany pipeline'u nie obsługujemy (np. przeliczania starej normy).

---

## 10. Przechowywanie danych

### Co, gdzie, jak długo

| Dane | Gdzie | Retencja |
|---|---|---|
| Audio (telefon) | prywatny katalog aplikacji | do udanego uploadu |
| Audio (serwer) | Firebase Storage `voice/{senior_uid}/{recording_id}.wav` | do przetworzenia sesji |
| Transkrypt + znaczniki czasu słów | tylko worker (pamięć / katalog tymczasowy) | do końca zadania |
| Cechy, wyniki, norma, metadane | PostgreSQL, schemat `voice` | do wycofania zgody lub usunięcia konta (wygaśnięcie zgody ich nie usuwa) |
| Historia zgód | PostgreSQL, `voice.consents` | dopóki jest konto (zostaje też po wycofaniu) |

Nazwy plików to losowe UUID nagrań, bez imion. `senior_uid` jest potrzebny do reguł dostępu.

### Firebase Storage
- **Region UE**, wybierany przy tworzeniu bucketu i nie da się go zmienić.
- Wymaga planu **Blaze** (płatność za użycie), trzeba podpiąć kartę :(.
- **Security Rules**
- Worker używa `firebase-admin` z kontem serwisowym do pobrania i usunięcia audio.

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
    seniors ||--o{ baselines : "CASCADE"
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
        text code "np. PFT_K"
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
        text quality_status "OK / BAD"
        text quality_reason
        timestamptz uploaded_at "NULL = nie wysłane"
        timestamptz files_deleted_at
    }
    features {
        uuid id PK
        uuid recording_id FK,UK
        text pipeline_version UK
        jsonb features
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
    baselines {
        uuid id PK
        uuid senior_id FK
        text metric "np. SFT.correct_words, wspólna dla wariantów"
        text pipeline_version
        float median
        float mad
        float ewma
        int n_sessions
        text state "CALIBRATING / ACTIVE"
        int consecutive_deviations
        timestamptz updated_at
    }
```

`UK` oznacza klucz unikalny z dwóch kolumn: `(task, position)` w `task_variants` i `(recording_id, pipeline_version)` w `features`.

**Zgoda ważna** = jest wiersz w `consents` z `withdrawn_at IS NULL` i `expires_at > now()`. Wygasła zgoda działa jak brak zgody: nowe sesje są blokowane, a aplikacja pyta o zgodę jeszcze raz (nowy wiersz). Dotychczasowe wyniki i norma zostają do ponownej zgody.

### JSONB
- Typ kolumny **wbudowany w PostgreSQL**. Przechowuje JSON w formie binarnej, którą można przeszukiwać i indeksować.
- W SQLAlchemy: `from sqlalchemy.dialects.postgresql import JSONB`.
- **Dlaczego JSONB, a nie kolumna na cechę:** lista cech może się zmieniać bez migracji. Normę liczymy z cech w `features`, a w `voice.baselines` trzymamy tylko jej statystyki (mediana, MAD, EWMA). Strukturę walidujemy w Pydantic.

### Usuwanie danych
- **Po zakończeniu sesji** (`DONE`, `FAILED`, `EXPIRED`): worker usuwa audio ze Storage i lokalny transkrypt, ustawia `storage_path` na NULL oraz `files_deleted_at`.
- **Wycofanie zgody:** backend jawnie usuwa sesje seniora (a z nimi kaskadowo nagrania, cechy i wyniki), jego normę (`baselines`) i pliki `voice/{senior_uid}/` w Storage. **Wiersz zgody zostaje** z ustawionym `withdrawn_at`.
- **Usunięcie konta:** usunięcie seniora kasuje kaskadowo wszystkie wiersze `voice.*`, łącznie ze zgodami. Do tego pliki w Storage.
- **Dzienne sprzątanie:** wyszukuje pliki osierocone (np. upload bez zamkniętej sesji) i je usuwa w pętli workera.

### Dostęp
- Odczyt i usuwanie plików: tylko worker (Admin SDK, konto serwisowe). Z aplikacji wolno tylko wgrać własny plik.
- Endpoint opiekuna czyta `voice.scores` i `voice.baselines` (trend i wskaźniki), nigdy ścieżek do plików.
