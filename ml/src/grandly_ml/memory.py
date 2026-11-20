"""Giving freed memory back to the system, so a model freed after its stage really leaves the RAM."""
import ctypes
import gc


def release() -> None:
    """Garbage collection + glibc malloc_trim (Linux); does nothing more where glibc is not available."""
    gc.collect()
    try:
        ctypes.CDLL("libc.so.6").malloc_trim(0)
    except (OSError, AttributeError):
        pass
