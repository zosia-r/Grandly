"""One session -> features of every recording, as the training notebooks computed them for the final model,
in Polish.

Per recording, in the order of 01 -> 03b -> 04:
1. standardise (16 kHz mono, -23 LUFS) and save as 16-bit WAV – ASR and openSMILE read this file, as in training
2. Silero VAD -> speech segments, speech time; too little speech -> quality BAD
3. WhisperX with the verbatim prompt, words aligned in time, prompt-leakage filter (03b)
4. A2 from the VAD segments and the number of verbatim words without fillers (03b, 6b)
5. T1 from the verbatim words with the Polish rules of the task variant (04 / 03b section 6),
   embeddings: semantic clusters (SFT), informativeness against the CTD reference description
6. A1 eGeMAPS from the standardised file (04)

Memory (8 GB VM, scripts/measure_memory.py): the models are not kept loaded. A session runs in stages, each
loading its model and freeing it before the next one:
    Whisper (all recordings) -> aligner (all recordings) -> VAD, openSMILE, embeddings (features)
so the peak is the heaviest stage (Whisper), not the sum of all models.

The transcript stays in memory only (data_protection.md); the result holds numbers only.
"""
import math
import tempfile
from dataclasses import dataclass, field
from pathlib import Path
from typing import Callable

import numpy as np
import pandas as pd

from .asr import PromptLeakFilter, words_frame
from .audio import load_standardized, save_standardized, segments_seconds, vad_summary
from .config import (ASR_CONFIG, EMBED_MODEL, LEAK_MIN_TRIGRAMS, MIN_SPEECH_S, PIPELINE_VERSION, SEM_THRESHOLD,
                     VERBATIM_PROMPT)
from .features.acoustic import timing_features
from .features.polish import FILLERS_PL, PolishRules
from .features.text import (common_features, consecutive_similarities, ctd_features, fluency_features,
                            sequence_features, text_embedding, tokens_asr)
from .memory import release

QUALITY_OK, QUALITY_BAD = "OK", "BAD"


@dataclass
class Recording:
    """One recording of a session and its task variant (`voice.task_variants`)."""
    wav_path: Path
    task: str                        # SFT / PFT / CTD
    params: dict                     # variant params: lexicon / letter / info_units + reference
    cache_key: object = None         # e.g. the variant id – reuses the Polish rules of the variant


@dataclass
class RecordingResult:
    features: dict                   # a1_*, a2_*, t1_* (NaN where a feature is undefined)
    quality_status: str              # OK / BAD
    quality_reason: str | None
    audio: dict = field(default_factory=dict)   # duration, speech / pause time, SNR – not model features
    pipeline_version: str = PIPELINE_VERSION


@dataclass
class FeatureModels:
    vad: Callable[[np.ndarray], list]            # signal -> speech segments (sample indices)
    egemaps: Callable[[Path], dict]              # standardised file -> a1_*
    embed: Callable[[list[str]], np.ndarray]     # texts -> normalised vectors

    def close(self) -> None:
        for part in (self.vad, self.egemaps, self.embed):
            _close(part)


class Loaded:
    """A loaded model behind a function: `Loaded(fn, model)(x) == fn(model, x)`.

    close() drops the model even when something else still holds this object or the frame that loaded it:
    pyannote keeps the failed torchcodec import (an exception with its stack), and that stack kept the
    loading frame – and Whisper with it – alive after `del` (measured on the server)."""

    def __init__(self, fn: Callable, *models):
        self.fn = fn
        self.models = list(models)

    def __call__(self, *args):
        if not self.models:
            raise RuntimeError("The model was already freed")
        return self.fn(*self.models, *args)

    def close(self) -> None:
        self.models.clear()


def _close(obj) -> None:
    close = getattr(obj, "close", None)
    if callable(close):
        close()


class VoicePipeline:
    """Loaders, not loaded models: every stage of `process_session` loads its model and frees it afterwards.

    load_recognizer() -> recognize(std_path) -> recognized   Whisper (+ pyannote VAD)
    load_aligner()    -> align(recognized) -> {"text", "n_segments", "words"}
    load_features()   -> FeatureModels
    Tests pass simple stand-ins; `cpu()` builds the real ones.
    """

    def __init__(self, load_recognizer: Callable[[], Callable], load_aligner: Callable[[], Callable],
                 load_features: Callable[[], FeatureModels],
                 rules_for: Callable[[str, dict], PolishRules] = PolishRules.for_variant,
                 min_speech_s: float = MIN_SPEECH_S, sem_threshold: float = SEM_THRESHOLD,
                 on_stage: Callable[[str], None] | None = None, version: str = PIPELINE_VERSION):
        self.load_recognizer = load_recognizer
        self.version = version   # voice.features.pipeline_version
        self.load_aligner = load_aligner
        self.load_features = load_features
        self.rules_for = rules_for
        self.min_speech_s = min_speech_s
        self.sem_threshold = sem_threshold
        self.on_stage = on_stage or (lambda name: None)
        self.leak_filter = PromptLeakFilter(VERBATIM_PROMPT, FILLERS_PL, LEAK_MIN_TRIGRAMS)
        self._rules: dict = {}

    @classmethod
    def cpu(cls, compute_type: str | None = None, **kwargs) -> "VoicePipeline":
        """The real models on the CPU: WhisperX large-v3 (Polish, verbatim prompt; VOICE_ASR_COMPUTE_TYPE – int16 by
        default, int8 to choose – batch 1), Polish wav2vec2 aligner, Silero VAD, openSMILE eGeMAPS, multilingual
        embeddings. The version of the results is PIPELINE_VERSION + the Whisper precision, e.g. "pl-1.0.0-int16"."""
        from .asr import align, default_device, load_aligner, load_asr, recognize
        from .audio import load_vad, run_vad
        from .features.acoustic import egemaps_extractor, egemaps_file
        from .features.text import make_embed

        device, default_type, batch_size = default_device("cpu")
        compute_type = compute_type or default_type

        # the models are passed to Loaded, never kept in local variables or closures (see Loaded)
        def load_recognizer():
            loaded = Loaded(lambda model, path: recognize(path, model, ASR_CONFIG["chunk_size"], batch_size),
                            load_asr(ASR_CONFIG, device, compute_type, initial_prompt=VERBATIM_PROMPT))
            release()   # memory used only while loading
            return loaded

        def load_aligner_():
            return Loaded(lambda aligner, recognized: align(recognized, aligner, device), load_aligner(device))

        def load_features():
            return FeatureModels(vad=Loaded(lambda model, y: run_vad(y, model=model), load_vad()),
                                 egemaps=Loaded(lambda smile, path: egemaps_file(smile, path), egemaps_extractor()),
                                 embed=Loaded(lambda embed, texts: embed(texts), make_embed(EMBED_MODEL, device)))

        kwargs.setdefault("version", f"{PIPELINE_VERSION}-{compute_type}")
        return cls(load_recognizer, load_aligner_, load_features, **kwargs)

    def rules(self, task: str, params: dict, cache_key=None) -> PolishRules:
        """Rules of a task variant; `cache_key` (e.g. the variant id) reuses them – the SFT lexicon index is large."""
        if cache_key is None:
            return self.rules_for(task, params)
        if cache_key not in self._rules:
            self._rules[cache_key] = self.rules_for(task, params)
        return self._rules[cache_key]

    def process_session(self, recordings: list[Recording]) -> list[RecordingResult]:
        """Features of every recording of a session, one model at a time (see the module docstring)."""
        for r in recordings:
            if r.task not in ("SFT", "PFT", "CTD"):
                raise ValueError(f"Unknown task {r.task!r}")
        with tempfile.TemporaryDirectory() as tmp:
            standardized = []
            for i, r in enumerate(recordings):
                y, info = load_standardized(r.wav_path)
                std_path = Path(tmp) / f"{i}.wav"
                save_standardized(std_path, y)
                standardized.append((std_path, y, info))
            self.on_stage("standardised")

            recognize = self.load_recognizer()
            self.on_stage("Whisper loaded")
            recognized = []
            try:
                for (std_path, _, _), r in zip(standardized, recordings):
                    recognized.append(recognize(std_path))
                    self.on_stage(f"{r.task} transcribed")
            finally:
                _close(recognize)   # also when a recording fails – the worker retries the session
                del recognize
                release()
            self.on_stage("Whisper freed")

            align = self.load_aligner()
            self.on_stage("aligner loaded")
            asr = []
            try:
                for rec, r in zip(recognized, recordings):
                    asr.append(align(rec))
                    self.on_stage(f"{r.task} aligned")
            finally:
                _close(align)
                del align, recognized
                release()
            self.on_stage("aligner freed")

            models = self.load_features()
            self.on_stage("VAD, openSMILE, embeddings loaded")
            results = []
            try:
                for (std_path, y, info), transcript, r in zip(standardized, asr, recordings):
                    results.append(self._features(r, std_path, y, info, transcript, models))
                    self.on_stage(f"{r.task} features")
            finally:
                _close(models)
                del models
                release()
            self.on_stage("feature models freed")
        return results

    def process(self, wav_path: Path, task: str, params: dict, cache_key=None) -> RecordingResult:
        """One recording – a session of one."""
        return self.process_session([Recording(wav_path, task, params, cache_key)])[0]

    def _features(self, r: Recording, std_path: Path, y: np.ndarray, info: dict, asr: dict,
                  models: FeatureModels) -> RecordingResult:
        rules = self.rules(r.task, r.params, r.cache_key)
        segments = models.vad(y)
        audio = {"duration_s": info["duration_s"], "lufs": info["lufs"], "clipping_ratio": info["clipping_ratio"],
                 **vad_summary(y, segments)}
        a1 = models.egemaps(std_path)

        words, _ = self.leak_filter.clean_words(words_frame(asr["words"]))
        text = " ".join(str(w).strip() for w in words["word"])
        tokens = tokens_asr(words, rules.norm_word)

        segs = pd.DataFrame(segments_seconds(segments), columns=["segment_idx", "start_s", "end_s"])
        n_words = sum(t["w"] not in rules.fillers for t in tokens)
        a2 = timing_features(segs, n_words)
        t1 = common_features(tokens, with_fillers=True, fillers=rules.fillers)
        if r.task in ("SFT", "PFT"):
            feats, items = fluency_features(tokens, r.task, rules)
            t1 |= feats | self._sequence_features([t["w"] for t in items], r.task, models.embed)
        else:
            t1 |= ctd_features(tokens, text, info["duration_s"], rules)
            t1["t1_informativeness"] = self._informativeness(
                [t["w"] for t in tokens if t["w"] not in rules.fillers], r.params["reference"], models.embed)

        speech_s = float(audio["speech_s"])
        bad = speech_s < self.min_speech_s
        return RecordingResult(
            features={**a1, **a2, **t1},
            quality_status=QUALITY_BAD if bad else QUALITY_OK,
            quality_reason=f"speech {speech_s:.1f} s < {self.min_speech_s:.0f} s" if bad else None,
            audio=audio,
            pipeline_version=self.version,
        )

    def _sequence_features(self, seq: list[str], task: str, embed) -> dict:
        """Clusters and switches of the correct items (04, section 4.2)."""
        vocab = sorted(set(seq))
        emb = dict(zip(vocab, embed([w.replace("_", " ") for w in vocab]))) if vocab else {}
        return sequence_features(seq, consecutive_similarities(seq, emb), task, self.sem_threshold)

    def _informativeness(self, ws: list[str], reference: str, embed) -> float:
        """Similarity of the description to the reference description of the picture (04, section 4.2)."""
        v = text_embedding(ws, embed)
        return float(v @ embed([reference])[0]) if v is not None else np.nan


def json_safe(values: dict) -> dict:
    """NaN / inf -> None and numpy numbers -> Python numbers, for JSONB (voice.features)."""
    out = {}
    for k, v in values.items():
        v = v.item() if isinstance(v, np.generic) else v
        out[k] = None if isinstance(v, float) and not math.isfinite(v) else v
    return out
