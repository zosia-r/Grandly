"""Model objects of 05_models for the voice-worker."""
from pathlib import Path

import numpy as np
from sklearn.base import BaseEstimator, TransformerMixin
from sklearn.impute import SimpleImputer
from sklearn.preprocessing import RobustScaler


class GroupRobustScaler(TransformerMixin, BaseEstimator):
    """Median imputation + RobustScaler fitted separately for each value of `group_col` (gender), on training rows only."""

    def __init__(self, cols, group_col="gender"):
        self.cols = cols
        self.group_col = group_col

    def fit(self, X, y=None):
        self.imputer_ = SimpleImputer(strategy="median").fit(X[self.cols])
        Z = self.imputer_.transform(X[self.cols])
        g = X[self.group_col].to_numpy()
        self.scalers_ = {v: RobustScaler().fit(Z[g == v]) for v in np.unique(g)}
        return self

    def transform(self, X):
        Z = self.imputer_.transform(X[self.cols])
        g = X[self.group_col].to_numpy()
        unknown = set(np.unique(g)) - set(self.scalers_)
        if unknown:
            raise ValueError(f"No scaler for {self.group_col} = {unknown}")
        out = np.empty_like(Z, dtype=float)
        for v, scaler in self.scalers_.items():
            m = g == v
            if m.any():
                out[m] = scaler.transform(Z[m])
        return out


def load_model(path: Path):
    """Load a joblib model; also files saved from 05_models before this package, where the scaler is
    pickled as `__main__.GroupRobustScaler`. Needs the scikit-learn version of the training run."""
    import __main__
    import joblib

    had = hasattr(__main__, "GroupRobustScaler")
    old = getattr(__main__, "GroupRobustScaler", None)
    __main__.GroupRobustScaler = GroupRobustScaler
    try:
        return joblib.load(path)
    finally:
        if had:
            __main__.GroupRobustScaler = old
        else:
            del __main__.GroupRobustScaler
