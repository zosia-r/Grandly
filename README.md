<p align="center">
  <img src="web-caregiver/public/logo.png" alt="Grandly" width="140">
</p>

<h1 align="center">Grandly</h1>

<p align="center">
  Wsparcie codziennej samodzielności seniora i wczesne wykrywanie zmian poznawczych na podstawie mowy
</p>

---

## O projekcie

Grandly to system dla seniorów i ich opiekunów. Składa się z dwóch aplikacji:

- **aplikacja mobilna seniora** na Androida, z dużymi przyciskami i czytelnym tekstem, prowadzi przez plan dnia, przypomina o lekach i wydarzeniach, pozwala dzwonić, pisać SMS-y głosem, wysłać alarm SOS i stworzyć kartkę z życzeniami;
- **panel opiekuna** w przeglądarce (także jako PWA z powiadomieniami push) służy do zarządzania kalendarzem i przypomnieniami seniora oraz do odbierania alertów o pominiętych zadaniach.

Raz w tygodniu senior może wykonać krótkie **ćwiczenie głosowe**: wymienia słowa z kategorii, wymienia słowa na literę i opisuje obrazek. Nagrania analizuje model uczenia maszynowego, a opiekun widzi trend wyników porównany ze zwykłym poziomem seniora.

## Architektura

```mermaid
flowchart LR
    M["Aplikacja mobilna<br/>(Android)"] -- REST --> B
    W["Panel opiekuna<br/>(React, PWA)"] -- REST --> B
    B["Backend<br/>(FastAPI)"] --> DB[("PostgreSQL")]
    B --> S[("Azure Blob Storage")]
    WK["Worker<br/>(alerty, push)"] --> DB
    VW["Voice-worker<br/>(grandly_ml)"] --> DB
    VW --> S
```

## Struktura repozytorium

| Katalog | Zawartość | Technologie |
|---|---|---|
| [`mobile-senior/`](mobile-senior) | aplikacja mobilna seniora | Kotlin, Jetpack Compose, Room, Hilt |
| [`web-caregiver/`](web-caregiver) | panel opiekuna | React 19, TypeScript, Vite, Tailwind CSS |
| [`backend/`](backend) | API, baza danych, worker alertów | Python 3.13, FastAPI, SQLAlchemy, Alembic |
| [`ml/`](ml) | trening modelu i pakiet `grandly_ml` | WhisperX, openSMILE, Silero VAD, scikit-learn |
| [`voice-worker/`](voice-worker) | przetwarzanie nagrań ćwiczeń głosowych | Python, `grandly_ml` |
| [`deploy/`](deploy) | wdrożenie na maszynie wirtualnej Azure | Docker Compose, Caddy, GitHub Actions |

## Wypróbuj

- **Panel opiekuna:** [grandly.belgiumcentral.cloudapp.azure.com](https://grandly.belgiumcentral.cloudapp.azure.com). Działa w przeglądarce na komputerze i telefonie, można go też zainstalować jako aplikację (PWA).
- **Aplikacja mobilna seniora:** plik APK do pobrania w zakładce [Releases](../../releases/latest). Wymaga Androida 8.0 lub nowszego, a przy instalacji zgody na instalowanie aplikacji z nieznanych źródeł.

## Dokumentacja

- [backend/README.md](backend/README.md): konfiguracja, Firebase, testy i migracje
- [ml/README.md](ml/README.md): model, pakiet `grandly_ml`, raporty z eksperymentów
- [deploy/README.md](deploy/README.md): serwer produkcyjny i proces wdrażania
- [scripts/README.md](scripts/README.md): testowanie panelu i powiadomień push na telefonie

## Zespół

Projekt powstał w ramach przedmiotu Zespołowe Przedsięwzięcie Inżynierskie na Politechnice Wrocławskiej.

<p align="center">
  Alicja Bonar 💜 Anna Kępowicz 💜 Alicja Rembisz 💜 Zofia Różańska
</p>
