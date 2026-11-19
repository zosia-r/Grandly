import json
from pathlib import Path

import pandas as pd
import pytest

from grandly_ml import config
from grandly_ml.asr import PromptLeakFilter
from grandly_ml.features.polish import FILLERS_PL, PolishRules
from grandly_ml.features.text import common_features, ctd_features, fluency_features, tokens_asr
from grandly_ml.textnorm import normalize_unicode

SEED = Path(__file__).resolve().parents[2] / "backend" / "alembic" / "data" / "8bbd0e34090c_voice_task_variants.json"

# fake Morfeusz: word -> (lemma, class, proper noun); classes as in the current SGJP (particles = "part")
FAKE = {
    "psy": [("pies", "subst", False)], "pies": [("pies", "subst", False)],
    "kot": [("kot", "subst", False)], "kota": [("kot", "subst", False)],
    "koń": [("koń", "subst", False)], "krowa": [("krowa", "subst", False)],
    "świnka": [("świnka", "subst", False)], "świnki": [("świnka", "subst", False)],
    "morska": [("morski", "adj", False)], "morskie": [("morski", "adj", False)],
    "kraków": [("kraków", "subst", True), ("krak", "subst", True)],
    "kasia": [("kasia", "subst", True)],
    "i": [("i", "conj", False)], "się": [("się", "part", False)],
    "nie": [("nie", "conj", False), ("nie", "interj", False), ("on", "ppron3", False), ("nie", "part", False)],
    "no": [("no", "interj", False), ("no", "part", False), ("no", "subst", False)],
    "on": [("on", "ppron3", False)], "jego": [("on", "ppron3", False)],
    "ciastka": [("ciastko", "subst", False)], "ściereczką": [("ściereczka", "subst", False)],
    "wóz": [("wóz", "subst", False)], "strażackim": [("strażacki", "adj", False)],
    "strażacki": [("strażacki", "adj", False)],
    "chce": [("chcieć", "fin", False)], "chcieć": [("chcieć", "inf", False)],
    "nad": [("nad", "prep", False)], "odrą": [("odra", "subst", True)],
    "a": [("a", "conj", False), ("a", "subst", False)], "to": [("to", "subst", False), ("to", "pred", False)],
    "koło": [("koło", "prep", False), ("koło", "subst", False)],
}


def fake_readings(word):
    return tuple(FAKE.get(word, [(word, "ign", False)]))


def toks(words, starts=None):
    starts = starts or [float(i) for i in range(len(words))]
    return [{"w": w, "start": s} for w, s in zip(words, starts)]


def test_normalize_unicode():
    assert normalize_unicode("„Kraków” – Bielsko-Biała… ok_ok") == "kraków bielskobiała okok"
    words = pd.DataFrame({"word": ["„Pies”,", "Kraków."], "start_s": [0.5, 1.0]})
    assert [t["w"] for t in tokens_asr(words)] == ["pies", "kraków"]


def test_polish_fillers():
    for w in ["y", "yyy", "eee", "mmm", "hmm", "yhm", "mhm", "aaa", "eh", "um"]:
        assert w in FILLERS_PL, w
    for w in ["a", "i", "o", "no", "ma", "mama", "ehe", "pies"]:
        assert w not in FILLERS_PL, w
    assert common_features(toks(["yyy", "kot", "eee", "pies"]), with_fillers=True) == \
        {"t1_n_words": 2, "t1_n_fillers": 2, "t1_filler_rate": 0.5}


def test_sft_lemmas_phrases_repetitions():
    rules = PolishRules(lexicon=["pies", "kot", "świnka morska", "kraków"], readings=fake_readings)
    words = ["yyy", "psy", "kot", "kota", "świnki", "morskie", "i", "kraków", "xyz"]
    feats, items = fluency_features(toks(words), "SFT", rules)
    assert [t["w"] for t in items] == ["psy", "kot", "świnki_morskie", "kraków"]
    assert feats["t1_n_correct"] == 4
    assert feats["t1_n_repetitions"] == 1      # kota = kot
    assert feats["t1_n_other_words"] == 1      # xyz ("i" is a function word, "yyy" a filler)
    assert rules.category_key("psy") == "pies"
    assert rules.category_key("świnki_morskie") == "świnka morska"


def test_sft_phrase_with_preposition():
    rules = PolishRules(lexicon=["frankfurt nad odrą", "pies"], readings=fake_readings)
    feats, items = fluency_features(toks(["frankfurt", "nad", "odrą", "a", "nad", "pies"]), "SFT", rules)
    assert [t["w"] for t in items] == ["frankfurt_nad_odrą", "pies"]
    assert feats["t1_n_other_words"] == 0     # "a", "nad" are function words


def test_function_words():
    rules = PolishRules(readings=fake_readings)
    for w in ["a", "i", "w", "z", "to", "nie", "się", "no", "nad"]:
        assert w in rules.stopwords, w
    for w in ["koło", "pies", "świnki_morskie"]:   # koło is also a noun
        assert w not in rules.stopwords, w


def test_pft_letter_no_names_no_unknown():
    rules = PolishRules(letter="k", readings=fake_readings)
    words = ["kot", "kota", "koń", "kasia", "kraków", "krowa", "i", "kxz", "pies"]
    feats, items = fluency_features(toks(words), "PFT", rules)
    assert [t["w"] for t in items] == ["kot", "koń", "krowa"]
    assert feats["t1_n_repetitions"] == 1      # kota = kot
    assert feats["t1_n_other_words"] == 4      # kasia, kraków (names), kxz (unknown), pies (other letter)
    assert rules.letter_key("kota") == "kot"


def test_ctd_units_with_phrases_and_pronouns():
    units = {"ciastko": ["ciastko"], "ściereczka": ["ściereczka"], "wóz": ["wóz strażacki"], "odmowa": ["nie chcieć"]}
    rules = PolishRules(info_units=units, readings=fake_readings)
    ws = ["yyy", "chłopiec", "bierze", "ciastka", "nie", "chce", "wóz", "strażackim"]
    f = ctd_features(toks(ws), "On nie chce. Jego ciastka.", duration_s=60.0, rules=rules)
    assert rules.info_units([w for w in ws if w not in FILLERS_PL]) == {"ciastko", "odmowa", "wóz"}
    assert f["t1_n_info_units"] == 3
    assert f["t1_info_units_per_min"] == pytest.approx(3.0)
    assert f["t1_pronoun_ratio"] == pytest.approx(2 / 5)   # on, jego; "nie" is not only a pronoun


def test_rules_for_every_seeded_variant():
    rows = json.loads(SEED.read_text(encoding="utf-8"))
    assert len(rows) == 15
    for row in rows:
        rules = PolishRules.for_variant(row["task"], row["params"], readings=fake_readings)
        if row["task"] == "SFT":
            assert rules.lexicon.max_words >= 2
            first = row["params"]["lexicon"][0]
            assert rules.in_category("_".join(normalize_unicode(first).split()))
        elif row["task"] == "PFT":
            assert rules.letter == row["params"]["letter"]
        else:
            unit, values = next(iter(row["params"]["info_units"].items()))
            assert unit in rules.info_units(normalize_unicode(values[0]).split())
    with pytest.raises(ValueError):
        PolishRules.for_variant("XYZ", {})


def test_polish_leak_filter():
    leak = PromptLeakFilter(config.VERBATIM_PROMPT, FILLERS_PL, config.LEAK_MIN_TRIGRAMS)
    words = pd.DataFrame({"word": ["Kot,", "no", "dobrze,", "więc,", "yyy,", "ja", "ja", "chyba", "pies."]})
    kept, n_runs = leak.clean_words(words)
    assert n_runs == 1
    assert kept["word"].tolist() == ["Kot,", "pies."]
    kept, n_runs = leak.clean_words(pd.DataFrame({"word": ["to", "jest", "kot"]}))
    assert n_runs == 0 and len(kept) == 3


def test_polish_prompt_has_no_task_words():
    rows = json.loads(SEED.read_text(encoding="utf-8"))
    letters = {r["params"]["letter"] for r in rows if r["task"] == "PFT"}
    content = [w for w in normalize_unicode(config.VERBATIM_PROMPT).split() if w not in FILLERS_PL]
    assert not [w for w in content if w[0] in letters]


def test_real_morfeusz():
    pytest.importorskip("morfeusz2")
    rows = {r["code"]: r["params"] for r in json.loads(SEED.read_text(encoding="utf-8"))}
    sft = PolishRules.for_variant("SFT", rows["SFT_ANIMALS"])
    assert "pies" in sft.forms("psy")
    assert sft.in_category("psy") and sft.in_category("koty")
    assert sft.category_key("psy") == sft.category_key("pies")
    for w in ["i", "się", "nie", "to", "już", "tylko", "no"]:
        assert w in sft.stopwords, w
    for w in ["pies", "koło", "lub", "kot"]:          # koło: also a noun, lub: also a verb (lubić)
        assert w not in sft.stopwords, w
    pft = PolishRules.for_variant("PFT", rows["PFT_K"])
    assert pft.is_letter_word("kot") and pft.is_letter_word("kotami")
    assert not pft.is_letter_word("kraków")          # place
    assert not pft.is_letter_word("kxzqw")           # not a word
    assert pft.letter_key("kotami") == pft.letter_key("kot")
    ctd = PolishRules.for_variant("CTD", rows["CTD_COOKIE_THEFT"])
    assert {"ciastko", "ściereczka", "przelewanie"} <= ctd.info_units("woda się przelewa wyciera ściereczką ciastka".split())
    assert "jego" in ctd.pronouns and "nie" not in ctd.pronouns
