"""Run once while building the image: saves the WhisperX VAD checkpoint (pyannote segmentation model bundled
with whisperx, written by Lightning 1.5.4) in the format of the installed Lightning.

Lightning otherwise upgrades it in memory on every load and logs "Lightning automatically upgraded your loaded
checkpoint". This is the same upgrade (`migrate_checkpoint`), saved once; it changes only Lightning's
bookkeeping, the weights stay the same (checked below). Lightning's own `upgrade_checkpoint` command fails on
this file: it loads in torch's weights-only mode, which refuses the omegaconf objects stored in it.
"""

import hashlib
from pathlib import Path

import torch
import whisperx
from lightning.pytorch.utilities.migration import migrate_checkpoint, pl_legacy_patch

PATH = Path(whisperx.__file__).parent / "assets" / "pytorch_model.bin"


def load(path: Path) -> dict:
    with pl_legacy_patch():
        return torch.load(path, map_location="cpu", weights_only=False)


def weights_digest(checkpoint: dict) -> str:
    return hashlib.sha256(b"".join(t.numpy().tobytes() for t in checkpoint["state_dict"].values())).hexdigest()


if __name__ == "__main__":
    checkpoint = load(PATH)
    before, digest = checkpoint["pytorch-lightning_version"], weights_digest(checkpoint)
    checkpoint, _ = migrate_checkpoint(checkpoint)
    torch.save(checkpoint, PATH)

    saved = load(PATH)
    assert weights_digest(saved) == digest, "the weights changed"
    assert not migrate_checkpoint(saved)[1], "the checkpoint still needs upgrading"
    print(f"{PATH}: Lightning {before} -> {saved['pytorch-lightning_version']}, weights unchanged")
