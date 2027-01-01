# Organizer recovery checks

The screenshot showed an indeterminate progress indicator and a cancel
action. It did not establish whether inference had failed or was still
running. The updated UI distinguishes queueing, model loading, and drafting.
A draft rejected by validation is not presented as a success.

Host check: the pinned ReAligned ARM64-preview GGUF file was used unmodified
with the same JNI organizer compiled for a Linux CPU. The stock sampler,
quantized checkpoint and Java/Kotlin decoding path were retained; the test
harness did not load Android UI or use a remote model.

| Synthetic Taiwanese Chinese fixture | Prior native output | Revised total | Valid source excerpts |
| --- | --- | ---: | ---: |
| Settings headings and their descriptions | Valid JSON, 8.59 s | 7.53 s | 4 |
| Meeting date, exact time, copies and a no-send instruction | Valid JSON, 8.67 s | 9.17 s | 3 |
| Rescheduled date, amounts and cancellation | Valid JSON, 7.72 s | 8.23 s | 3 |
| Single-line no-send instruction | Not run on the prior version | 5.91 s | 1 |

The revised engine also emitted the model-ready callback in all four cases
(0.73–1.17 s on this host). These single runs do not establish a speedup.
The model proposed the Work category for all four cases, including the
settings document; category quality remains unverified. The UI shows it as a
suggestion. The verbatim excerpts are selected by bounded source indexes.

Not tested: real-phone model load, thermal limits, end-to-end device timing,
or how the organizer handles arbitrary OCR. Existing saved notes are not
removed by hiding the detail note editor.
