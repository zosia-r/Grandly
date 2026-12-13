import json
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from pathlib import Path
from types import SimpleNamespace
from typing import AsyncGenerator
from uuid import UUID, uuid4

import pytest
from firebase_admin import auth as firebase_auth_module
from httpx import ASGITransport, AsyncClient
from pywebpush import WebPushException
from sqlalchemy import func, insert, select, text
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker, create_async_engine
from sqlalchemy.pool import NullPool

import app.models  # noqa: F401  (registers all models on Base.metadata)
from app.core.config import settings
from app.core.security import FirebaseUser, VerifiedToken, get_verified_token, senior_firebase_uid
from app.db.seed_data import DEFAULT_CATEGORIES
from app.db.session import Base, get_db
from app.main import app
from app.models import (
    Alert,
    AlertType,
    Caregiver,
    Category,
    ImageGeneration,
    Occurrence,
    OccurrenceStatus,
    PushSubscription,
    Reminder,
    Senior,
    SeniorPairingCode,
    StandaloneSenior,
    VoiceConsent,
    VoiceFeatures,
    VoiceRecording,
    VoiceScore,
    VoiceSession,
    VoiceTaskVariant,
    WakeUp,
    WorkerState,
)
from app.models.voice import VoiceSessionStatus, VoiceTask
from app.schemas.caregiver import CaregiverResponse
from app.services import image_generator as image_generator_module
from app.services import push_service
from app.services.image_generator import GeneratedImage, ImageGenerator, get_image_generator


async def _create_test_database_if_missing() -> None:
    """Connect to the main database and create the test database on first run."""
    admin_engine = create_async_engine(
        settings.DATABASE_URL,
        poolclass=NullPool,
        isolation_level="AUTOCOMMIT",  # CREATE DATABASE can't run inside a transaction
    )
    async with admin_engine.connect() as conn:
        exists = await conn.scalar(
            text("SELECT 1 FROM pg_database WHERE datname = :name"),
            {"name": settings.POSTGRES_TEST_DB},
        )
        if not exists:
            await conn.execute(text(f'CREATE DATABASE "{settings.POSTGRES_TEST_DB}"'))
    await admin_engine.dispose()


@pytest.fixture(scope="session")
async def engine():
    await _create_test_database_if_missing()

    engine = create_async_engine(settings.TEST_DATABASE_URL, poolclass=NullPool)
    async with engine.begin() as conn:
        # Wipe the whole schemas, so tables and enum types removed from the models don't linger
        await conn.execute(text("DROP SCHEMA IF EXISTS voice CASCADE"))
        await conn.execute(text("DROP SCHEMA public CASCADE"))
        await conn.execute(text("CREATE SCHEMA public"))
        await conn.execute(text("CREATE SCHEMA voice"))
        await conn.run_sync(Base.metadata.create_all)
        await conn.execute(insert(Category), DEFAULT_CATEGORIES)
    yield engine
    await engine.dispose()


@pytest.fixture
async def db(engine) -> AsyncGenerator[AsyncSession, None]:
    session_factory = async_sessionmaker(engine, expire_on_commit=False, autoflush=False)
    async with session_factory() as session:
        yield session

    # Empty all tables so each test starts clean (categories are fixed seed data, keep them)
    tables = ", ".join(
        t.fullname for t in Base.metadata.sorted_tables if t.name != Category.__tablename__
    )
    async with engine.begin() as conn:
        await conn.execute(text(f"TRUNCATE {tables} RESTART IDENTITY CASCADE"))


@pytest.fixture
async def client(db) -> AsyncGenerator[AsyncClient, None]:
    """HTTP client for the API that uses the test database instead of zpi_db."""
    app.dependency_overrides[get_db] = lambda: db
    async with AsyncClient(transport=ASGITransport(app=app), base_url="http://test") as c:
        yield c
    app.dependency_overrides.clear()


def _accept_token(claims: dict, auth_time: datetime) -> None:
    """Make the API accept a token with these claims, without a real ID token.

    Only the Firebase verification is skipped: who the token belongs to (caregiver or senior)
    is still decided by the real code. The `client` fixture removes the override after the test.
    """
    token = VerifiedToken(claims=claims, auth_time=auth_time)
    app.dependency_overrides[get_verified_token] = lambda: token


@pytest.fixture
def sign_in():
    """Make the API treat requests as sent by a caregiver signed in with Google.

    Call it with the claims to change, e.g. `sign_in(uid="other", name="Maria Lis")`.
    """

    def _sign_in(**claims) -> FirebaseUser:
        user = FirebaseUser(
            **{
                "uid": "firebase-uid",
                "email": "anna.nowak@example.com",
                "name": "Anna Nowak",
                "email_verified": True,
                "auth_time": datetime.now(timezone.utc),
                **claims,
            }
        )
        _accept_token(
            {
                "uid": user.uid,
                "email": user.email,
                "name": user.name,
                "email_verified": user.email_verified,
                "firebase": {"sign_in_provider": "google.com"},
            },
            user.auth_time,
        )
        return user

    return _sign_in


@pytest.fixture
def sign_in_senior():
    """Make the API treat requests as sent by the paired phone of this senior (by id)."""

    def _sign_in_senior(senior_id: str, uid: str | None = None) -> None:
        _accept_token(
            {
                "uid": uid if uid is not None else senior_firebase_uid(UUID(senior_id)),
                "firebase": {"sign_in_provider": "custom"},
            },
            datetime.now(timezone.utc),
        )

    return _sign_in_senior


@pytest.fixture
def sign_in_anonymous():
    """Make the API treat requests as sent by an anonymous Firebase user (a standalone senior's phone)."""

    def _sign_in_anonymous(uid: str = "anonymous-uid") -> None:
        _accept_token(
            {"uid": uid, "firebase": {"sign_in_provider": "anonymous"}},
            datetime.now(timezone.utc),
        )

    return _sign_in_anonymous


@pytest.fixture
def make_standalone_senior(db):
    """Insert a standalone senior, e.g. `await make_standalone_senior(firebase_uid="abc")`."""

    async def _make(**overrides) -> StandaloneSenior:
        standalone_senior = StandaloneSenior(**{"firebase_uid": f"anonymous-{uuid4()}", **overrides})
        db.add(standalone_senior)
        await db.commit()
        await db.refresh(standalone_senior)
        # Detached, so later commits of the test do not expire its attributes
        db.expunge(standalone_senior)
        return standalone_senior

    return _make


class FakeFirebaseAuth:
    """Stands in for the Firebase Admin user management calls."""

    def __init__(self) -> None:
        self.deleted_uids: list[str] = []
        self.delete_users_calls: list[list[str]] = []
        # delete_users reports these as failed
        self.undeletable_uids: set[str] = set()
        self.revoked_uids: list[str] = []
        self.custom_token_uids: list[str] = []
        # Set to an exception instance to make the next calls raise it
        self.error: Exception | None = None
        # The same for one call only, by name, e.g. errors["revoke_refresh_tokens"]
        self.errors: dict[str, Exception] = {}

    def _raise_if_failing(self, call: str) -> None:
        if self.error is not None:
            raise self.error
        if call in self.errors:
            raise self.errors[call]

    def delete_user(self, uid: str) -> None:
        self._raise_if_failing("delete_user")
        self.deleted_uids.append(uid)

    def delete_users(self, uids: list[str]) -> SimpleNamespace:
        self._raise_if_failing("delete_users")
        assert 0 < len(uids) <= 1000, "the real call allows 1 to 1000 uids"
        self.delete_users_calls.append(list(uids))
        # Like the real one: failures are in the result, missing users count as deleted
        failed = [uid for uid in uids if uid in self.undeletable_uids]
        self.deleted_uids.extend(uid for uid in uids if uid not in failed)
        return SimpleNamespace(
            success_count=len(uids) - len(failed), failure_count=len(failed), errors=[]
        )

    def revoke_refresh_tokens(self, uid: str) -> None:
        self._raise_if_failing("revoke_refresh_tokens")
        self.revoked_uids.append(uid)

    def create_custom_token(self, uid: str) -> bytes:
        self._raise_if_failing("create_custom_token")
        self.custom_token_uids.append(uid)
        # The real one returns a signed JWT as bytes
        return f"custom-token-for-{uid}".encode()


@pytest.fixture(autouse=True)
def firebase_auth(monkeypatch) -> FakeFirebaseAuth:
    """Keep every test away from the real Firebase project."""
    fake = FakeFirebaseAuth()
    for call in ("delete_user", "delete_users", "revoke_refresh_tokens", "create_custom_token"):
        monkeypatch.setattr(firebase_auth_module, call, getattr(fake, call))
    return fake


class FakeWebPush:
    """Stands in for the browsers' push services: records what would be sent."""

    def __init__(self) -> None:
        # One dict per message: endpoint, message (parsed JSON), ttl, urgency
        self.sent: list[dict] = []
        # Answer of the push service per endpoint: an HTTP status or an exception to raise;
        # 201 when not given
        self.answers: dict[str, int | Exception] = {}

    async def __call__(self, subscription_info: dict, data: str, headers: dict, ttl: int, **_) -> None:
        endpoint = subscription_info["endpoint"]
        answer = self.answers.get(endpoint, 201)
        if isinstance(answer, Exception):
            raise answer
        if answer > 202:
            # Like the real one: any status above 202 raises, with the response attached
            raise WebPushException("Push failed", response=SimpleNamespace(status_code=answer, text=""))

        self.sent.append(
            {"endpoint": endpoint, "message": json.loads(data), "ttl": ttl, "urgency": headers["Urgency"]}
        )


@pytest.fixture(autouse=True)
def web_push(monkeypatch, engine) -> FakeWebPush:
    """Keep every test away from the real push services, with Web Push turned on.

    The immediate SOS push opens its own session; it uses the test database too.
    """
    fake = FakeWebPush()
    monkeypatch.setattr(push_service, "webpush_async", fake)
    monkeypatch.setattr(settings, "VAPID_PRIVATE_KEY", "test-private-key")
    monkeypatch.setattr(settings, "VAPID_SUBJECT", "mailto:test@example.com")
    monkeypatch.setattr(
        push_service,
        "AsyncSessionLocal",
        async_sessionmaker(engine, expire_on_commit=False, autoflush=False),
    )
    return fake


class FakeImageGenerator(ImageGenerator):
    """Stands in for Gemini: records the prompts, returns fixed bytes or raises `error`."""

    IMAGE = b"\x89PNG\r\n\x1a\nfake-image"

    def __init__(self) -> None:
        self.prompts: list[str] = []
        self.error: Exception | None = None

    async def generate(self, prompt: str) -> GeneratedImage:
        self.prompts.append(prompt)
        if self.error is not None:
            raise self.error
        return GeneratedImage(data=self.IMAGE, mime_type="image/png")


def _no_gemini(*args, **kwargs):
    raise AssertionError("Tests must never call Gemini")


@pytest.fixture(autouse=True)
def image_generator(monkeypatch) -> FakeImageGenerator:
    """Keep every test away from Gemini, even with GEMINI_API_KEY in .env."""
    monkeypatch.setattr(settings, "GEMINI_API_KEY", None)
    monkeypatch.setattr(image_generator_module.genai, "Client", _no_gemini)
    fake = FakeImageGenerator()
    app.dependency_overrides[get_image_generator] = lambda: fake
    yield fake
    app.dependency_overrides.pop(get_image_generator, None)


@pytest.fixture(autouse=True)
def photo_storage(monkeypatch, tmp_path) -> Path:
    """Keep every test's profile photos in a temporary folder, even with azure in .env."""
    monkeypatch.setattr(settings, "PHOTO_STORAGE_BACKEND", "local")
    monkeypatch.setattr(settings, "PHOTO_STORAGE_DIR", tmp_path / "photos")
    return tmp_path / "photos"


@pytest.fixture
def make_caregiver(db):
    """Insert a caregiver directly in the database and return it as the API would.

    Caregivers are created on the first login, so there is no plain create endpoint to use.
    """
    counter = 0

    async def _make(**overrides) -> dict:
        nonlocal counter
        counter += 1
        caregiver = Caregiver(
            **{
                "first_name": "Anna",
                "last_name": "Nowak",
                "email": f"caregiver{counter}@example.com",
                "firebase_uid": f"test-uid-{counter}",
                **overrides,
            }
        )
        db.add(caregiver)
        await db.commit()
        return CaregiverResponse.model_validate(caregiver).model_dump(mode="json")

    return _make


@pytest.fixture
def as_caregiver(db, sign_in):
    """Send requests as the given caregiver (by id) inside `async with as_caregiver(id):`.

    The test's own sign-in is restored afterwards.
    """

    @asynccontextmanager
    async def _as_caregiver(caregiver_id: str):
        firebase_uid = await db.scalar(
            select(Caregiver.firebase_uid).where(Caregiver.id == UUID(caregiver_id))
        )
        previous_sign_in = app.dependency_overrides.get(get_verified_token)
        sign_in(uid=firebase_uid)
        try:
            yield
        finally:
            if previous_sign_in is None:
                app.dependency_overrides.pop(get_verified_token, None)
            else:
                app.dependency_overrides[get_verified_token] = previous_sign_in

    return _as_caregiver


@pytest.fixture
def make_senior(client, as_caregiver, make_caregiver):
    """Create a senior through the API (with a new caregiver unless one is given).

    The request is sent as that caregiver; the test's own sign-in is restored afterwards.
    """

    async def _make(caregiver_id: str | None = None, **overrides) -> dict:
        if caregiver_id is None:
            caregiver_id = (await make_caregiver())["id"]
        payload = {"first_name": "Jan", "last_name": "Kowalski", "sex": "FEMALE", **overrides}

        async with as_caregiver(caregiver_id):
            response = await client.post("/api/v1/seniors/", json=payload)

        assert response.status_code == 201, response.text
        return response.json()

    return _make


@pytest.fixture
async def category_ids(db) -> dict[str, str]:
    """Seeded category ids by code, e.g. category_ids["MEDICATION"]."""
    result = await db.execute(select(Category.code, Category.id))
    return {code: str(category_id) for code, category_id in result.all()}


@pytest.fixture
def make_reminder(client, db, make_senior, as_caregiver, category_ids):
    """Create a reminder through the API (with a new senior unless one is given).

    The request is sent as the senior's caregiver; the test's own sign-in is restored afterwards.
    """

    async def _make(senior_id: str | None = None, **overrides) -> dict:
        if senior_id is None:
            senior_id = (await make_senior())["id"]
        caregiver_id = await db.scalar(select(Senior.caregiver_id).where(Senior.id == UUID(senior_id)))
        payload = {
            "senior_id": senior_id,
            "category_id": category_ids["MEDICATION"],
            "title": "Blood pressure pills",
            "starts_at_local": "2026-10-20T08:00:00",
            "rrule": "FREQ=DAILY",
            **overrides,
        }

        async with as_caregiver(str(caregiver_id)):
            response = await client.post("/api/v1/reminders/", json=payload)
        assert response.status_code == 201, response.text
        return response.json()

    return _make


@pytest.fixture
def make_push_subscription(db):
    """Insert a browser subscribed to the caregiver's notifications; returns its endpoint."""
    counter = 0

    async def _make(caregiver_id: str) -> str:
        nonlocal counter
        counter += 1
        endpoint = f"https://fcm.googleapis.com/fcm/send/browser-{counter}"
        db.add(PushSubscription(caregiver_id=UUID(caregiver_id), endpoint=endpoint, p256dh="key", auth="secret"))
        await db.commit()
        return endpoint

    return _make


@pytest.fixture
def count_rows_per_table(db):
    """Rows in every table that holds someone's data, e.g. {"seniors": 2, ...}.

    Leaves out the fixed categories and voice task variants, and the worker's own progress.
    """
    not_personal = {
        Category.__table__,
        VoiceTaskVariant.__table__,
        WorkerState.__table__,
        # Phones without a caregiver, not data of any caregiver or senior
        StandaloneSenior.__table__,
    }

    async def _count() -> dict[str, int]:
        db.expire_all()
        return {
            table.fullname: await db.scalar(select(func.count()).select_from(table))
            for table in Base.metadata.sorted_tables
            if table not in not_personal
        }

    return _count


@pytest.fixture
def fill_senior_data(db, make_reminder_with_history):
    """Give the senior a row in every table that holds senior data.

    Used to check that deleting removes everything; a new table for senior data has to be
    filled here too, the deletion tests check that no table is left empty.
    """

    async def _fill(senior_id: str) -> None:
        await make_reminder_with_history(senior_id)

        # A reminder edited once: the version before the edit points to the newest one
        category_id = await db.scalar(select(Category.id).where(Category.code == "EVENT"))
        newest = Reminder(
            senior_id=UUID(senior_id),
            category_id=category_id,
            title="Coffee with Ewa",
            starts_at_local=datetime(2026, 10, 15, 15, 0),
        )
        db.add(newest)
        await db.flush()
        db.add(
            Reminder(
                senior_id=UUID(senior_id),
                category_id=category_id,
                title="Coffee with Ewa",
                starts_at_local=datetime(2026, 10, 15, 14, 0),
                is_active=False,
                replaced_by_id=newest.id,
            )
        )

        db.add_all(
            [
                Alert(senior_id=UUID(senior_id), type=AlertType.SOS),
                WakeUp(
                    senior_id=UUID(senior_id),
                    local_date=datetime(2026, 10, 15).date(),
                    woke_up_at=datetime(2026, 10, 15, 5, 30, tzinfo=timezone.utc),
                ),
                SeniorPairingCode(
                    senior_id=UUID(senior_id),
                    # Unique per senior
                    code_hash=UUID(senior_id).hex * 2,
                    expires_at=datetime(2026, 10, 15, 12, 0, tzinfo=timezone.utc),
                ),
                ImageGeneration(senior_id=UUID(senior_id)),
            ]
        )
        await _fill_voice_data(senior_id)
        await db.commit()

    async def _fill_voice_data(senior_id: str) -> None:
        """A consent and one processed session with all its results."""
        # Task variants are shared, not senior data: reuse the one of an earlier senior
        variant = await db.scalar(select(VoiceTaskVariant).where(VoiceTaskVariant.code == "PFT_K"))
        if variant is None:
            variant = VoiceTaskVariant(
                task=VoiceTask.PFT,
                position=1,
                code="PFT_K",
                instruction_text="Wymień jak najwięcej słów na literę K.",
                params={"letter": "k", "time_limit_s": 60, "relative_yield": 1.0},
            )

        session = VoiceSession(
            senior_id=UUID(senior_id),
            status=VoiceSessionStatus.DONE,
            completed_at=datetime(2026, 10, 15, 9, 0, tzinfo=timezone.utc),
        )
        recording = VoiceRecording(
            session=session,
            variant=variant,
            duration_s=60.0,
            uploaded_at=datetime(2026, 10, 15, 8, 55, tzinfo=timezone.utc),
        )
        db.add_all(
            [
                VoiceConsent(
                    senior_id=UUID(senior_id),
                    consent_text_version="1",
                    expires_at=datetime(2027, 4, 15, tzinfo=timezone.utc),
                ),
                session,
                recording,
            ]
        )
        await db.flush()
        db.add_all(
            [
                VoiceFeatures(recording_id=recording.id, pipeline_version="1", features={"correct_words": 14}),
                VoiceScore(session_id=session.id, model_version="1", probability=0.2, task_probabilities={"PFT": 0.2}),
            ]
        )

    return _fill


@pytest.fixture
def make_reminder_with_history(db):
    """Insert a reminder with one missed occurrence and its alert directly in the database.

    Returns a function that counts how many of those rows still exist.
    """

    async def _make(senior_id: str):
        category_id = await db.scalar(select(Category.id).where(Category.code == "MEDICATION"))
        scheduled_at = datetime(2026, 10, 15, 6, 0, tzinfo=timezone.utc)

        reminder = Reminder(
            senior_id=UUID(senior_id),
            category_id=category_id,
            title="Blood pressure pills",
            starts_at_local=datetime(2026, 10, 15, 8, 0),
            rrule="FREQ=DAILY",
        )
        occurrence = Occurrence(
            reminder=reminder,
            original_scheduled_at=scheduled_at,
            scheduled_at=scheduled_at,
            status=OccurrenceStatus.MISSED,
        )
        alert = Alert(senior_id=UUID(senior_id), occurrence=occurrence, type=AlertType.MISSED_TASK)
        db.add_all([reminder, occurrence, alert])
        await db.commit()
        # Plain ids: a rollback in the shared session expires the objects themselves
        reminder_id, occurrence_id, alert_id = reminder.id, occurrence.id, alert.id

        async def count_remaining() -> dict[str, int]:
            return {
                "reminders": await db.scalar(
                    select(func.count()).select_from(Reminder).where(Reminder.id == reminder_id)
                ),
                "occurrences": await db.scalar(
                    select(func.count()).select_from(Occurrence).where(Occurrence.id == occurrence_id)
                ),
                "alerts": await db.scalar(
                    select(func.count()).select_from(Alert).where(Alert.id == alert_id)
                ),
            }

        return count_remaining

    return _make
