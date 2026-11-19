# Whisper on the CPU: float32 vs int16 vs int8

15 TRAIN participants ({'HC': 5, 'MCI': 5, 'Dementia': 5}), 45 recordings. Reference: saved training features (GPU float16). Pipeline: English, as in training (03b verbatim prompt + leakage filter, 04 features). Created 2026-11-19T21:16:40+00:00.

RAM and times here: all models loaded at once, batch 16. The worker (stages, batch 1) is measured by scripts/measure_memory.py.

## Resources

| | float32 | int16 | int8 |
|---|---|---|---|
| RAM after loading Whisper + aligner (GB) | 9.82 | 7.5 | 5.28 |
| RAM peak (GB) | 14.23 | 11.84 | 9.77 |
| loading (s) | 5.6 | 5.4 | 5.0 |
| ASR per recording (s) | 21.7 | 37.6 | 11.0 |
| one session, 3 recordings (s) | 65.1 | 113.9 | 33.0 |
| ASR time / audio time | 0.36 | 0.63 | 0.18 |
| CPU cores | 10 | 10 | 10 |

## ASR (WER, lower is better)

| | gpu_float16 | float32 | int16 | int8 |
|---|---|---|---|---|
| wer_vs_manual_SFT | 0.2591 | 0.2591 | 0.2591 | 0.2576 |
| wer_vs_manual_PFT | 0.565 | 0.565 | 0.565 | 0.5852 |
| wer_vs_manual_CTD | 0.1445 | 0.1445 | 0.1434 | 0.1414 |
| wer_vs_manual_all | 0.2309 | 0.2309 | 0.2303 | 0.2316 |
| wer_vs_gpu_float16_all | – | 0.001 | 0.0061 | 0.0255 |
| words_vs_manual | 0.9648 | 0.9645 | 0.9639 | 0.9668 |

## Final model (difference from the training features)

| | float32 | int16 | int8 |
|---|---|---|---|
| p_session: mean / max abs diff | 0.0 / 0.0003 | 0.0061 / 0.0803 | 0.0283 / 0.2693 |
| p_SFT: mean / max abs diff | 0.0 / 0.0 | 0.0001 / 0.001 | 0.0033 / 0.0331 |
| p_PFT: mean / max abs diff | 0.0 / 0.0 | 0.0106 / 0.1561 | 0.0642 / 0.7202 |
| p_CTD: mean / max abs diff | 0.0001 / 0.0008 | 0.0026 / 0.0337 | 0.0112 / 0.0545 |
| session decisions flipped at threshold 0.5 (of 15) | 0 | 0 | 0 |
| session decisions flipped at threshold spec85 (of 15) | 0 | 0 | 1 |

## Features: identical to training (%) / mean abs diff

| feature | reference mean | float32 | int16 | int8 |
|---|---|---|---|---|
| t1_n_words | 58.9556 | 97.8% / 0.0222 | 88.9% / 0.1333 | 68.9% / 0.5778 |
| t1_n_fillers | 6.3111 | 100.0% / 0.0 | 93.3% / 0.0667 | 82.2% / 0.3556 |
| t1_filler_rate | 0.0923 | 97.8% / 0.0 | 86.7% / 0.0022 | 62.2% / 0.0126 |
| t1_n_correct | 15.9667 | 100.0% / 0.0 | 93.3% / 0.0667 | 90.0% / 0.1333 |
| t1_n_repetitions | 1.8667 | 100.0% / 0.0 | 100.0% / 0.0 | 93.3% / 0.0667 |
| t1_n_other_words | 5.6 | 100.0% / 0.0 | 83.3% / 0.2 | 76.7% / 0.4667 |
| t1_correct_0_15 | 6.7333 | 100.0% / 0.0 | 93.3% / 0.0667 | 93.3% / 0.0667 |
| t1_correct_15_30 | 3.7333 | 100.0% / 0.0 | 100.0% / 0.0 | 100.0% / 0.0 |
| t1_correct_30_45 | 2.9333 | 100.0% / 0.0 | 100.0% / 0.0 | 96.7% / 0.0667 |
| t1_correct_45_end | 2.5667 | 100.0% / 0.0 | 100.0% / 0.0 | 93.3% / 0.0667 |
| t1_time_to_first_correct_s | 2.7086 | 100.0% / 0.0 | 100.0% / 0.0 | 96.7% / 0.1581 |
| t1_mean_correct_interval_s | 3.7898 | 100.0% / 0.0 | 93.3% / 0.0176 | 90.0% / 0.0522 |
| t1_n_switches | 8.7 | 100.0% / 0.0 | 93.3% / 0.0667 | 90.0% / 0.1333 |
| t1_mean_cluster_size | 1.6737 | 100.0% / 0.0 | 93.3% / 0.0013 | 86.7% / 0.0312 |
| t1_mean_consecutive_similarity | 0.4138 | 3.3% / 0.0 | 3.3% / 0.0017 | 3.3% / 0.0033 |
| t1_n_info_units | 13.7333 | 100.0% / 0.0 | 93.3% / 0.0667 | 73.3% / 0.2667 |
| t1_info_units_per_word | 0.152 | 93.3% / 0.0 | 86.7% / 0.0008 | 40.0% / 0.0041 |
| t1_info_units_per_min | 18.0247 | 100.0% / 0.0 | 93.3% / 0.1144 | 73.3% / 0.3704 |
| t1_mattr | 0.7641 | 93.3% / 0.0003 | 86.7% / 0.0003 | 40.0% / 0.0061 |
| t1_pronoun_ratio | 0.0842 | 93.3% / 0.0 | 86.7% / 0.0003 | 60.0% / 0.0018 |
| t1_informativeness | 0.6823 | 33.3% / 0.0004 | 20.0% / 0.0022 | 13.3% / 0.0072 |
| a2_speech_onset_s | 1.5643 | 100.0% / 0.0 | 100.0% / 0.0 | 100.0% / 0.0 |
| a2_speech_s | 28.327 | 100.0% / 0.0 | 100.0% / 0.0 | 100.0% / 0.0 |
| a2_silence_ratio | 0.5016 | 100.0% / 0.0 | 100.0% / 0.0 | 100.0% / 0.0 |
| a2_n_pauses | 16.2 | 100.0% / 0.0 | 100.0% / 0.0 | 100.0% / 0.0 |
| a2_pauses_per_min | 17.0654 | 100.0% / 0.0 | 100.0% / 0.0 | 100.0% / 0.0 |
| a2_pause_mean_s | 2.3388 | 100.0% / 0.0 | 100.0% / 0.0 | 100.0% / 0.0 |
| a2_pause_median_s | 1.8126 | 100.0% / 0.0 | 100.0% / 0.0 | 100.0% / 0.0 |
| a2_n_long_pauses | 3.4222 | 100.0% / 0.0 | 100.0% / 0.0 | 100.0% / 0.0 |
| a2_speech_rate_wpm | 64.4553 | 97.8% / 0.011 | 88.9% / 0.1318 | 68.9% / 0.6419 |
| a2_articulation_rate_wps | 2.2588 | 97.8% / 0.0002 | 88.9% / 0.0085 | 68.9% / 0.0404 |
