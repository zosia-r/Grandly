import json
import math

import numpy as np
import pandas as pd
import pytest
from sklearn.ensemble import StackingClassifier, VotingClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.model_selection import GridSearchCV, StratifiedKFold
from sklearn.pipeline import Pipeline

from grandly_ml.features.acoustic import timing_features
from grandly_ml.features.polish import PolishRules
from grandly_ml.features.text import common_features, ctd_features, fluency_features, sequence_features
from grandly_ml.model import MODEL_INFO_PATH, TASKS, GroupRobustScaler, SessionModel

KINDS = ["text_verbatim", "timing_verbatim", "egemaps_avg"]
FEATURE_SETS = {
    **{f"{t}|text_verbatim": [f"{t}__verbatim__t1_n_correct"] for t in TASKS},
    **{f"{t}|timing_verbatim": [f"{t}__vb__a2_n_pauses"] for t in TASKS},
    "all|egemaps_avg": ["AVG__a1_loudness"],
}
INFO = {"final_model": "mlp|gender|fusion_mstack|" + "+".join(KINDS), "model_version": "1.1.0",
        "feature_sets": FEATURE_SETS, "threshold_spec85_from_train_oof": 0.5}


def base(cols):
    pipe = Pipeline([("pre", GroupRobustScaler(cols)), ("clf", LogisticRegression())])
    return GridSearchCV(pipe, {"clf__C": [1.0]}, cv=StratifiedKFold(3, shuffle=True, random_state=0), scoring="roc_auc")


@pytest.fixture(scope="module")
def session_model():
    rng = np.random.default_rng(0)
    n = 120
    y = rng.integers(0, 2, n)
    X = pd.DataFrame({c: rng.normal(size=n) + y * (i + 1) * 0.5
                      for i, c in enumerate(sorted(c for cols in FEATURE_SETS.values() for c in cols))})
    X["gender"] = np.where(rng.random(n) < 0.5, "female", "male")
    estimators = []
    for kind in KINDS:
        if kind == "egemaps_avg":
            estimators.append((kind, base(FEATURE_SETS["all|egemaps_avg"])))
        else:
            estimators.append((kind, VotingClassifier(
                [(f"{t}_{kind}", base(FEATURE_SETS[f"{t}|{kind}"])) for t in TASKS], voting="soft")))
    model = StackingClassifier(estimators, final_estimator=LogisticRegression(), stack_method="predict_proba",
                               cv=StratifiedKFold(3, shuffle=True, random_state=0)).fit(X, y)
    return SessionModel(model, INFO)


def recording(t1=3.0, a2=2.0, a1=0.1):
    return {"t1_n_correct": t1, "a2_n_pauses": a2, "a1_loudness": a1, "t1_other": 99.0}


def test_columns_and_genders(session_model):
    assert session_model.columns[-1] == "gender"
    assert len(session_model.columns) == 3 + 3 + 1 + 1
    assert session_model.genders == ["female", "male"]


def test_feature_row(session_model):
    X = session_model.feature_row({"SFT": recording(a1=0.1), "CTD": recording(t1=5.0, a1=0.3)}, "FEMALE")
    assert X.loc[0, "SFT__verbatim__t1_n_correct"] == 3.0
    assert X.loc[0, "CTD__verbatim__t1_n_correct"] == 5.0
    assert math.isnan(X.loc[0, "PFT__verbatim__t1_n_correct"])     # not recorded -> imputed in the model
    assert X.loc[0, "AVG__a1_loudness"] == pytest.approx(0.2)      # mean of the recorded tasks
    assert X.loc[0, "gender"] == "female"
    assert "SFT__verbatim__t1_other" not in X.columns                # only the model's columns


def test_probability_matches_stacking_decomposition(session_model):
    recs = {t: recording() for t in TASKS}
    out = session_model.predict(recs, "MALE")
    X = session_model.feature_row(recs, "MALE")
    base_p = {(k, t): p for k, t, p in ((k, t, est.predict_proba(X)[0, 1]) for k, t, est in session_model._base_models())}
    meta = [np.mean([base_p[("text_verbatim", t)] for t in TASKS]),
            np.mean([base_p[("timing_verbatim", t)] for t in TASKS]),
            base_p[("egemaps_avg", None)]]
    manual = session_model.model.final_estimator_.predict_proba([meta])[0, 1]
    assert out["probability"] == pytest.approx(manual)              # soft voting + LR on the positive class
    assert set(out["task_probabilities"]) == set(TASKS)
    assert all(0 < p < 1 for p in out["task_probabilities"].values())


def test_partial_session_and_errors(session_model):
    out = session_model.predict({"PFT": recording()}, "female")
    assert set(out["task_probabilities"]) == {"PFT"} and 0 < out["probability"] < 1
    with pytest.raises(ValueError):
        session_model.predict({"PFT": recording()}, None)
    with pytest.raises(ValueError):
        session_model.predict({}, "female")
    with pytest.raises(ValueError):
        session_model.predict({"XYZ": recording()}, "female")


def test_every_column_of_the_real_model_is_computed_in_polish():
    info = json.loads(MODEL_INFO_PATH.read_text(encoding="utf-8"))
    fake = lambda w: ((w, "subst", False),)
    tokens = [{"w": w, "start": s} for w, s in [("yyy", 0.5), ("kot", 1.0), ("pies", 20.0), ("koń", 50.0)]]
    sft = PolishRules(lexicon=["kot", "pies", "koń"], readings=fake)
    fluency = (common_features(tokens, with_fillers=True) | fluency_features(tokens, "SFT", sft)[0]
               | sequence_features(["kot", "pies"], [0.5], "SFT", 0.4))
    ctd = (common_features(tokens, with_fillers=True)
           | ctd_features(tokens, "kot pies", 30.0, PolishRules(info_units={"kot": ["kot"]}, readings=fake))
           | {"t1_informativeness": 0.5})
    timing = timing_features(pd.DataFrame({"start_s": [0.5, 3.0], "end_s": [2.0, 4.0]}), n_words=3)
    for task in TASKS:
        produced = ctd if task == "CTD" else fluency
        needed = {c.split("__")[-1] for c in info["feature_sets"][f"{task}|text_verbatim"]}
        assert needed <= set(produced), (task, needed - set(produced))
        needed = {c.split("__")[-1] for c in info["feature_sets"][f"{task}|timing_verbatim"]}
        assert needed <= set(timing), (task, needed - set(timing))
    assert all(c.startswith("AVG__a1_") for c in info["feature_sets"]["all|egemaps_avg"])
    assert len(info["feature_sets"]["all|egemaps_avg"]) == 88


def test_real_model_file():
    from grandly_ml.model import MODEL_PATH
    if not MODEL_PATH.exists():
        pytest.skip("models/model_v1.1.0.joblib missing")
    sm = SessionModel.load()
    assert sm.version == "1.1.0" and sm.kinds == KINDS
    assert len(sm.columns) == 158 and sm.genders == ["female", "male"]
    out = sm.predict({"SFT": {}, "PFT": {}, "CTD": {}}, "FEMALE")   # no features -> TRAIN medians
    assert 0 < out["probability"] < 1 and set(out["task_probabilities"]) == set(TASKS)
