# Backend

FastAPI + PostgreSQL backend. The database and the API run in Docker; tests run locally against the same Postgres container.

This README is about running it locally; for the production server on Azure see [deploy/README.md](../deploy/README.md).

## Requirements

- Docker Desktop
- Python 3.13 (only needed for running tests and creating migrations)

## Running the backend

From the project root:

```
cp .env.example .env
docker compose up -d
```

### Firebase credentials

The backend verifies Firebase ID tokens of logged-in users with a service account key of the `grandly-zpi` Firebase project. Without it neither `docker compose up` nor the tests start.

1. Get the key file (`grandly-zpi-firebase-adminsdk-....json`) from a team member through a private channel. If you have access to the Firebase console, you can generate your own instead: Project settings > Service accounts > Generate new private key.
2. Put it in the `secrets/` folder in the project root. The folder is git-ignored.
3. Set the path in `.env`, relative to the project root:

   ```
   FIREBASE_CREDENTIALS_PATH=./secrets/grandly-zpi-firebase-adminsdk-....json
   ```

Docker Compose mounts the file into the backend container read-only, so it never ends up in the image.

The key gives full admin access to the Firebase project: never commit it or share it in public channels. If it leaks, delete it in the Firebase console and generate a new one.

This starts:

- **postgres** - PostgreSQL 16, available on `localhost:5434`
- **backend** - the API on http://localhost:8000. Migrations are applied automatically on startup.
- **worker** - the background jobs (see [Background worker](#background-worker)), from the same image as the backend.

Interactive API docs (Swagger): http://localhost:8000/docs

The backend image contains a copy of the code, so after changing backend code rebuild it:

```
docker compose up -d --build backend worker
```

## Background worker

`python -m app.worker` runs every minute, next to the API:

1. **Stores occurrences whose time has come** as rows. From then on the past comes only from stored rows and is no longer calculated from the rules, so editing a reminder does not change the history.
2. **Marks missed tasks**: a PENDING occurrence of a category that needs confirmation (medication, measurement) becomes MISSED once its grace time is over, and the caregiver gets a MISSED_TASK alert.
3. **Raises NO_WAKE_UP alerts** for paired seniors who have not checked in by their `wake_up_alert_time`, once a day.
4. **Pushes new alerts** to the caregivers' browsers (see [Push notifications](#push-notifications)).

Logs: `docker logs -f zpi_worker`. To run it locally instead of in Docker (from the `backend` folder, virtualenv activated): `python -m app.worker`. Only one worker works at a time (a Postgres advisory lock), so running both by accident is harmless.

Editing a reminder that already has occurrences in the past creates a new reminder with a new id, which holds the changes; the old one keeps the history. An old id still leads to the newest version in `GET`, `PATCH` and `DELETE /reminders/{id}`.

## Push notifications

Alerts reach the caregiver as Web Push notifications in every browser where they turned notifications on in the panel (laptop or phone, no app needed). Without keys the backend runs normally, it just sends no pushes.

1. Generate a key pair once per environment (from the `backend` folder, virtualenv activated):

   ```
   python -m app.core.vapid_keys
   ```

2. Put `VAPID_PRIVATE_KEY` and `VAPID_SUBJECT` (a contact for the push services, e.g. `mailto:you@example.com`) into the root `.env`, and `VITE_VAPID_PUBLIC_KEY` into `web-caregiver/.env`. The private key is a secret like the Firebase key. A new pair makes every saved subscription invalid, so browsers have to turn notifications on again.
3. Restart: `docker compose up -d --build backend worker`.

How it works:

- The panel saves the browser's subscription with `POST /api/v1/push-subscriptions/` (one row per browser) and removes it with `DELETE` on logout.
- The message carries only data, `{"alert": ...}` in the same shape as `GET /alerts`; the panel's service worker decides the texts.
- An SOS is pushed right after the request. Other alerts are pushed by the worker in the round they are raised, so within a minute. `alerts.sent_at` marks a sent alert; when no browser could be reached, the worker tries again every round. Alerts older than an hour are not pushed any more.
- SOS is sent with high urgency (wakes a sleeping phone at once) and kept by the push service for 24 h if the device is offline, other alerts for 2 h.
- Browsers that unsubscribed (the push service answers 404 or 410) are removed.
- Web Push needs `https://` or `localhost`; on an iPhone only in the panel added to the Home Screen.

## Image generation

`POST /api/v1/images/generate` (a senior's phone only, paired or [standalone](#standalone-seniors)) generates an image with wishes using Gemini and returns it as the file; the phone shares it. Body: `category` (`MORNING`, `EVENING`, `BIRTHDAY`, `NAME_DAY`, `CHRISTMAS`, `EASTER`, `WELL_WISHES`, `THANKS`, `OTHER`), optional `text` (the caption, the category's default caption otherwise), `notes` (required for `OTHER`), `character` and `language` (`pl` / `en`, for the default caption).

- Needs `GEMINI_API_KEY` (Google AI Studio) in the root `.env`; without it the endpoint answers 503.
- At most `IMAGE_DAILY_LIMIT` (10) calls per paired senior and `IMAGE_STANDALONE_DAILY_LIMIT` (3) per standalone senior per local day, 429 after that. Every call counts, also a refused one.
- All standalone seniors together get at most `IMAGE_STANDALONE_GLOBAL_DAILY_LIMIT` (300) calls per UTC day, 503 after that, so self-registered accounts cannot run up the Gemini bill.
- 422 when the model refuses or returns no image, 503 when it is unreachable.
- Images are not stored; `image_generations` only records when each call was made.
- Tests never call Gemini (a fake generator in `conftest.py`).

## Standalone seniors

A senior who uses the app without a caregiver can still generate images. The phone signs in anonymously with Firebase (`signInAnonymously()`) and registers once:

- `POST /api/v1/standalone-seniors/` with `{"timezone": "Europe/Warsaw"}`: 201 with the new account, 200 with the same one when it is called again (the timezone is updated).
- `GET /api/v1/standalone-seniors/me` - the account; 403 `Standalone senior not registered` before registering.
- `DELETE /api/v1/standalone-seniors/me` - deletes the account with its image history.

The account (`standalone_seniors`) is separate from `seniors`: it has no caregiver, no reminders and no other data, and an anonymous token gets 403 on every other endpoint. An abusing account can be switched off by setting its `blocked_at`; it then gets 403.

Anyone can create an anonymous Firebase user, and reinstalling the app gives a new one, so the per-account limit alone does not stop abuse; the global limit does.

## Voice exercise

The weekly voice exercise of the senior (design: `ml/reports/voice_architecture.md`). Its tables live in a separate PostgreSQL schema, `voice`, all hanging on `seniors` with `ON DELETE CASCADE`.

Available so far, all from the senior's own phone:

- `GET / POST /api/v1/voice/consent` - the consent's state (`NONE`, `ACTIVE`, `EXPIRED`, `WITHDRAWN`) and granting it for 6 months. Granting again while it is valid returns the same consent.
- `DELETE /api/v1/voice/consent` - withdraws the consent and deletes the sessions, their results, the personal norm and the audio files; the consent rows stay as history.
- `POST /api/v1/voice/sessions` - starts a session with a recording for each task (SFT, PFT, CTD) in the next variant of its rotation; the senior's open session is returned instead of a new one. Needs a valid consent.
- `GET /api/v1/voice/sessions/current` - the open session, e.g. after an app restart.
- `PUT /api/v1/voice/sessions/{id}/recordings/{recording_id}` - uploads one task's audio (multipart, field `file`): WAV, 16 kHz, mono, 16-bit PCM, at most 8 MB and 200 s. The duration is read from the file; uploading again replaces it while the session is open.
- `POST /api/v1/voice/sessions/{id}/complete` - closes the session for processing, also with 1-2 recordings uploaded.

The worker closes sessions left open for 24 hours: with an uploaded recording they are queued, without one they expire.

**Audio files** are named `{senior_id}/{recording_id}.wav` (the path is always made by the backend, never taken from the phone) and kept in one of two places, chosen by `VOICE_STORAGE_BACKEND`:

- `local` (the default): the server's own disk, in `VOICE_STORAGE_DIR`. In Docker that is the `voice_data` volume at `/data/voice`; a locally run backend uses `data/voice` in the project root (git-ignored). Withdrawing the consent or deleting the senior removes the senior's folder.
- `azure`: a private Azure Blob container (`AZURE_STORAGE_CONTAINER`, `voice-recordings` by default) with the same names. The app signs in with `AZURE_STORAGE_CONNECTION_STRING` (a secret: only in `deploy/.env` on the server, never in the repository), or, without one, with the identity of the machine for the account in `AZURE_STORAGE_ACCOUNT_URL`. Withdrawing the consent or deleting the senior removes the senior's blobs.

The phone always uploads through the API: the file is checked (format, length) on a temporary file and only then stored. If Azure cannot be reached the upload answers `503` and nothing is recorded, so the phone can try again. A blob that could not be deleted is logged; set a lifecycle rule on the container (e.g. delete after 30 days) as a safety net.

**Task variants**: 5 per task, seeded by the migration `8bbd0e34090c` from `alembic/data/8bbd0e34090c_voice_task_variants.json` (chosen in `ml/reports/cognitive_tasks.md`, file written by `ml/task_variants/export_seed.py`). The phone gets only its part of a variant's `params` (category, letter or picture, time limits); the lexicons and information units are for the voice-worker.

Not there yet: the weekly reminder and `GET /voice/availability`, the voice-worker and the caregiver's trend.

## Profile photos

Seniors and caregivers can have a profile photo:

- `PUT /api/v1/seniors/{id}/photo` / `PUT /api/v1/caregivers/{id}/photo` (multipart, field `file`): JPEG, PNG or WebP, at most 10 MB and 50 megapixels. The senior's caregiver sets the senior's photo, a caregiver only their own.
- `DELETE` on the same paths removes it (204 also when there is none).
- `GET` on the same paths returns it as `image/webp`: a senior's photo to its caregiver and its phone, a caregiver's photo to the caregiver and the phones of their seniors. 404 when there is none.

Every upload is decoded and saved again as a 256x256 WebP, cropped to the centre and turned upright, so no metadata of the original (e.g. a phone's GPS position) is kept. `photo_updated_at` in the senior and caregiver responses tells whether there is a photo and when it changed; the senior's phone loads its caregiver's photo directly, 404 meaning there is none. `GET` answers with an `ETag` and `Cache-Control: private, no-cache`, so the browser keeps a copy and gets `304` while it is current.

The `<img>` tag cannot send the token, so the panel fetches the photo with `fetch` and shows it through `URL.createObjectURL`.

**Storage**, chosen by `PHOTO_STORAGE_BACKEND`, named `seniors/{id}.webp` and `caregivers/{id}.webp`:

- `local` (the default): `PHOTO_STORAGE_DIR`, in Docker the `photo_data` volume at `/data/photos`, locally `data/photos` (git-ignored).
- `azure`: a private container `PHOTO_STORAGE_CONTAINER` (`profile-photos` by default) in the same storage account as the voice recordings, with the same credentials. Create the container in the portal first. Keep any lifecycle rule for the recordings limited to their container.

Deleting a senior or a caregiver's account removes their photos as well. Tests always use a temporary folder.

## Running tests

### First-time setup

From the `backend` folder:

```
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
```

On macOS/Linux activate with `source .venv/bin/activate`.

If PowerShell blocks the activation script, run once:
`Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`

### Running

The Postgres container must be running (`docker compose up -d`). Then, from the `backend` folder with the virtualenv activated:

```
pytest
```

Useful options:

```
pytest -v                                        # list every test with PASSED/FAILED
pytest tests/test_seniors.py                     # one file
pytest -k filter                                 # only tests with "filter" in the name
pytest tests/test_seniors.py::test_get_senior    # a single test
pytest -x                                        # stop at the first failure
```

After `requirements.txt` changes, run `pip install -r requirements.txt` again.

### How the test database works

- Tests use a separate database, `zpi_test` (configurable with `POSTGRES_TEST_DB` in `.env`), inside the same Postgres container. Your development data in `zpi_db` is never touched.
- The test database is created automatically on the first test run.
- Tables are recreated from the models at the start of every run and emptied after each test, so every test starts with a clean database.
- The built-in reminder categories (`app/db/seed_data.py`) are inserted once per run and kept between tests.
- Shared fixtures live in `tests/conftest.py`:
  - `client` - HTTP client for calling the API
  - `db` - database session, for inserting data that has no API yet
  - `make_caregiver`, `make_senior`, `make_reminder` - create test data in one line, e.g. `await make_senior(first_name="Jan")`
  - `category_ids` - seeded category ids by code, e.g. `category_ids["MEDICATION"]`
  - `sign_in` - send requests as a logged-in Firebase user without a real ID token, e.g. `sign_in(uid="abc", name="Anna Nowak")`
  - `make_reminder_with_history` - insert a reminder with a missed occurrence and its alert for a senior

### Tests on GitHub

Every pull request that changes `backend/` (and every such push to `main`) runs the `Backend Tests` workflow (`.github/workflows/backend-tests.yml`). It starts its own Postgres, applies all migrations to an empty database, runs `alembic check` to make sure no migration is missing for a model change, and then runs `pytest`. No secrets are needed: the tests never use the real Firebase key.

## Database migrations

Migrations are managed with Alembic. After changing models, generate a migration from the `backend` folder (virtualenv activated, Postgres running):

```
alembic revision --autogenerate -m "describe the change"
```

Review the generated file in `alembic/versions/`. Autogenerate does not handle everything, add these by hand:

- **Data**, e.g. seeding the built-in categories
- **New values in an existing enum** (`ALTER TYPE ... ADD VALUE`), and dropping enum types that are no longer used
- **Names of constraints** in `downgrade` (Alembic warns about unnamed ones)

Then apply it:

```
alembic upgrade head
```

To check that the migrations match the models, run `alembic check` (it should report "No new upgrade operations detected").

Alembic connects to the same database as the app, using the settings from `.env`. To run the migrations on a different database, set `ALEMBIC_DATABASE_URL`, e.g. `postgresql+psycopg2://user:password@localhost:5434/other_db`.

## Demo data

To fill the database with example seniors for a presentation or manual testing (from the `backend` folder, virtualenv activated, Postgres running and migrated):

```
python -m app.db.seed_demo                                  # the shared demo account, senior.zpi@gmail.com
python -m app.db.seed_demo --caregiver-email you@gmail.com  # any other account
python -m app.db.seed_demo --replace                        # remove the account's seniors first, then seed again
```

- The caregiver must exist: sign in to the web panel with the account once before seeding.
- It adds two seniors in Polish (Jan Kowalski and Maria Nowak) with reminders of every category, two weeks of history, alerts (missed pills, a late confirmation, a missing check-in, an SOS) and morning check-ins. Dates are relative to today. Every past occurrence is stored, as the worker would have done.
- It refuses to run when the account already has seniors, unless `--replace` is given. `--replace` deletes those seniors with all their data, and their paired phones have to be paired again.
- The seniors are marked as paired (`paired_at` is set), but no phone is signed in for them. To use a real phone, pair it to a senior from the panel with a QR code.

For the voice report, `seed_voice` adds two more seniors with about half a year of weekly voice exercises:

```
python -m app.db.seed_voice                                  # the shared demo account, senior.zpi@gmail.com
python -m app.db.seed_voice --caregiver-email you@gmail.com  # any other account
python -m app.db.seed_voice --weeks 30                       # a longer history (default 24, at least 14)
python -m app.db.seed_voice --replace                        # remove the two seeded seniors first, then seed again
```

- Halina Wiśniewska stays in her usual range. Stanisław Zieliński declines over the last weeks, so his overall index and fluency indicators show "lower than usual". Every session has all three tasks of good quality, so the charts have no gaps (one week is skipped).
- Only numbers are seeded, no audio: every session is DONE, with its features and score, as after the voice-worker. Nothing is left QUEUED, so it is safe on a server with a running voice-worker.
- It leaves the caregiver's other seniors alone. Run `seed_demo` first: it refuses to run when the account already has seniors.

## Calling the API by hand (Swagger)

Most endpoints need a Firebase ID token of a signed-in caregiver. The most reliable way to get one is to read the token the web panel stores:

1. Run the backend and the web panel, and sign in to the panel with Google (e.g. with senior.zpi@gmail.com).
2. In the panel tab open the browser console (F12 > Console). Firefox may ask you to type `allow pasting` first. Run:

   ```js
   indexedDB.open('firebaseLocalStorageDb').onsuccess = (e) =>
     e.target.result.transaction('firebaseLocalStorage').objectStore('firebaseLocalStorage')
       .getAll().onsuccess = (r) => {
         const item = r.target.result.find((i) => i.value?.stsTokenManager?.accessToken);
         window.zpiToken = item.value.stsTokenManager.accessToken;
         console.log('token ready, length:', window.zpiToken.length);
       };
   ```

3. Copy the token with a separate command (inside the snippet above `copy()` silently does nothing in Firefox):

   ```js
   copy(window.zpiToken)
   ```

4. Open http://localhost:8000/docs, reload the page to clear an old token, click **Authorize** and paste the token into **HTTPBearer** (without the word `Bearer`). Every request sent from Swagger now carries it.

The token is valid for one hour; after that the API answers `401 Token expired`, repeat steps 2-4. A token that is damaged in any way (cut off, or not the panel's current token) is rejected as `401 Invalid token`.

To call the API from PowerShell instead, read the clipboard right after step 3, without copying anything in between (pasting the token into a prompt can cut it off):

```powershell
$token = (Get-Clipboard -Raw).Trim()
Invoke-RestMethod http://localhost:8000/api/v1/seniors/ -Headers @{ Authorization = "Bearer $token" }
```

The token works as your login until it expires: don't share it, commit it or paste it into websites that decode tokens.

## Project structure

```
backend/
├── app/
│   ├── api/v1/       # endpoints (routers)
│   ├── core/         # settings (read from the root .env)
│   ├── db/           # database engine and session
│   ├── models/       # SQLAlchemy models
│   ├── schemas/      # Pydantic request/response schemas
│   ├── services/     # business logic
│   ├── worker/       # background jobs (python -m app.worker)
│   └── main.py       # FastAPI app
├── alembic/          # migrations
└── tests/            # pytest tests
```
