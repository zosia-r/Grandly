"""Polish task rules for the T1 features (the voice-worker default).

Same interface as `EnglishRules` (features/text.py), built from the parameters of one task variant
(`voice.task_variants.params`): SFT lexicon, PFT letter, CTD info units.

Word forms come from Morfeusz 2 (SGJP dictionary): a spoken form matches when the form itself or any of
its lemmas is in the list ("psy" -> pies, "ściereczką" -> ściereczka). Phrases ("świnka morska",
"wóz strażacki", "nowy jork") are matched word by word on the same forms.
"""
import itertools
import re
from functools import lru_cache
from typing import Callable, Iterable, Sequence

from ..textnorm import norm_word_unicode, normalize_unicode

# filled pauses as Whisper writes them in Polish ("yyy", "eee", "mmm", "hmm"); "a", "o", "i" are words
FILLER_RE = re.compile(r"y+|e+|a{2,}|o{2,}|m+|h+m+|eh+m*|yh+m+|mh+m+|ym+|em+|uh+m*|um+")

# Function words (equivalent of the NLTK English stopwords): every reading is in these classes or has one of
# these lemmas, or the word has one letter (a, i, o, u, w, z – Morfeusz also reads them as letter names).
# "Every reading": "koło" (prep + noun) and "lub" (conj + verb) stay content words.
# Particles: "part" in the current SGJP ("qub" in older Morfeusz dictionaries).
FUNCTION_CLASSES = frozenset({"prep", "conj", "comp", "part", "qub", "interj", "ppron12", "ppron3", "siebie",
                              "aglt", "bedzie"})
# lemmas of function words in other classes: "być", pronominal nouns / adjectives / adverbs, particles
# ("no" is also a noun in SGJP – the nō theatre)
FUNCTION_LEMMAS = frozenset({
    "być", "no", "to", "ten", "tamten", "ów", "taki", "który", "jaki", "jakiś", "czyj", "kto", "ktoś", "co", "coś",
    "nic", "nikt", "żaden", "każdy", "wszystek", "inny", "sam", "swój", "mój", "twój", "nasz", "wasz",
    "tu", "tutaj", "tam", "teraz", "wtedy", "gdzie", "kiedy", "jak", "tak", "dlaczego", "czemu", "tyle", "ile",
    "bardzo", "bardziej", "najbardziej", "jeszcze", "już", "też", "także", "tylko", "właśnie",
})
# personal and reflexive pronouns (counted only when every reading is a pronoun: "nie" and "je" are not)
PRONOUN_CLASSES = frozenset({"ppron12", "ppron3", "siebie"})
# readings that are not a Polish word: unknown, abbreviation, foreign, digits, punctuation
NOT_A_WORD = frozenset({"ign", "brev", "xxx", "dig", "romandig", "interp"})

Reading = tuple[str, str, bool]   # (lemma, class, proper noun)


class FillerSet:
    """`w in FILLERS_PL` – a filled pause of any length ("yyy" and "yyyyy")."""

    def __init__(self, pattern: re.Pattern = FILLER_RE):
        self.pattern = pattern

    def __contains__(self, w) -> bool:
        return isinstance(w, str) and self.pattern.fullmatch(w) is not None

    def __repr__(self) -> str:
        return f"FillerSet({self.pattern.pattern!r})"


FILLERS_PL = FillerSet()


@lru_cache(maxsize=None)
def _morfeusz():
    import morfeusz2
    return morfeusz2.Morfeusz()


@lru_cache(maxsize=500_000)
def morfeusz_readings(word: str) -> tuple[Reading, ...]:
    """Readings of the first segment of `word`: (lemma in lowercase, class, proper noun)."""
    out = []
    for start, _end, (_orth, lemma, tag, _names, _labels) in _morfeusz().analyse(word):
        if start != 0:
            continue
        base = lemma.split(":", 1)[0] if not lemma.startswith(":") else lemma   # "pies:Sm2" -> "pies"
        out.append((base.lower(), tag.split(":", 1)[0], base[:1].isupper()))
    return tuple(dict.fromkeys(out))


class PhraseIndex:
    """Phrases (one or more words) -> labels, matched on word forms: the word itself or any of its lemmas."""

    def __init__(self, phrases: Iterable[tuple[str, str]], forms: Callable[[str], frozenset[str]]):
        self.forms = forms
        self.index: dict[tuple[str, ...], set[str]] = {}
        self.prefixes: set[tuple[str, ...]] = set()
        for phrase, label in phrases:
            words = normalize_unicode(phrase).split()
            for combo in itertools.product(*(sorted(forms(w)) for w in words)):
                self.index.setdefault(combo, set()).add(label)
                self.prefixes.update(combo[:k] for k in range(1, len(combo)))
        self.max_words = max((len(k) for k in self.index), default=0)

    def labels(self, words: Sequence[str]) -> set[str]:
        """Labels of the phrases equal to `words` (all of them, in this order)."""
        found: set[str] = set()

        def walk(i: int, prefix: tuple[str, ...]) -> None:
            for f in self.forms(words[i]):
                p = prefix + (f,)
                if i + 1 == len(words):
                    found.update(self.index.get(p, ()))
                elif p in self.prefixes:
                    walk(i + 1, p)

        if 0 < len(words) <= self.max_words:
            walk(0, ())
        return found


class PolishRules:
    """Polish rules of one task variant. `readings` replaces Morfeusz in tests."""

    word_re = re.compile(r"[^\W\d_]+")
    norm_word = staticmethod(norm_word_unicode)
    merge_before_stopwords = True   # "frankfurt nad odrą": the phrase keeps its preposition

    def __init__(self, lexicon: Iterable[str] = (), letter: str | None = None,
                 info_units: dict[str, Iterable[str]] | None = None, fillers=FILLERS_PL,
                 readings: Callable[[str], tuple[Reading, ...]] = morfeusz_readings):
        self.readings = readings
        self.letter = letter
        self.fillers = fillers
        self.stopwords = _Predicate(self.is_function_word)
        self.pronouns = _Predicate(self.is_pronoun)
        self._forms: dict[str, frozenset[str]] = {}
        self.lexicon = PhraseIndex(((w, w) for w in lexicon), self.forms)
        self.units = PhraseIndex(((v, unit) for unit, values in (info_units or {}).items() for v in values), self.forms)

    @classmethod
    def for_variant(cls, task: str, params: dict, **kwargs) -> "PolishRules":
        """Rules of a `voice.task_variants` row: SFT lexicon, PFT letter or CTD info units."""
        if task == "SFT":
            return cls(lexicon=params["lexicon"], **kwargs)
        if task == "PFT":
            return cls(letter=params["letter"], **kwargs)
        if task == "CTD":
            return cls(info_units=params["info_units"], **kwargs)
        raise ValueError(f"Unknown task {task!r}")

    # ---------- word forms ----------
    def forms(self, word: str) -> frozenset[str]:
        """The word and all its lemmas."""
        if word not in self._forms:
            self._forms[word] = frozenset({word} | {lemma for lemma, _, _ in self.readings(word)})
        return self._forms[word]

    def is_function_word(self, word: str) -> bool:
        if "_" in word:          # a merged phrase
            return False
        if len(word) == 1:
            return True
        rs = self.readings(word)
        return bool(rs) and all(cls in FUNCTION_CLASSES or lemma in FUNCTION_LEMMAS for lemma, cls, _ in rs)

    def is_pronoun(self, word: str) -> bool:
        rs = self.readings(word)
        return bool(rs) and all(cls in PRONOUN_CLASSES for _, cls, _ in rs)

    def common_lemmas(self, word: str) -> list[str]:
        """Lemmas of the readings that are a Polish common word (not a name or a place, not unknown)."""
        return sorted({lemma for lemma, cls, proper in self.readings(word) if cls not in NOT_A_WORD and not proper})

    # ---------- SFT ----------
    def in_category(self, word: str) -> bool:
        """`word` = one token or a merged phrase "świnka_morska"."""
        parts = word.split("_")
        if len(parts) == 1 and word in self.stopwords:
            return False
        return bool(self.lexicon.labels(parts))

    def category_key(self, word: str) -> str:
        """The lexicon entry – the same item for repetitions ("psy" = "pies")."""
        return min(self.lexicon.labels(word.split("_")), default=word)

    def merge(self, tokens: list[dict]) -> list[dict]:
        """Join consecutive tokens that form a lexicon phrase, longest first (świnka + morska -> świnka_morska)."""
        out, i = [], 0
        while i < len(tokens):
            for n in range(min(self.lexicon.max_words, len(tokens) - i), 1, -1):
                joined = "_".join(t["w"] for t in tokens[i:i + n])
                if self.in_category(joined):
                    out.append({"w": joined, "start": tokens[i]["start"]})
                    i += n
                    break
            else:
                out.append(tokens[i])
                i += 1
        return out

    # ---------- PFT ----------
    def is_letter_word(self, word: str) -> bool:
        """A Polish common word on the letter – no names or places (task instruction), no function words."""
        return (self.letter is not None and word.startswith(self.letter) and len(word) > 1
                and word not in self.stopwords and bool(self.common_lemmas(word)))

    def letter_key(self, word: str) -> str:
        """The lemma – the same item for repetitions ("kota" = "kot")."""
        return (self.common_lemmas(word) or [word])[0]

    # ---------- CTD ----------
    def info_units(self, ws: list[str]) -> set[str]:
        found = set()
        for i in range(len(ws)):
            for n in range(1, min(self.units.max_words, len(ws) - i) + 1):
                found |= self.units.labels(ws[i:i + n])
        return found


class _Predicate:
    """`w in obj` calls a function – rules.stopwords / rules.pronouns as in EnglishRules."""

    def __init__(self, fn: Callable[[str], bool]):
        self.fn = fn

    def __contains__(self, w) -> bool:
        return self.fn(w)
