"""Versions and parameters of the pipeline.

Defaults are Polish (the voice-worker). `*_EN` = the PROCESS-2 training run (English), used to check the
package against the notebooks. Numeric settings are the same for both languages.
"""
import os

import numpy as np

# versions of the PROCESS-2 training run (notebooks)
PREPROCESSING_VERSION = "1.0.0"   # 01_preprocessing
ASR_VERSION = "1.0.0"             # 03_asr
VERBATIM_VERSION = "1.1.0"        # 03b_verbatim_prompt; 1.0: raw verbatim ASR, 1.1: prompt-leakage filter
FEATURES_VERSION = "1.1.0"        # 04_features; 1.1: pronouns from a word list, sentence length / ASR fillers (04b)
MODEL_VERSION = "1.1.0"           # 05_models
# version of the Polish worker pipeline; voice.features.pipeline_version = "<this>-<Whisper precision>",
# e.g. "pl-1.0.0-int16" (VoicePipeline.cpu) – results of different precisions are never mixed up: the caregiver's
# report computes the personal norm of each version on its own (backend/app/services/voice_report.py)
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
# Whisper precision of the voice-worker on the CPU (8 GB VM). Training: GPU float16 (no float16 on the CPU).
# Measured on one session (scripts/measure_memory.py, a 10-core computer) and 15 TRAIN participants
# (results/asr_precision.md):
#   precision  worker RAM peak                      session  vs training (session probability)
#   int16      6.8 GB for ~5 s while loading,       126 s    mean 0.006, max 0.08, 0 decisions flipped
#              4.9 GB while transcribing
#   int8       3.9 GB                               99 s     mean 0.028, max 0.27, 1 of 15 flipped (spec85)
#   float32    13.4 GB loading, 8.8 GB transcribing 157 s    identical – needs a 16 GB VM
# On the 8 GB VM (2 vCPU, deploy/README.md) int16 peaks at 6.2 GB while loading, no swap needed, and a session
# takes ~14 min.
# Set by VOICE_ASR_COMPUTE_TYPE (the worker's environment); the default is int16. The voice-worker resolves
# "auto" (and a precision the processor lacks) before this is read: voice_worker/machine.py.
ASR_COMPUTE_TYPE_ENV = "VOICE_ASR_COMPUTE_TYPE"
ASR_COMPUTE_TYPES_CPU = ("int16", "int8", "float32")
ASR_COMPUTE_TYPE_CPU_DEFAULT = "int16"
# batch 1 – the same transcripts as batch 16, peak -2 GB, about the same time on the CPU
ASR_BATCH_SIZE_CPU = 1
ASR_BATCH_SIZE_GPU = 16
# glibc settings for the worker process (set before Python starts, e.g. in the Dockerfile): fewer per-thread
# memory pools and large blocks given back to the system when freed – Whisper int8 stage: peak 4.35 GB instead of
# 6.07 GB (scripts/measure_whisper.py)
ALLOCATOR_ENV = {"MALLOC_ARENA_MAX": "2", "MALLOC_MMAP_THRESHOLD_": "65536"}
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


def asr_compute_type_cpu() -> str:
    """Whisper precision on the CPU: VOICE_ASR_COMPUTE_TYPE, or int16."""
    value = os.environ.get(ASR_COMPUTE_TYPE_ENV, ASR_COMPUTE_TYPE_CPU_DEFAULT).strip().lower()
    if value not in ASR_COMPUTE_TYPES_CPU:
        raise ValueError(f"{ASR_COMPUTE_TYPE_ENV}={value!r}, expected one of {ASR_COMPUTE_TYPES_CPU}")
    return value
