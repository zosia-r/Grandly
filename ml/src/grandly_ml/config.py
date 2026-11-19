"""Versions and parameters of the pipeline.

Defaults are Polish (the voice-worker). `*_EN` = the PROCESS-2 training run (English), used to check the
package against the notebooks. Numeric settings are the same for both languages.
"""
import numpy as np

# versions of the PROCESS-2 training run (notebooks)
PREPROCESSING_VERSION = "1.0.0"   # 01_preprocessing
ASR_VERSION = "1.0.0"             # 03_asr
VERBATIM_VERSION = "1.1.0"        # 03b_verbatim_prompt; 1.0: raw verbatim ASR, 1.1: prompt-leakage filter
FEATURES_VERSION = "1.1.0"        # 04_features; 1.1: pronouns from a word list, sentence length / ASR fillers (04b)
MODEL_VERSION = "1.1.0"           # 05_models
# version of the Polish worker pipeline – voice.features.pipeline_version
PIPELINE_VERSION = "pl-1.0.0"

# audio (01)
TARGET_SR = 16_000
TARGET_LUFS = -23.0
LUFS_TOLERANCE = 1.0
MIN_SPEECH_S = 5.0
MAX_CLIPPING_RATIO = 0.001
MIN_SNR_STD_DB = 5.0

# ASR (03, 03b)
ASR_MODEL_NAME = "large-v3"
ASR_LANGUAGE = "pl"
ASR_LANGUAGE_EN = "en"
# VAD + chunking – best setting from the 03_asr experiment (WhisperX defaults)
ASR_CONFIG = {"vad_method": "pyannote", "vad_onset": 0.5, "vad_offset": 0.363, "chunk_size": 30}
# verbatim prompt: fillers, a repetition ("I I" / "ja ja"), a false start ("there's, um, there is" / "to jest, eee, to było")
VERBATIM_PROMPT_EN = "Umm, let me think, uh... hmm. Okay, so, er, I I mean, like, there's, um, there is, mm, you know."
# Polish counterpart of the English prompt – not tested on Polish speech (no Polish data); no task words:
# no content word starts with a PFT letter (K, L, P, Z, M), none is in an SFT category or a CTD picture
VERBATIM_PROMPT = "Yyy, no to... eee, hmm. No dobrze, więc, yyy, ja ja chyba, jakby, to jest, eee, to było, mmm, wiesz."
LEAK_MIN_TRIGRAMS = 2             # leakage = >= 2 consecutive prompt trigrams (>= 4 content words of the prompt in a row)

# task parameters of PROCESS-2 – in the app they come from voice.task_variants.params
SFT_CATEGORY_SYNSET = "animal.n.01"   # WordNet category of the semantic fluency task
PFT_LETTER = "p"

# A2 (04)
PAUSE_MIN_S = 0.25                # gaps between VAD segments shorter than this are not pauses
LONG_PAUSE_S = 2.0

# T1 (04)
TIME_BINS_S = [0, 15, 30, 45, np.inf]
TIME_BIN_NAMES = ["0_15", "15_30", "30_45", "45_end"]
MATTR_WINDOW = 50
# English fillers; Polish: FILLERS_PL in features/polish.py (pattern – "yyy", "eee", "mmm" of any length)
FILLERS_EN = frozenset({"uh", "um", "uhm", "er", "erm", "ah", "eh", "hm", "hmm", "mm", "mhm"})
# multilingual (EN + PL in one space); the authors used the English-only all-MiniLM-L6-v2
EMBED_MODEL = "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2"
EMBED_CHUNK_WORDS = 60
# SFT semantic cluster threshold: median similarity of consecutive items, TRAIN manual transcripts
# (features_info.json -> params.sem_cluster_threshold, features 1.1.0). English animals; the same for Polish
# (multilingual embeddings) until there is Polish data to recalibrate it
SEM_THRESHOLD = 0.42325660586357117
NLTK_PACKAGES = ["wordnet", "omw-1.4", "stopwords", "words"]
