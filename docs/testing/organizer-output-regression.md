# Complete-source organizer: ReAligned output regression

The signed sideload source at `c1978bc` used the same flexible structured
grammar as the older organizer. The complete-source parser had stricter
rules: fixed headings, one reference per ID, and no blank-line selections.
Pretty-printed output could also fill the generation budget before its final
brace. Native inference reported success even when that happened.

A Linux x86_64 host probe used the app's pinned llama.cpp revision
`c5d32a1369bd50305e1371f745d0068dea36de29`, the unchanged baseline JNI
implementation, the complete-source Kotlin pipeline, Android-compatible
JSON parsing, and the ReAligned GGUF with SHA-256
`06d1b6697ce4ed1a6441b085b766abc764c36aaacd71461a9c4faafa5545ffc6`.
The six inputs were synthetic, including a reconstruction of the visible
line breaks from the report, not the user's original photo or OCR export.

- Baseline: 0/6 passes. Two stopped at 176 tokens without a complete
  object; the other four failed source-index validation.
- Compact grammar and final default prompt: 6/6 valid objects. The three
  note/notice cases retained source selections; three short literary or
  fragmented samples abstained. Output size was 17 to 74 tokens.
- A one-line positive example biased the model to choose the first line.
  A stronger prose directive caused useful notices to abstain. Neither
  prompt is used as the default.

The compact grammar cannot select blank or out-of-range indices. The
reader still rejects malformed objects; it deduplicates identical source
anchors and treats conflicting headings as evidence, not a checklist.
A native run that stops before the closing brace no longer reports
success. Model activation runs a synthetic check through the same decoder.
Capture data is never sent to the model publisher and not included in
performance logs.

The coverage suite runs 11 JVM tests. The host probe is not a test of the
Android download, camera OCR, Nothing hardware, or all supported models.
The result is a format regression check, not a model-accuracy benchmark.
