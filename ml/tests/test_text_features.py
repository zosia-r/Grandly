import math

import numpy as np
import pandas as pd
import pytest

from grandly_ml.config import FILLERS_EN
from grandly_ml.features.text import (cluster_features, common_features, consecutive_similarities, ctd_features,
                                      fluency_features, mattr, merge_compounds, phonemic_link, sequence_features,
                                      text_embedding, tokens_asr, tokens_manual, WORD_RE)
from grandly_ml.textnorm import norm_word, normalize


class FakeRules:
    """Stand-in for EnglishRules without NLTK data."""
    fillers = FILLERS_EN
    word_re = WORD_RE
    stopwords = {"the", "and", "a"}
    pronouns = frozenset({"he", "she", "it"})
    animals = {"dog", "cat", "cow", "guinea_pig"}

    def in_category(self, w):
        return w in self.animals or w.rstrip("s") in self.animals

    def category_key(self, w):
        return w.rstrip("s")

    def is_letter_word(self, w):
        return w.startswith("p") and len(w) > 1

    def letter_key(self, w):
        return w[:4]

    def merge(self, tokens):
        return merge_compounds(tokens, self.in_category)

    def info_units(self, ws):
        return {u for u, keys in {"boy": {"boy"}, "jar": {"jar"}}.items() if keys & set(ws)}


def toks(words, starts=None):
    starts = starts or [np.nan] * len(words)
    return [{"w": w, "start": s} for w, s in zip(words, starts)]


def test_normalize_and_norm_word():
    assert normalize("  Hello,   World! It's ") == "hello world its"
    assert norm_word(" Dog. ") == "dog"


def test_tokens():
    assert tokens_manual(None) == []
    assert [t["w"] for t in tokens_manual("a dog")] == ["a", "dog"]
    words = pd.DataFrame({"word": ["Guinea-pig,", "Cat."], "start_s": [1.0, 2.0]})
    assert tokens_asr(words) == [{"w": "guineapig", "start": 1.0}, {"w": "cat", "start": 2.0}]
    assert tokens_asr(None) == []


def test_common_features():
    t = toks(["um", "dog", "uh", "cat"])
    assert common_features(t, with_fillers=False) == {"t1_n_words": 2}
    assert common_features(t, with_fillers=True) == {"t1_n_words": 2, "t1_n_fillers": 2, "t1_filler_rate": 0.5}


def test_merge_compounds():
    out = merge_compounds(toks(["guinea", "pig", "dog"], [1.0, 1.5, 2.0]), FakeRules().in_category)
    assert [t["w"] for t in out] == ["guinea_pig", "dog"]
    assert out[0]["start"] == 1.0


def test_fluency_sft_counts_and_timing():
    words = ["um", "dog", "dogs", "the", "car", "cat", "cow"]
    starts = [0.5, 1.0, 5.0, 6.0, 7.0, 20.0, 50.0]
    feats, items = fluency_features(toks(words, starts), "SFT", FakeRules())
    assert [t["w"] for t in items] == ["dog", "cat", "cow"]
    assert feats["t1_n_correct"] == 3
    assert feats["t1_n_repetitions"] == 1      # dogs = dog
    assert feats["t1_n_other_words"] == 1      # car
    assert [feats[f"t1_correct_{b}"] for b in ["0_15", "15_30", "30_45", "45_end"]] == [1, 1, 0, 1]
    assert feats["t1_time_to_first_correct_s"] == 1.0
    assert feats["t1_mean_correct_interval_s"] == pytest.approx(24.5)


def test_fluency_pft_manual_has_no_timing():
    feats, items = fluency_features(toks(["pen", "pencil", "dog", "pen"]), "PFT", FakeRules())
    assert feats == {"t1_n_correct": 2, "t1_n_repetitions": 1, "t1_n_other_words": 1}
    assert [t["w"] for t in items] == ["pen", "pencil"]


def test_phonemic_link():
    assert phonemic_link("pan", "pat")         # same first two letters
    assert phonemic_link("ring", "king")       # rhyme, short words: last 2
    assert phonemic_link("station", "nation")  # rhyme: last 3
    assert not phonemic_link("dog", "cat")


def test_cluster_and_sequence_features():
    empty = cluster_features(0, [])
    assert empty["t1_n_switches"] == 0 and math.isnan(empty["t1_mean_cluster_size"])
    assert cluster_features(4, [True, False, True]) == {"t1_n_switches": 1, "t1_mean_cluster_size": 2.0}
    sft = sequence_features(["a", "b", "c"], [0.9, 0.1], "SFT", sem_threshold=0.5)
    assert sft["t1_n_switches"] == 1 and sft["t1_mean_consecutive_similarity"] == pytest.approx(0.5)
    pft = sequence_features(["pan", "pat", "dog"], [0.2, 0.2], "PFT", sem_threshold=0.0)
    assert pft["t1_n_switches"] == 1
    assert math.isnan(sequence_features(["a"], [], "SFT", 0.5)["t1_mean_consecutive_similarity"])


def test_consecutive_similarities():
    emb = {"a": np.array([1.0, 0.0]), "b": np.array([0.0, 1.0]), "c": np.array([1.0, 0.0])}
    assert consecutive_similarities(["a", "b", "c", "a"], emb) == [0.0, 0.0, 1.0]


def test_mattr():
    assert math.isnan(mattr([]))
    assert mattr(["a", "b", "a"]) == pytest.approx(2 / 3)
    assert mattr(["a", "b", "a", "b"], window=2) == 1.0


def test_ctd_features():
    tokens = toks(["um", "the", "boy", "took", "a", "jar"])
    f = ctd_features(tokens, "Um, he's taking the jar. It falls.", duration_s=30.0, rules=FakeRules())
    assert f["t1_n_info_units"] == 2
    assert f["t1_info_units_per_word"] == pytest.approx(2 / 5)
    assert f["t1_info_units_per_min"] == pytest.approx(4.0)
    assert f["t1_pronoun_ratio"] == pytest.approx(2 / 6)   # he, it of: he taking the jar it falls


def test_text_embedding():
    embed = lambda texts: np.array([[len(t.split()), 1.0] for t in texts])
    assert text_embedding([], embed) is None
    v = text_embedding(["w"] * 3, embed, chunk=2)   # chunks of 2 and 1 words -> mean [1.5, 1]
    assert np.linalg.norm(v) == pytest.approx(1.0)
    assert v[0] / v[1] == pytest.approx(1.5)
