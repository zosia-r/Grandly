"""The voice-worker's tests run without the container: the code paths of the Dockerfile (PYTHONPATH) and
the settings the backend code needs when it is imported. No database is used, the tests replace its calls.
"""

import os
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
for path in (REPO / "voice-worker", REPO / "backend", REPO / "ml" / "src"):
    sys.path.insert(0, str(path))

# Required by app.core.config; nothing connects (app.db.session only creates the engine)
for name, value in {
    "POSTGRES_USER": "test",
    "POSTGRES_PASSWORD": "test",
    "POSTGRES_HOST": "localhost",
    "POSTGRES_PORT": "5432",
    "POSTGRES_DB": "test",
    "FIREBASE_CREDENTIALS_PATH": "/dev/null",
    "VOICE_STORAGE_BACKEND": "local",
}.items():
    os.environ.setdefault(name, value)
