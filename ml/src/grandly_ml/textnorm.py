"""Text normalisation shared by ASR and the text features.

`normalize` / `norm_word`: ASCII punctuation only – PROCESS-2 (English), as in the notebooks.
`normalize_unicode` / `norm_word_unicode`: any punctuation or symbol („…”, –, ’) – Polish, the worker default.
"""
import re
import string

PUNCT = str.maketrans("", "", string.punctuation)
NON_WORD_RE = re.compile(r"[^\w\s]|_")


def normalize(text: str) -> str:
    """Lowercase, no punctuation, single spaces – the same as `text_norm` of the manual transcripts (01, 03)."""
    text = text.lower().translate(PUNCT)
    return re.sub(r"\s+", " ", text).strip()


def norm_word(w: str) -> str:
    return w.lower().translate(PUNCT).strip()


def normalize_unicode(text: str) -> str:
    """Lowercase, no punctuation or symbols of any script, single spaces (chow-chow -> chowchow, as `normalize`)."""
    return re.sub(r"\s+", " ", NON_WORD_RE.sub("", text.lower())).strip()


def norm_word_unicode(w: str) -> str:
    return NON_WORD_RE.sub("", w.lower()).strip()
