# Structured organizer: 30-case development results

**Decision:** Keep the source hygiene and abstention rules for the preview.
Do not make grouped model output the default. Keep it opt-in for UI and
failure inspection. Do not choose a Play model or enable distribution yet.

| Frozen arm | Valid / calls | Type correct / 26 | Important-line precision | Important-line recall | Correct abstention / 4 | False abstention / 26 | Median host model call | Sum of host example times |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Legacy | 30/30 | Not applicable | 52.9% | 84.9% | 0 | 0 | 10.54 s | 344.52 s |
| Chinese | 13/29 | 4 | 77.8% | 32.6% | 2 | 2 | 20.92 s | 621.71 s |
| English | 5/29 | 2 | 100.0% (3 selections) | 3.5% | 2 | 3 | 13.76 s | 408.60 s |
| Chinese + one example | 29/29 | 6 | 72.4% | 24.4% | 1 | 0 | 6.12 s | 191.11 s |

Thirty synthetic zh-TW fixtures, 120 paired rows. All four arms used
greedy decoding and hash-verified ReAligned Q4_K_M with three threads.
The three structured arms share the original gate, which skips one case.
Invalid structured outputs (Chinese 16, English 24, Chinese + example 0)
are counted as misses for recall, not correct abstentions. Legacy work/study
categories were not relabeled as document types. The sums are accumulated
per-case durations across parallel CPU-pinned host shards, not serial
wall-clock throughput. Phone results are kept separately.

- The selected example shortened successful Chinese outputs from a median
  122 generated tokens to 22. It improved format compliance but reproduced
  the example's narrow selection pattern, missing about three-quarters of
  the expected evidence. Do not choose it for its speed or valid JSON rate.
- The initial deterministic filter retained 86 of 86 important source IDs
  but abstained on only 1 of 4 UI-only cases. A later rule revision retained
  86 of 86 and skipped 4 of 4 UI-only cases with 0 of 26 useful cases skipped
  on the **same** authored development set. This is post-calibration, not an
  independent validation set, and the four-arm inference was not rerun.
- Source selection, section rendering and post-edits use one structured
  tree. No finding automatically creates a calendar event or rewrites
  the capture. The live APK may produce different results because it uses
  the revised gate, Android JSON, Android inference and real OCR.
- An x86 host prefix probe restored a 21.8 MB state for 128 of 210 tokens,
  reproduced logits, and reduced shared-host prefill from a median
  1,626 ms to 648 ms including restore for a single synthetic input. This
  does not establish a mobile benefit; the app does not enable the cache.

Source: [paired JSONL](../../scripts/organizer-benchmark/realigned.jsonl) and
[summary](../../scripts/organizer-benchmark/realigned.summary.json).
Reproduction and provenance: [host harness](../../scripts/organizer-benchmark/README.md).
The 30 cases are development samples, not a held-out set. No model weights
or private captures are tracked.

## Host 3 versus 4 threads

An isolated micro-run used the same three prompts, the same one-example
arm and CPU affinity, running 3 threads first then 4 threads. Median prefill
was 139.44 versus 190.98 tokens/s; generation was 15.04 versus 17.36 tokens/s;
native total 4.245 versus 3.434 seconds. The same source IDs were selected,
but one case's heading changed from place to time. This is exploratory host
data, not bit-identical output and not evidence to change the phone default.
See [thread summary](../../scripts/organizer-benchmark/thread-summary.jsonl).
