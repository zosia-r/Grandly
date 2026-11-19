"""One recording -> features, as the training notebooks computed them for the final model, in Polish.

Order of 01 -> 03b -> 04:
1. standardise (16 kHz mono, -23 LUFS) and save as 16-bit WAV – ASR and openSMILE read this file, as in training
2. Silero VAD -> speech segments, speech time; too little speech -> quality BAD
3. WhisperX with the verbatim prompt, words aligned in time, prompt-leakage filter (03b)
4. A2 from the VAD segments and the number of verbatim words without fillers (03b, 6b)
5. T1 from the verbatim words with the Polish rules of the task variant (04 / 03b section 6),
   embeddings: semantic clusters (SFT), informativeness against the CTD reference description
6. A1 eGeMAPS from the standardised file (04)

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

QUALITY_OK, QUALITY_BAD = "OK", "BAD"


@dataclass
class RecordingResult:
    features: dict                   # a1_*, a2_*, t1_* (NaN where a feature is undefined)
    quality_status: str              # OK / BAD
    quality_reason: str | None
    audio: dict = field(default_factory=dict)   # duration, speech / pause time, SNR – not model features
    pipeline_version: str = PIPELINE_VERSION


class VoicePipeline:
    """Models are loaded once (`load`) and reused for every recording. Components can be replaced in tests."""

    def __init__(self, transcribe: Callable[[Path], dict], vad: Callable[[np.ndarray], list],
                 egemaps: Callable[[Path], dict], embed: Callable[[list[str]], np.ndarray],
                 rules_for: Callable[[str, dict], PolishRules] = PolishRules.for_variant,
                 min_speech_s: float = MIN_SPEECH_S, sem_threshold: float = SEM_THRESHOLD):
        self.transcribe = transcribe
        self.vad = vad
        self.egemaps = egemaps
        self.embed = embed
        self.rules_for = rules_for
        self.min_speech_s = min_speech_s
        self.sem_threshold = sem_threshold
        self.leak_filter = PromptLeakFilter(VERBATIM_PROMPT, FILLERS_PL, LEAK_MIN_TRIGRAMS)
        self._rules: dict = {}

    @classmethod
    def load(cls, device: str | None = None, compute_type: str | None = None) -> "VoicePipeline":
        """WhisperX large-v3 (Polish, verbatim prompt), wav2vec2 aligner, Silero VAD, openSMILE, embeddings.
        `compute_type`: Whisper precision; default float32 on the CPU (no quantisation), see asr.default_device."""
        from .asr import default_device, load_aligner, load_asr, transcribe
        from .audio import load_vad, run_vad
        from .features.acoustic import egemaps_extractor, egemaps_file
        from .features.text import make_embed

        device, default_type, batch_size = default_device(device)
        compute_type = compute_type or default_type
        asr_model = load_asr(ASR_CONFIG, device, compute_type, initial_prompt=VERBATIM_PROMPT)
        aligner = load_aligner(device)
        vad_model = load_vad()
        smile = egemaps_extractor()
        return cls(
            transcribe=lambda path: transcribe(path, asr_model, aligner, device,
                                               chunk_size=ASR_CONFIG["chunk_size"], batch_size=batch_size),
            vad=lambda y: run_vad(y, model=vad_model),
            egemaps=lambda path: egemaps_file(smile, path),
            embed=make_embed(EMBED_MODEL, device),
        )

    def rules(self, task: str, params: dict, cache_key=None) -> PolishRules:
        """Rules of a task variant; `cache_key` (e.g. the variant id) reuses them – the SFT lexicon index is large."""
        if cache_key is None:
            return self.rules_for(task, params)
        if cache_key not in self._rules:
            self._rules[cache_key] = self.rules_for(task, params)
        return self._rules[cache_key]

    def process(self, wav_path: Path, task: str, params: dict, cache_key=None) -> RecordingResult:
        rules = self.rules(task, params, cache_key)
        y, info = load_standardized(wav_path)
        with tempfile.TemporaryDirectory() as tmp:
            std_path = Path(tmp) / "standardized.wav"
            save_standardized(std_path, y)

            segments = self.vad(y)
            audio = {"duration_s": info["duration_s"], "lufs": info["lufs"], "clipping_ratio": info["clipping_ratio"],
                     **vad_summary(y, segments)}
            asr = self.transcribe(std_path)
            a1 = self.egemaps(std_path)

        words, _ = self.leak_filter.clean_words(words_frame(asr["words"]))
        text = " ".join(str(w).strip() for w in words["word"])
        tokens = tokens_asr(words, rules.norm_word)

        segs = pd.DataFrame(segments_seconds(segments), columns=["segment_idx", "start_s", "end_s"])
        n_words = sum(t["w"] not in rules.fillers for t in tokens)
        a2 = timing_features(segs, n_words)
        t1 = common_features(tokens, with_fillers=True, fillers=rules.fillers)
        if task in ("SFT", "PFT"):
            feats, items = fluency_features(tokens, task, rules)
            t1 |= feats | self._sequence_features([t["w"] for t in items], task)
        elif task == "CTD":
            t1 |= ctd_features(tokens, text, info["duration_s"], rules)
            t1["t1_informativeness"] = self._informativeness(
                [t["w"] for t in tokens if t["w"] not in rules.fillers], params["reference"])
        else:
            raise ValueError(f"Unknown task {task!r}")

        speech_s = float(audio["speech_s"])
        bad = speech_s < self.min_speech_s
        return RecordingResult(
            features={**a1, **a2, **t1},
            quality_status=QUALITY_BAD if bad else QUALITY_OK,
            quality_reason=f"speech {speech_s:.1f} s < {self.min_speech_s:.0f} s" if bad else None,
            audio=audio,
        )

    def _sequence_features(self, seq: list[str], task: str) -> dict:
        """Clusters and switches of the correct items (04, section 4.2)."""
        vocab = sorted(set(seq))
        emb = dict(zip(vocab, self.embed([w.replace("_", " ") for w in vocab]))) if vocab else {}
        return sequence_features(seq, consecutive_similarities(seq, emb), task, self.sem_threshold)

    def _informativeness(self, ws: list[str], reference: str) -> float:
        """Similarity of the description to the reference description of the picture (04, section 4.2)."""
        v = text_embedding(ws, self.embed)
        return float(v @ self.embed([reference])[0]) if v is not None else np.nan


def json_safe(values: dict) -> dict:
    """NaN / inf -> None and numpy numbers -> Python numbers, for JSONB (voice.features)."""
    out = {}
    for k, v in values.items():
        v = v.item() if isinstance(v, np.generic) else v
        out[k] = None if isinstance(v, float) and not math.isfinite(v) else v
    return out
