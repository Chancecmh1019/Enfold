# Structured organizer audit and measurement contract

## Verified causes

- Before the structured path, OCR used ML Kit's flattened result, and
  RecoveredOrganizer prepared those strings without block geometry.
- The old grammar required between one and four highlights, so it could
  not abstain from interface-only snippets. It had no document type or
  section structure.
- The source date panel parsed each line independently. LocaleParser
  resolves bare relative dates; UI metadata like "image · today" reached it
  without a source-label filter. It must not be treated as a deadline.
- Provisional attachment titles were originally initialized from filenames.
  The visual changes are separate from grammar and model selection.

## Physical baseline supplied by the owner

Nothing A069P, SDK 37, optimized preview, same diagnostic fixture: 749
prompt tokens, 7.5 s prefill (about 100 tok/s), 51 generated tokens at
10.65 tok/s, 15.6 s total. OCR 224 ms. Build options and quantized model
stay pinned for the initial comparison. These are one device's measurements,
not a controlled multi-run or peak-memory result. Generation is now the
larger per-token constraint: at the reported rate, 100 generated tokens
take about 9.4 s, without prefill or queue time.

## Quality fixtures and comparison

The synthetic Taiwan Traditional Chinese set is in
\`scripts/fixtures/organizer-zh-tw.json\`. Preserve source IDs when filtering
or merging; model indexes address the compact processed input and are
mapped back before scoring. Gold labels are for scoring only, never prompts.
Report type accuracy on non-abstention examples, important-line precision
and recall with original source IDs, correct abstention on both positive
and negative cases, invalid JSON/schema outputs, and elapsed time. Report
legacy type as unavailable rather than assuming its five category labels
map to document types.

Use the old organizer as the reference with the same fixture content.
Compare the requested zh-TW and English instructions with greedy decoding,
and one short example as a separate candidate. Lock the settings for any
reported run. A synthetic host run is not a phone measurement, and fixture
geometry is not proof of real camera/OCR behavior.

The redesign must not rewrite originals. Model pack selection and distribution
are separate and must not violate the no-INTERNET constraint or silently
introduce any new manifest permission.

## Deterministic preprocessing calibration

On the 30 authored fixtures, the first gate skipped 1 of 4 interface-only
captures and 0 of 26 useful inputs. Both the first and revised preprocessing
retained all 86 annotated important lines. Revising exact compound UI labels
and allowing an all-fragment screenshot to abstain increased the observed
skip result to 4/4, still with 0/26 false skips. This is calibration on the
same fixture set, not held-out accuracy. The separately frozen model
comparison uses the initial gate; do not merge their counts into one result.

Four standalone Kotlin/JUnit tests passed on the JVM (with the app source,
real JSON and OpenCC dependencies and generated resource identifiers).
The Android arm64 JNI translation unit compiled with the pinned NDK. Neither
test executes ML Kit image recognition or the Compose screens.
