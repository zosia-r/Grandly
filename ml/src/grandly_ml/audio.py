"""Audio standardisation, Silero VAD and SNR (01_preprocessing)."""
from functools import lru_cache
from pathlib import Path

import numpy as np
import soundfile as sf

from .config import LUFS_TOLERANCE, TARGET_LUFS, TARGET_SR


@lru_cache(maxsize=None)
def _loudness_meter(sr: int):
    import pyloudnorm as pyln
    return pyln.Meter(sr)


def load_standardized(path, target_sr: int = TARGET_SR, target_lufs: float = TARGET_LUFS,
                      lufs_tolerance: float = LUFS_TOLERANCE) -> tuple[np.ndarray, dict]:
    """Mono, `target_sr`, loudness normalised to `target_lufs` when it differs by more than `lufs_tolerance`.

    `info["standardized"]` is True when the signal was changed – save it then with `save_standardized`.
    """
    import pyloudnorm as pyln
    from scipy.signal import resample_poly

    y, sr = sf.read(path, dtype="float32", always_2d=True)
    info = {
        "orig_sr": sr,
        "orig_channels": y.shape[1],
        "clipping_ratio": float(np.mean(np.abs(y) >= 0.999)),
    }
    y = y.mean(axis=1)
    if sr != target_sr:
        g = np.gcd(sr, target_sr)
        y = resample_poly(y, target_sr // g, sr // g).astype(np.float32)

    duration_s = len(y) / target_sr
    lufs = _loudness_meter(target_sr).integrated_loudness(y) if duration_s >= 0.4 else float("-inf")
    info["duration_s"] = duration_s
    info["lufs"] = lufs

    changed = sr != target_sr or info["orig_channels"] != 1
    if np.isfinite(lufs) and abs(lufs - target_lufs) > lufs_tolerance:
        y = pyln.normalize.loudness(y, lufs, target_lufs)
        peak = np.max(np.abs(y))
        if peak > 0.999:
            y = y * (0.999 / peak)
        changed = True
    info["standardized"] = changed
    return y.astype(np.float32), info


def save_standardized(path: Path, y: np.ndarray, sr: int = TARGET_SR) -> None:
    """16-bit PCM WAV – openSMILE and WhisperX read the standardised audio from this file."""
    sf.write(path, y, sr, subtype="PCM_16")


@lru_cache(maxsize=None)
def load_vad():
    from silero_vad import load_silero_vad
    return load_silero_vad(onnx=True)


def run_vad(y: np.ndarray, sr: int = TARGET_SR, model=None) -> list[tuple[int, int]]:
    """Speech segments as (start, end) sample indices."""
    import torch
    from silero_vad import get_speech_timestamps

    ts = get_speech_timestamps(torch.from_numpy(y), model if model is not None else load_vad(), sampling_rate=sr)
    return [(t["start"], t["end"]) for t in ts]


def speech_mask(n: int, segments: list[tuple[int, int]]) -> np.ndarray:
    mask = np.zeros(n, dtype=bool)
    for start, end in segments:
        mask[start:end] = True
    return mask


def snr_process2(y: np.ndarray, mask: np.ndarray) -> float:
    """Replicates PROCESS2_gen_audio_info.py (normalise_sig + make_2_list_same_len + torchmetrics SNR)."""
    y = 0.99 * y / np.max(np.abs(y))
    speech, pause = y[mask].astype(np.float64), y[~mask].astype(np.float64)
    if len(speech) == 0 or len(pause) == 0:
        return float("nan")
    if len(pause) > len(speech):
        speech = np.concatenate([speech, np.full(len(pause) - len(speech), speech.mean())])
    else:
        pause = np.concatenate([pause, np.full(len(speech) - len(pause), pause.mean())])
    noise = np.sum((pause - speech) ** 2)
    return float(10 * np.log10(np.sum(pause ** 2) / noise)) if noise > 0 else float("nan")


def snr_standard(y: np.ndarray, mask: np.ndarray) -> float:
    speech, pause = y[mask], y[~mask]
    if len(speech) == 0 or len(pause) == 0:
        return float("nan")
    p_speech, p_pause = np.mean(speech ** 2), np.mean(pause ** 2)
    return float(10 * np.log10(p_speech / p_pause)) if p_pause > 0 else float("inf")


def vad_summary(y: np.ndarray, segments: list[tuple[int, int]], sr: int = TARGET_SR) -> dict:
    """Speech / pause time, leading and trailing silence and both SNRs of one recording."""
    mask = speech_mask(len(y), segments)
    return {
        "n_speech_segments": len(segments),
        "speech_s": mask.sum() / sr,
        "pause_s": (~mask).sum() / sr,
        "leading_silence_s": segments[0][0] / sr if segments else np.nan,
        "trailing_silence_s": (len(y) - segments[-1][1]) / sr if segments else np.nan,
        "snr_process2_db": snr_process2(y, mask),
        "snr_std_db": snr_standard(y, mask),
    }


def segments_seconds(segments: list[tuple[int, int]], sr: int = TARGET_SR) -> list[dict]:
    """VAD segments in seconds – the rows of vad_segments.parquet and the input of `timing_features`."""
    return [{"segment_idx": i, "start_s": start / sr, "end_s": end / sr} for i, (start, end) in enumerate(segments)]
