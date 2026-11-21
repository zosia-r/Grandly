"""What the worker runs on, and the Whisper precision that fits it.

Deployments are automatic, so the worker decides by itself instead of a setting made on the server, and logs
what it found: the memory and swap of the machine, the container's memory limit, the free disk of the models
volume.
"""

import logging
import os
import shutil
from pathlib import Path

logger = logging.getLogger("voice_worker")

COMPUTE_TYPE_ENV = "VOICE_ASR_COMPUTE_TYPE"
# int16 peaks at ~6.2 GB while Whisper loads, int8 at ~3.9 GB (grandly_ml/config.py): the container needs
# that much, the machine ~1 GB more for the database, the API and the system. An 8 GB VM reports ~7.7 GB
INT16_MIN_MEMORY_GB = 7.0
INT16_MIN_CONTAINER_GB = 6.5

MODELS_DIR = Path(os.environ.get("HF_HOME", "/cache/models/hf")).parent


def _meminfo_gb() -> dict[str, float]:
    """MemTotal, MemAvailable, SwapTotal of the machine (a container sees the host's /proc/meminfo)."""
    values = {}
    with open("/proc/meminfo") as meminfo:
        for line in meminfo:
            name, rest = line.split(":", 1)
            if name in ("MemTotal", "MemAvailable", "SwapTotal"):
                values[name] = int(rest.split()[0]) / 1024**2
    return values


def _container_limit_gb() -> float | None:
    """The container's memory limit (cgroup v2), None when there is none."""
    try:
        value = Path("/sys/fs/cgroup/memory.max").read_text().strip()
    except OSError:
        return None
    return None if value == "max" else int(value) / 1024**3


def free_disk_gb(path: Path = MODELS_DIR) -> float:
    path.mkdir(parents=True, exist_ok=True)
    return shutil.disk_usage(path).free / 1024**3


def log_machine() -> None:
    memory = _meminfo_gb()
    limit = _container_limit_gb()
    logger.info(
        "Machine: %d CPU, memory %.1f GB (%.1f GB available), swap %.1f GB, container limit %s, "
        "free disk %.1f GB",
        os.cpu_count() or 0,
        memory["MemTotal"],
        memory["MemAvailable"],
        memory["SwapTotal"],
        f"{limit:.1f} GB" if limit else "none",
        free_disk_gb(),
    )


def resolve_compute_type() -> str:
    """VOICE_ASR_COMPUTE_TYPE as set, or for `auto` (or unset): int16 when the machine has the memory for it,
    otherwise int8. Sets the variable, which grandly_ml reads."""
    value = os.environ.get(COMPUTE_TYPE_ENV, "auto").strip().lower()
    if value == "auto":
        memory = _meminfo_gb()["MemTotal"]
        limit = _container_limit_gb()
        fits = memory >= INT16_MIN_MEMORY_GB and (limit is None or limit >= INT16_MIN_CONTAINER_GB)
        value = "int16" if fits else "int8"
        logger.info(
            "Whisper precision %s (auto; int16 needs a machine of %.0f GB and a container limit of %.1f GB)",
            value,
            INT16_MIN_MEMORY_GB,
            INT16_MIN_CONTAINER_GB,
        )
    os.environ[COMPUTE_TYPE_ENV] = value
    return value
