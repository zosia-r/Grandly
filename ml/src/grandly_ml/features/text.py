"""T1 – text features from transcripts (04_features).

Language- and task-specific parts (category, letter, stopwords, lemmatiser, CTD info units, pronouns)
live in a rules object: `PolishRules` (features/polish.py, the worker default) or `EnglishRules`
(PROCESS-2 training setting).
"""
import re

import numpy as np

from ..config import (EMBED_CHUNK_WORDS, FILLERS_EN, MATTR_WINDOW, NLTK_PACKAGES, PFT_LETTER,
                      SFT_CATEGORY_SYNSET, TIME_BIN_NAMES, TIME_BINS_S)
from ..textnorm import norm_word, norm_word_unicode
from .polish import FILLERS_PL

WORD_RE = re.compile(r"[A-Za-z]+(?:'[A-Za-z]+)?")

# ---------- CTD (Cookie Theft) ----------
CTD_INFO_UNITS = {
    # subjects
    "boy": {"boy", "son", "lad", "brother"},
    "girl": {"girl", "daughter", "sister"},
    "woman": {"woman", "mother", "mum", "mom", "mummy", "lady", "wife"},
    # places
    "kitchen": {"kitchen"},
    "exterior": {"garden", "outside", "yard", "lawn", "path", "tree", "bush", "shrub"},
    # objects
    "cookie": {"cookie", "cooky", "biscuit"},
    "jar": {"jar", "tin"},
    "stool": {"stool"},
    "sink": {"sink"},
    "tap": {"tap", "faucet"},
    "dishes": {"dish", "plate", "cup", "saucer", "crockery"},
    "cloth": {"cloth", "towel", "dishcloth", "teatowel"},
    "water": {"water"},
    "window": {"window"},
    "cupboard": {"cupboard", "cabinet"},
    "curtains": {"curtain"},
    "floor": {"floor", "puddle"},
    # actions
    "taking": {"steal", "take", "grab", "pinch", "nick"},
    "falling": {"fall", "fell", "fallen", "topple", "tip", "tilt", "wobble", "overbalance"},
    "washing": {"wash", "dry", "wipe"},
    "overflowing": {"overflow", "spill", "flood", "splash"},
    "reaching": {"reach", "ask", "shush", "hush"},
}

CTD_REFERENCE = (
    "A mother is standing in the kitchen drying a plate with a cloth while the water overflows "
    "from the sink and spills onto the floor. Behind her a boy is standing on a stool that is tipping over. "
    "He is taking cookies from a jar in the cupboard and handing one to his sister, a girl who is reaching up "
    "for it and putting her finger to her lips. Through the open window with curtains you can see the garden "
    "and a path. There are cups and dishes on the counter."
)

# personal, possessive, reflexive and wh-pronouns (same list as 04b_pronoun_diagnostics)
PRONOUNS = frozenset({
    "i", "me", "my", "mine", "myself", "you", "your", "yours", "yourself", "yourselves",
    "he", "him", "his", "himself", "she", "her", "hers", "herself", "it", "its", "itself",
    "we", "us", "our", "ours", "ourselves", "they", "them", "their", "theirs", "themselves",
    "who", "whom", "whose", "what",
})


def ensure_nltk_data(packages=NLTK_PACKAGES) -> None:
    import nltk
    for pkg in packages:
        nltk.download(pkg, quiet=True)


class EnglishRules:
    """Task rules of PROCESS-2: WordNet category (SFT), letter (PFT), Cookie Theft info units (CTD)."""

    word_re = WORD_RE
    norm_word = staticmethod(norm_word)

    def __init__(self, category_synset: str = SFT_CATEGORY_SYNSET, letter: str = PFT_LETTER,
                 info_units: dict[str, set[str]] = CTD_INFO_UNITS, fillers: frozenset[str] = FILLERS_EN,
                 pronouns: frozenset[str] = PRONOUNS):
        from nltk.corpus import stopwords, wordnet as wn, words as nltk_words
        from nltk.stem import SnowballStemmer, WordNetLemmatizer

        self.wn = wn
        self.category = wn.synset(category_synset)
        self.letter = letter
        self.info_units_map = info_units
        self.fillers = frozenset(fillers)
        self.pronouns = frozenset(pronouns)
        self.stopwords = set(stopwords.words("english"))
        self.dictionary = {w.lower() for w in nltk_words.words()}
        self.stemmer = SnowballStemmer("english")
        self.lemmatizer = WordNetLemmatizer()
        self._category_cache: dict[str, bool] = {}
        self._letter_cache: dict[str, bool] = {}

    def in_category(self, word: str) -> bool:
        if word not in self._category_cache:
            self._category_cache[word] = self._in_category(word)
        return self._category_cache[word]

    def _in_category(self, word: str) -> bool:
        if word in self.stopwords:
            return False
        hyper = lambda s: s.hypernyms() + s.instance_hypernyms()
        return any(s == self.category or self.category in s.closure(hyper)
                   for s in self.wn.synsets(word, pos=self.wn.NOUN))

    def is_letter_word(self, word: str) -> bool:
        if word not in self._letter_cache:
            self._letter_cache[word] = (word.startswith(self.letter) and len(word) > 1 and word not in self.stopwords
                                        and (bool(self.wn.synsets(word)) or word in self.dictionary))
        return self._letter_cache[word]

    def category_key(self, word: str) -> str:
        """Same item for repetitions in SFT (dogs = dog)."""
        return self.lemmatizer.lemmatize(word, "n")

    def merge(self, tokens: list[dict]) -> list[dict]:
        return merge_compounds(tokens, self.in_category)

    def letter_key(self, word: str) -> str:
        """Same item for repetitions in PFT (paint = painting)."""
        return self.stemmer.stem(word)

    def info_units(self, ws: list[str]) -> set[str]:
        found = set()
        for w in ws:
            forms = {w, self.lemmatizer.lemmatize(w, "n"), self.lemmatizer.lemmatize(w, "v")}
            found |= {iu for iu, keys in self.info_units_map.items() if forms & keys}
        return found


# ---------- tokens ----------
def tokens_manual(text_norm: str | None) -> list[dict]:
    return [{"w": w, "start": np.nan} for w in (text_norm or "").split()]


def tokens_asr(words, norm=norm_word_unicode) -> list[dict]:
    """Tokens with start times from the ASR words table (columns word, start_s) or None.
    `norm` = rules.norm_word (Polish: any punctuation; PROCESS-2: ASCII punctuation)."""
    if words is None:
        return []
    return [{"w": part, "start": s}
            for w, s in zip(words["word"], words["start_s"]) for part in norm(w).split()]


def common_features(tokens: list[dict], with_fillers: bool, fillers=FILLERS_PL) -> dict:
    ws = [t["w"] for t in tokens]
    n_fillers = sum(w in fillers for w in ws)
    feats = {"t1_n_words": len(ws) - n_fillers}
    if with_fillers:   # manual and verbatim ASR – standard Whisper drops fillers
        feats |= {"t1_n_fillers": n_fillers, "t1_filler_rate": n_fillers / len(ws) if ws else np.nan}
    return feats


# ---------- fluency (SFT, PFT) ----------
def merge_compounds(tokens: list[dict], check) -> list[dict]:
    """Join two consecutive tokens when the pair is a category item (guinea + pig -> guinea_pig)."""
    out, i = [], 0
    while i < len(tokens):
        if i + 1 < len(tokens) and check(f"{tokens[i]['w']}_{tokens[i + 1]['w']}"):
            out.append({"w": f"{tokens[i]['w']}_{tokens[i + 1]['w']}", "start": tokens[i]["start"]})
            i += 2
        else:
            out.append(tokens[i])
            i += 1
    return out


def fluency_features(tokens: list[dict], task: str, rules) -> tuple[dict, list[dict]]:
    """Correct items, repetitions, other words and their timing; returns (features, correct items in order).

    SFT phrases are merged after removing stopwords (PROCESS-2), or before it when
    `rules.merge_before_stopwords` (Polish: "frankfurt nad odrą" keeps its "nad").
    """
    early_merge = task == "SFT" and getattr(rules, "merge_before_stopwords", False)
    content = [t for t in tokens if t["w"] not in rules.fillers]
    if early_merge:
        content = rules.merge(content)
    content = [t for t in content if t["w"] not in rules.stopwords]
    if task == "SFT":
        if not early_merge:
            content = rules.merge(content)
        is_item, key = rules.in_category, rules.category_key
    else:
        is_item, key = rules.is_letter_word, rules.letter_key

    items, seen, n_rep, n_other = [], set(), 0, 0
    for t in content:
        if not is_item(t["w"]):
            n_other += 1
        elif key(t["w"]) in seen:
            n_rep += 1
        else:
            seen.add(key(t["w"]))
            items.append(t)

    feats = {"t1_n_correct": len(items), "t1_n_repetitions": n_rep, "t1_n_other_words": n_other}
    starts = np.array([t["start"] for t in items], dtype=float)
    if len(items) and np.isfinite(starts).all():
        counts, _ = np.histogram(starts, bins=TIME_BINS_S)
        feats |= {f"t1_correct_{name}": int(c) for name, c in zip(TIME_BIN_NAMES, counts)}
        feats["t1_time_to_first_correct_s"] = float(starts.min())
        feats["t1_mean_correct_interval_s"] = float(np.diff(np.sort(starts)).mean()) if len(items) > 1 else np.nan
    return feats, items


def phonemic_link(a: str, b: str) -> bool:
    """Same first two letters, or a rhyme: same last 3 letters (last 2 for words of up to 4 letters)."""
    n = 2 if max(len(a), len(b)) <= 4 else 3
    return a[:2] == b[:2] or (min(len(a), len(b)) >= n and a[-n:] == b[-n:])


def cluster_features(n_items: int, links: list[bool]) -> dict:
    if n_items == 0:
        return {"t1_n_switches": 0, "t1_mean_cluster_size": np.nan}
    n_clusters = 1 + sum(not l for l in links)
    return {"t1_n_switches": n_clusters - 1, "t1_mean_cluster_size": n_items / n_clusters}


def sequence_features(seq: list[str], sims: list[float], task: str, sem_threshold: float) -> dict:
    """Clusters and switches of the correct items: semantic (embedding similarity) in SFT, phonemic in PFT."""
    links = ([s >= sem_threshold for s in sims] if task == "SFT"
             else [phonemic_link(a, b) for a, b in zip(seq, seq[1:])])
    return cluster_features(len(seq), links) | {
        "t1_mean_consecutive_similarity": float(np.mean(sims)) if sims else np.nan}


# ---------- CTD ----------
def mattr(ws: list[str], window: int = MATTR_WINDOW) -> float:
    if not ws:
        return np.nan
    if len(ws) <= window:
        return len(set(ws)) / len(ws)
    return float(np.mean([len(set(ws[i:i + window])) / window for i in range(len(ws) - window + 1)]))


def ctd_features(tokens: list[dict], cased_text: str | None, duration_s: float, rules) -> dict:
    ws = [t["w"] for t in tokens if t["w"] not in rules.fillers]
    n_iu = len(rules.info_units(ws))
    cased = [w.lower().split("'")[0] for w in rules.word_re.findall(cased_text or "")]
    cased = [w for w in cased if w and w not in rules.fillers]
    return {
        "t1_n_info_units": n_iu,
        "t1_info_units_per_word": n_iu / len(ws) if ws else np.nan,
        "t1_info_units_per_min": n_iu / (duration_s / 60) if duration_s else np.nan,
        "t1_mattr": mattr(ws),
        "t1_pronoun_ratio": sum(w in rules.pronouns for w in cased) / len(cased) if cased else np.nan,
    }


# ---------- embeddings ----------
def make_embed(model_name: str, device: str):
    """`embed(texts) -> normalised vectors` with a sentence-transformers model."""
    from sentence_transformers import SentenceTransformer
    embedder = SentenceTransformer(model_name, device=device)

    def embed(texts: list[str]) -> np.ndarray:
        return embedder.encode(texts, normalize_embeddings=True, batch_size=256, show_progress_bar=False)
    return embed


def text_embedding(ws: list[str], embed, chunk: int = EMBED_CHUNK_WORDS) -> np.ndarray | None:
    """Mean of the embeddings of `chunk`-word pieces, normalised; None for an empty text."""
    chunks = [" ".join(ws[i:i + chunk]) for i in range(0, len(ws), chunk)]
    if not chunks:
        return None
    v = embed(chunks).mean(axis=0)
    return v / np.linalg.norm(v)


def consecutive_similarities(seq: list[str], emb: dict[str, np.ndarray]) -> list[float]:
    """Cosine similarity of consecutive items (`emb` = normalised vector per item)."""
    return [float(emb[a] @ emb[b]) for a, b in zip(seq, seq[1:])]
