"""The final model of 05_models in the voice-worker.

`SessionModel` = `model_v1.1.0.joblib` (mlp|gender|fusion_mstack|text_verbatim+timing_verbatim+egemaps_avg) with
its column list from `results/05_models_info.json`. The worker computes the features in Polish; the model is
used unchanged.
"""
import json
from pathlib import Path

import numpy as np
import pandas as pd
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


ML_DIR = Path(__file__).resolve().parents[2]
MODEL_PATH = ML_DIR / "models" / "model_v1.1.0.joblib"
MODEL_INFO_PATH = ML_DIR / "results" / "05_models_info.json"
TASKS = ("SFT", "PFT", "CTD")
# feature kind -> column prefix in 05_models and the prefix of the per-recording feature names
KIND_COLUMNS = {
    "text_verbatim": ("{task}__verbatim__", "t1_"),   # T1 from the verbatim-prompt ASR
    "timing_verbatim": ("{task}__vb__", "a2_"),       # A2 with the verbatim word count (no fillers)
    "egemaps_avg": ("AVG__", "a1_"),                  # eGeMAPS averaged over the recordings of the session
}


class SessionModel:
    """Probability of MCI / dementia for one session, overall and per task.

    `recordings`: task -> features of that recording (keys t1_*, a2_*, a1_*), only the tasks that were recorded.
    Missing tasks stay empty and are imputed with the TRAIN medians inside the model, as in training.
    """

    def __init__(self, model, info: dict):
        algo, scaling, fusion, sets = info["final_model"].split("|")
        if fusion != "fusion_mstack" or scaling != "gender":
            raise ValueError(f"Unsupported final model {info['final_model']!r}")
        self.model = model
        self.info = info
        self.version = info["model_version"]
        self.kinds = sets.split("+")
        self.columns = sorted({c for k in self.kinds for t in (TASKS if k != "egemaps_avg" else ("all",))
                               for c in info["feature_sets"][f"{t}|{k}"]}) + ["gender"]
        self.threshold_spec85 = info["threshold_spec85_from_train_oof"]
        self.genders = sorted({g for _, _, est in self._base_models() for g in est.best_estimator_["pre"].scalers_})

    @classmethod
    def load(cls, model_path: Path = MODEL_PATH, info_path: Path = MODEL_INFO_PATH) -> "SessionModel":
        info = json.loads(Path(info_path).read_text(encoding="utf-8"))
        return cls(load_model(model_path), info)

    def _base_models(self):
        """(kind, task or None, fitted GridSearchCV) of every base model of the stacking."""
        names = [name for name, _ in self.model.estimators]
        for kind, est in zip(names, self.model.estimators_):
            if hasattr(est, "named_estimators_"):            # VotingClassifier over the 3 tasks
                for task in TASKS:
                    yield kind, task, est.named_estimators_[f"{task}_{kind}"]
            else:                                            # egemaps_avg: one model for the session
                yield kind, None, est

    def _gender(self, sex: str) -> str:
        """FEMALE / MALE (backend) -> the value the model was trained with."""
        match = [g for g in self.genders if g.lower() == str(sex).lower()]
        if not match:
            raise ValueError(f"Sex {sex!r} not in the model {self.genders}")
        return match[0]

    def feature_row(self, recordings: dict[str, dict], sex: str) -> pd.DataFrame:
        unknown = set(recordings) - set(TASKS)
        if unknown or not recordings:
            raise ValueError(f"Expected 1-3 of {TASKS}, got {sorted(recordings)}")
        row = {}
        for kind in self.kinds:
            col_prefix, feat_prefix = KIND_COLUMNS[kind]
            if kind == "egemaps_avg":
                a1 = pd.DataFrame([{k: v for k, v in f.items() if k.startswith(feat_prefix)} for f in recordings.values()])
                row |= {f"{col_prefix}{c}": float(a1[c].mean()) for c in a1.columns}
            else:
                for task, feats in recordings.items():
                    row |= {col_prefix.format(task=task) + k: v for k, v in feats.items() if k.startswith(feat_prefix)}
        X = pd.DataFrame([row]).reindex(columns=self.columns).astype(float)
        X["gender"] = self._gender(sex)
        return X

    def predict(self, recordings: dict[str, dict], sex: str) -> dict:
        """{"probability": session, "task_probabilities": {task: ...} for the recorded tasks}.

        Per task: the final logistic regression of the stacking on that task's base models
        (+ the shared eGeMAPS model) instead of the mean over the 3 tasks.
        """
        X = self.feature_row(recordings, sex)
        probability = float(self.model.predict_proba(X[self.columns])[0, 1])
        base = {(kind, task): float(est.predict_proba(X)[0, 1]) for kind, task, est in self._base_models()}
        task_probabilities = {}
        for task in recordings:
            meta = [[base.get((kind, task), base.get((kind, None))) for kind in self._stack_order()]]
            task_probabilities[task] = float(self.model.final_estimator_.predict_proba(np.array(meta))[0, 1])
        return {"probability": probability, "task_probabilities": task_probabilities}

    def _stack_order(self) -> list[str]:
        return [name for name, _ in self.model.estimators]
