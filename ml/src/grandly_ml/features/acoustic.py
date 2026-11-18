"""A1 – eGeMAPS functionals (openSMILE) and A2 – timing from the VAD segments (04_features)."""
import numpy as np
import pandas as pd

from ..config import LONG_PAUSE_S, PAUSE_MIN_S

A1_PREFIX = "a1_"


def egemaps_extractor(**kwargs):
    """openSMILE eGeMAPSv02 functionals (88 features); kwargs e.g. multiprocessing=True, num_workers=None."""
    import opensmile
    return opensmile.Smile(
        feature_set=opensmile.FeatureSet.eGeMAPSv02,
        feature_level=opensmile.FeatureLevel.Functionals,
        **kwargs,
    )


def egemaps_file(smile, path) -> dict:
    """A1 of one standardised file (saved with `audio.save_standardized`, as in training)."""
    row = smile.process_file(str(path)).iloc[0]
    return {f"{A1_PREFIX}{c}": float(v) for c, v in row.items()}


def timing_features(segs: pd.DataFrame | None, n_words: int,
                    pause_min_s: float = PAUSE_MIN_S, long_pause_s: float = LONG_PAUSE_S) -> dict:
    """A2 from the VAD segments (columns start_s, end_s, sorted) and the number of words without fillers."""
    if segs is None or len(segs) == 0:
        return {"a2_speech_s": 0.0}
    starts, ends = segs["start_s"].to_numpy(), segs["end_s"].to_numpy()
    gaps = starts[1:] - ends[:-1]
    pauses = gaps[gaps >= pause_min_s]
    window = ends[-1] - starts[0]
    speech = float((ends - starts).sum())
    return {
        "a2_speech_onset_s": float(starts[0]),
        "a2_speech_s": speech,
        "a2_silence_ratio": 1 - speech / window if window > 0 else np.nan,
        "a2_n_pauses": len(pauses),
        "a2_pauses_per_min": len(pauses) / (window / 60) if window > 0 else np.nan,
        "a2_pause_mean_s": float(pauses.mean()) if len(pauses) else 0.0,
        "a2_pause_median_s": float(np.median(pauses)) if len(pauses) else 0.0,
        "a2_n_long_pauses": int((pauses > long_pause_s).sum()),
        "a2_speech_rate_wpm": n_words / (window / 60) if window > 0 else np.nan,
        "a2_articulation_rate_wps": n_words / speech if speech > 0 else np.nan,
    }
