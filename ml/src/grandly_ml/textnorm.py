"""Text normalisation shared by ASR and the text features."""
import re
import string

PUNCT = str.maketrans("", "", string.punctuation)


def normalize(text: str) -> str:
    """Lowercase, no punctuation, single spaces – the same as `text_norm` of the manual transcripts (01, 03)."""
    text = text.lower().translate(PUNCT)
    return re.sub(r"\s+", " ", text).strip()


def norm_word(w: str) -> str:
    return w.lower().translate(PUNCT).strip()
