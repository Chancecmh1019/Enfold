# Source-text search

Open Inbox > Search and turn on **Source text only**. Type a word or phrase,
then open a result to see its **Matching source text** panel. Combined type
filters still apply. In this mode a title, note or filename cannot be a match.
Each matching lane shows the first literal, case-insensitive match, its
content revision, and a half-open UTF-16 range in that exact lane. Raw and
corrected recognition are distinct; a matching raw value is not presented as
the current correction. Original text-file captures are read as a bounded
stream using the immutable asset hash as their revision.

Private, excluded, trashed and malformed records are filtered before lane or
asset reads; this mode never passes results to a model. Ordinary personal
library and Trash search semantics are unchanged. Queries up to 256 UTF-16
units are supported, without transliteration, semantic expansion or historical
revision retrieval. The scan is cancellable and runs in the existing search
worker; there is no Android schema change. No network, models or dependencies
were added.

## Verification

- JVM tests: `./gradlew :androidApp:testDebugUnitTest --tests '*LexicalEvidenceTest'`.
  The tests exercise raw/corrected lanes, supplementary-character and CRLF
  offsets, a real CaptureStore text attachment crossing a read boundary,
  and refusal to load a protected source.
- Optional user-flow smoke on an isolated emulator after building the APK:
  `SOURCE_SEARCH_REVIEW=true python3 scripts/capture-emulator-screenshots.py APK OUTPUT phone`.
  It imports the existing public fixture, searches an OCR-only term through
  the UI, opens the result and checks the exact lane, range and revision.
