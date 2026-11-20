"""Entry point of the container: `python -m voice_worker`. The queue loop is not written yet;
until then the container only runs the smoke test (`python -m voice_worker.smoke`)."""

import sys

if __name__ == "__main__":
    sys.exit("The queue loop is not implemented yet; run `python -m voice_worker.smoke /samples`")
