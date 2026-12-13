# The voice-worker: processes the voice exercise sessions (grandly_ml) with the backend's models and storage.
# Built from the repository root (docker-compose.yml: context .), the files it takes are listed in
# Dockerfile.dockerignore. CPU only.

FROM python:3.13-slim

# ffmpeg: audio decoding of torchcodec (pyannote, WhisperX)
RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

# torch from the CPU index first: the PyPI build brings the CUDA libraries (several GB) the CPU never uses.
# The versions are the ones of ml/requirements.txt; the next step finds them already installed.
RUN pip install --no-cache-dir --index-url https://download.pytorch.org/whl/cpu \
    torch==2.8.0 torchaudio==2.8.0 torchvision==0.23.0

# The ML packages exactly as in ml/requirements.txt (the versions of the GPU server where the package
# was checked against the notebooks), without resolving: whisperx 3.8.6 declares huggingface-hub < 1,
# sentence-transformers 6.3.0 needs >= 1.3; the server runs 2.4.0 with both
COPY ml/requirements.txt ml/requirements.txt
RUN grep -vE '^(torch|torchaudio|torchvision)==|^pywinpty' ml/requirements.txt > /tmp/ml-requirements.txt \
    && pip install --no-cache-dir --no-deps -r /tmp/ml-requirements.txt

# The backend packages on top, keeping the versions above
COPY voice-worker/requirements.txt voice-worker/requirements.txt
RUN pip install --no-cache-dir -r voice-worker/requirements.txt -c /tmp/ml-requirements.txt

# The sentence splitter of the WhisperX alignment; without it WhisperX downloads it from GitHub on every
# new container, and a failed download fails the session
RUN python -m nltk.downloader -d /usr/local/share/nltk_data punkt_tab

# The VAD checkpoint bundled with WhisperX saved in the format of the installed Lightning, so it is not
# upgraded (and logged) on every load; the weights stay the same
COPY voice-worker/build/upgrade_vad_checkpoint.py /tmp/upgrade_vad_checkpoint.py
RUN python /tmp/upgrade_vad_checkpoint.py && rm /tmp/upgrade_vad_checkpoint.py

# The font cache of matplotlib (imported by pyannote), otherwise built and logged in every new container
RUN python -c "import matplotlib.font_manager"

# The code: the repository layout is kept, grandly_ml finds its model at ml/models and ml/results
COPY backend/app backend/app
COPY ml/src ml/src
COPY ml/models/model_v1.1.0.joblib ml/models/model_v1.1.0.joblib
COPY ml/results/05_models_info.json ml/results/05_models_info.json
COPY voice-worker/voice_worker voice_worker

ENV PYTHONPATH=/app:/app/backend:/app/ml/src PYTHONUNBUFFERED=1
# glibc: fewer memory pools, freed large blocks go back to the system (grandly_ml.config.ALLOCATOR_ENV)
ENV MALLOC_ARENA_MAX=2 MALLOC_MMAP_THRESHOLD_=65536
# Whisper precision on the CPU when nothing sets it: int16 (grandly_ml.config). docker-compose sets it: auto on the
# server (int8 on a small or AMD machine, voice_worker/machine.py)
ENV VOICE_ASR_COMPUTE_TYPE=int16
# Downloaded models (Whisper, aligner, embeddings) are kept in a volume, downloaded once by the worker on its
# first start (voice_worker.download_models); everything else runs offline: no requests to Hugging Face
ENV HF_HOME=/cache/models/hf TORCH_HOME=/cache/models/torch HF_HUB_OFFLINE=1
# The same directory as in the backend container: a relative path of the backend settings
# resolves against the code's location, which differs here
ENV VOICE_STORAGE_DIR=/data/voice
# Required by the backend settings; the worker never uses Firebase
ENV FIREBASE_CREDENTIALS_PATH=/dev/null

CMD ["python", "-m", "voice_worker"]
