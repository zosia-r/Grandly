"""WhisperX transcription with word timestamps (03_asr) and the verbatim prompt + leakage filter (03b)."""
from pathlib import Path

import numpy as np
import pandas as pd
import soundfile as sf

from .config import (ASR_BATCH_SIZE_CPU, ASR_BATCH_SIZE_GPU, ASR_LANGUAGE, ASR_MODEL_NAME, LEAK_MIN_TRIGRAMS,
                     TARGET_SR, asr_compute_type_cpu)
from .textnorm import norm_word_unicode, normalize_unicode


def default_device(device: str | None = None) -> tuple[str, str, int]:
    """(device, compute_type, batch_size) for `device`, or for the GPU when there is one.

    GPU: float16, batch 16 (training). CPU (voice-worker): VOICE_ASR_COMPUTE_TYPE (int16 by default, int8 to
    choose), batch 1 – see config."""
    if device is None:
        import torch
        device = "cuda" if torch.cuda.is_available() else "cpu"
    if device == "cuda":
        return device, "float16", ASR_BATCH_SIZE_GPU
    return device, asr_compute_type_cpu(), ASR_BATCH_SIZE_CPU


def config_key(cfg: dict, model_name: str = ASR_MODEL_NAME, compute_type: str = "float16") -> str:
    """Name of the ASR cache folder – one per setting."""
    return (f"{model_name}_{compute_type}_{cfg['vad_method']}"
            f"_on{cfg['vad_onset']}_off{cfg['vad_offset']}_ch{cfg['chunk_size']}")


def load_asr(cfg: dict, device: str, compute_type: str, model_name: str = ASR_MODEL_NAME,
             language: str = ASR_LANGUAGE, initial_prompt: str | None = None, model=None):
    """WhisperX pipeline with the VAD settings of `cfg`; `model` reuses an already loaded Whisper."""
    import whisperx
    return whisperx.load_model(
        model_name, device, compute_type=compute_type, language=language, model=model,
        asr_options={"initial_prompt": initial_prompt} if initial_prompt else None,
        vad_method=cfg["vad_method"],
        vad_options={"chunk_size": cfg["chunk_size"], "vad_onset": cfg["vad_onset"], "vad_offset": cfg["vad_offset"]},
    )


def load_aligner(device: str, language: str = ASR_LANGUAGE) -> tuple:
    """wav2vec2 alignment model for word timestamps: (model, metadata)."""
    import whisperx
    return whisperx.load_align_model(language_code=language, device=device)


def recognize(path: Path, pipeline, chunk_size: int, batch_size: int, language: str = ASR_LANGUAGE) -> dict:
    """Whisper only: {"segments", "audio"} of a 16 kHz mono file – the input of `align`."""
    audio, sr = sf.read(path, dtype="float32")
    assert sr == TARGET_SR and audio.ndim == 1, f"Expected 16 kHz mono, got sr={sr}, shape={audio.shape}"
    result = pipeline.transcribe(audio, batch_size=batch_size, language=language, chunk_size=chunk_size)
    return {"segments": result["segments"], "audio": audio}


def align(recognized: dict, aligner: tuple, device: str) -> dict:
    """Word timestamps (wav2vec2): {"text", "n_segments", "words": [{"word", "start", "end", "score"}]}."""
    import whisperx
    segments, audio = recognized["segments"], recognized["audio"]
    words = []
    if segments:
        align_model, align_meta = aligner
        aligned = whisperx.align(segments, align_model, align_meta, audio, device, return_char_alignments=False)
        words = [{"word": w["word"], "start": w.get("start"), "end": w.get("end"), "score": w.get("score")}
                 for w in aligned["word_segments"]]
    return {
        "text": " ".join(s["text"].strip() for s in segments),
        "n_segments": len(segments),
        "words": words,
    }


def transcribe(path: Path, pipeline, aligner: tuple, device: str, chunk_size: int, batch_size: int,
               language: str = ASR_LANGUAGE) -> dict:
    """Whisper + word timestamps of a 16 kHz mono file (`recognize` then `align`)."""
    return align(recognize(path, pipeline, chunk_size, batch_size, language), aligner, device)


class PromptLeakFilter:
    """Removes runs of the verbatim prompt that Whisper repeats on quiet or unclear audio (03b, section 4b).

    A leak = >= `min_trigrams` consecutive trigrams of the prompt's content words, grown over neighbouring
    tokens that continue the prompt in its order. `filler_like`: anything with `in` (a set or FILLERS_PL).
    Default normalisation: Unicode (Polish); 03b (English) used the ASCII `normalize` / `norm_word`.
    """

    def __init__(self, prompt: str, filler_like, min_trigrams: int = LEAK_MIN_TRIGRAMS,
                 normalize=normalize_unicode, norm_word=norm_word_unicode):
        self.filler_like = filler_like
        self.min_trigrams = min_trigrams
        self.norm_word = norm_word
        self.prompt_all = normalize(prompt).split()
        self.content_pos = [i for i, t in enumerate(self.prompt_all) if t not in self.filler_like]
        self.prompt_content = [self.prompt_all[i] for i in self.content_pos]
        self.prompt_trigrams = set(zip(self.prompt_content, self.prompt_content[1:], self.prompt_content[2:]))

    def _trigram_pos(self, tri: tuple) -> int:
        """Index (in prompt_content) of the first word of a prompt trigram."""
        pc = self.prompt_content
        return next(q for q in range(len(pc) - 2) if tuple(pc[q:q + 3]) == tri)

    def _extend(self, tokens: list[str], s: int, e: int, p_start: int, p_end: int) -> tuple[int, int]:
        """Grow the span over neighbouring tokens that continue the prompt in its order (e.g. the tail "mm you know")."""
        pa = self.prompt_all
        ptr = p_end + 1
        while e + 1 < len(tokens) and tokens[e + 1] in pa[ptr:]:
            ptr += pa[ptr:].index(tokens[e + 1]) + 1
            e += 1
        ptr = p_start
        while s > 0 and tokens[s - 1] in pa[:ptr]:
            ptr = max(j for j in range(ptr) if pa[j] == tokens[s - 1])
            s -= 1
        return s, e

    def leak_spans(self, tokens: list[str]) -> list[tuple[int, int]]:
        """Token ranges [start, end] that repeat the prompt."""
        content = [i for i, t in enumerate(tokens) if t not in self.filler_like]
        hits = [j for j in range(len(content) - 2)
                if tuple(tokens[content[j + m]] for m in range(3)) in self.prompt_trigrams]
        spans, i = [], 0
        while i < len(hits):
            k = i
            while k + 1 < len(hits) and hits[k + 1] == hits[k] + 1:
                k += 1
            if k - i + 1 >= self.min_trigrams:
                first = self._trigram_pos(tuple(tokens[content[hits[i] + m]] for m in range(3)))
                last = self._trigram_pos(tuple(tokens[content[hits[k] + m]] for m in range(3))) + 2
                spans.append(self._extend(tokens, content[hits[i]], content[hits[k] + 2],
                                          self.content_pos[first], self.content_pos[last]))
            i = k + 1
        return spans

    def clean_words(self, words: pd.DataFrame) -> tuple[pd.DataFrame, int]:
        """Aligned words (column "word") without prompt-leakage runs; returns (kept words, number of removed runs)."""
        toks, owner = [], []
        for row_i, w in enumerate(words["word"]):
            for part in self.norm_word(str(w)).split():
                toks.append(part)
                owner.append(row_i)
        spans = self.leak_spans(toks)
        drop = {owner[t] for s, e in spans for t in range(s, e + 1)}
        return words.iloc[[i for i in range(len(words)) if i not in drop]], len(spans)


def words_frame(words: list[dict]) -> pd.DataFrame:
    """Words of `transcribe` as a table (word, start_s, end_s, score) – the input of `tokens_asr`."""
    return pd.DataFrame({
        "word_idx": np.arange(len(words)),
        "word": [w["word"] for w in words],
        "start_s": [w["start"] for w in words],
        "end_s": [w["end"] for w in words],
        "score": [w["score"] for w in words],
    })
