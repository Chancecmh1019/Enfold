# Enfold Android specification

Enfold is an offline-first personal inbox. Capture preserves the original before
any future enrichment. The Android application uses a Kotlin Multiplatform library. A separate Python desktop viewer reads explicitly selected snapshots. There is no direct network access, account, generative AI or automatic sync.

The app uses package `com.enfold.studio`, version 0.0.1 (1), minimum SDK 26,
target SDK 36, and compile SDK 37.1. The English and Taiwanese Traditional
Chinese UI must have the same controls and states, including system dark mode
and dynamic colors on supported devices.

## Acceptance contract

- Share text, URLs, images and PDF documents through Android SEND and
  SEND_MULTIPLE; use the same capture operation for in-app text, photo and file
  pickers. Consume incoming content URI grants immediately.
- Stream assets into temporary files, hash with SHA-256, flush buffers, then
  atomically move to content-addressed private storage before committing a
  database transaction. Confirm only after commit. Preserve independent records
  for duplicate assets. Clean abandoned temporary files on app startup.
- Show an inbox sorted newest first. Display capture type, source, timestamp
  and original content. Titles and notes are edits, not changes to originals.
- Index title, note, text and filename with Unicode bigrams. Verify exact
  substring matches after index lookup and provide a one-character fallback.
- Trash retains the record and its asset reference. Restore is reversible;
  permanent deletion only reclaims assets that no remaining capture needs.
- Backups use a versioned ZIP manifest, JSON Lines records and original assets.
  Bound individual asset and record sizes, reject unsafe entry names, and
  verify hashes before committing. Skip pre-existing record IDs and count them
  separately. Never overwrite local captures.
- Verify interrupted save, export/import, Traditional Chinese search, and
  deletion of shared assets. Build a debug APK, run lint, and check 16 KB
  alignment. Run a device smoke pass only when a working device is available.

## Official build references

- [Compose Multiplatform 1.13](https://kotlinlang.org/docs/multiplatform/whats-new-compose-113.html)
- [Kotlin 2.4.20](https://kotlinlang.org/docs/whatsnew2420.html)
- [Kotlin compatibility](https://kotlinlang.org/docs/multiplatform-compatibility-guide.html)
- [Android KMP library plugin](https://developer.android.com/kotlin/multiplatform/plugin)
- [Room 3](https://developer.android.com/jetpack/androidx/releases/room3)
- [16 KB APK compatibility](https://developer.android.com/guide/practices/page-sizes)

## Storage and archive format

- Capture rows are independent UUIDs. Assets are stored under a lower-case SHA-256
  filename in app-private storage. The capture source describes the intake
  channel (share sheet, manual entry, photo picker, system camera, or file picker), not a
  purported sender identity. Backup and original-file output use the system
  document picker.
- The original format accepts exactly one `manifest.json`, one `records.jsonl`, and
  `assets/<sha256>` entries that are referenced by the records. V1 includes
  trashed records. Plain ZIP backups are not encrypted. Export and import do not cap
  the size of a collection or the number of captures. Export queries pages and
  writes JSONL line by line; import validates and stages records on disk, then
  inserts batches in one database transaction. Import checks free space while
  staging, still enforces the capture limit of 64 MiB per asset, and rejects
  duplicate entries, duplicate IDs within the ZIP, and checksum mismatches.
- Text beyond 32,768 UTF-16 units is captured as a UTF-8 .txt file from either
  the share sheet or the text dialog; ordinary text remains indexed inline.
  The text dialog retains its draft until the save commits. The Quick Settings
  tile opens the same dialog and requires device unlock when locked.
- The JVM tests exercise actual filesystem operations and ZIP bytes, with a
  substitute database interface. They do not establish Android share grants,
  Room/SQLite behavior on a device, or device-specific dynamic colors.

Android cloud backup and device transfer are excluded by policy. The supported
manual formats and backward-compatibility rules are described below.

## M2: offline text recognition and release signing

- The app version remains `0.0.1` (code `1`). Main and manual runs on main publish a
  non-debuggable APK signed by the owner-provided PKCS#12 release key. Pull requests
  and local builds never require signing credentials.
- Oversized text shares and drafts retain the full UTF-8 original in a readable,
  searchable attachment. Text drafts are stored in a private atomic file rather than
  a size-limited activity state bundle.
- The model is the bundled ML Kit Chinese recognizer, which also recognizes Latin
  script. Images and PDFs are processed after the capture commits. PDFs are rendered
  a page at a time. Enfold requests neither Internet nor network-state access.
- Queued OCR work resides in the database. Reopening the app after process death
  retries pending files from the beginning; Enfold does not claim execution while
  its process is absent. Cancellation stops the job between recognitions and
  invalidates any late result. Failures preserve the original.
- Machine-recognized text and user corrections are separate. Search uses the
  corrected text when present. Re-running updates only the machine text.
- Room migrates schema 1 to 2 without dropping captures or their index. Backup
  version 2 includes extracted text and corrections; version 1 backups can still be
  imported. Local job state is not imported, and duplicates are never overwritten.

## M2.1: device layouts, OCR recovery, and Play artifacts

- Draft writes run through one process-wide debounced writer. The lifecycle
  requests an immediate flush on backgrounding. An abrupt kill before a write
  finishes can still lose changes that were never committed to disk.
- Each OCR attempt is recorded before decoding. At restart a pending job with
  two unfinished attempts becomes failed; manual retry resets the counter.
  Caught allocation failures stop only that job. The library-wide recognition
  action queues eligible unprocessed captures, excluding Trash.
- PDF OCR retains a searchable and exportable prefix up to the text limit,
  marked partial. Room schema 3 adds recovery and partial markers without
  clearing data. Backup format 2 adds an optional partial flag and still
  reads older backups.
- Compact and medium windows use one pane; expanded windows place inbox and
  detail side by side. Each pane scrolls. Separating fold bounds and IME/system
  insets constrain the interactive area. Tab navigation and mouse clicks are
  supported; Control+F opens search and Control+N opens text capture.
- CI signs an APK and AAB with the pinned release certificate. Play readiness,
  listing copy, disclosures and owner-only signing steps live in [docs/play](play).

## M2.2: permanent window and typography rules

- Choose navigation and pane arrangement from the current window size, not
  the device model or a scaled phone layout. Update it when the window
  rotates, folds or resizes. Compact width (below 600 dp) uses one pane and
  bottom navigation. Medium (600–839 dp) uses a rail and two capture columns
  when space permits, or list/detail across usable hinge panes. Expanded
  (840 dp and above) uses a rail and width-bounded list/detail when there
  is room. Keep interactive content clear of separating hinges and use
  reduced-height headers and rail in short landscape windows.
- The M2.2 destinations were Inbox, Trash and Settings. Settings exposes
  ZIP export, ZIP import and the bundled privacy policy. Keep capture
  selection, inbox/trash scroll positions and unsaved detail edits when
  changing layout.
- Always use one central Noto Serif typography definition for app-drawn
  text, including dialogs, inputs, controls and user content. Use local
  Noto Serif for Latin and regional Noto Serif TC glyphs for Traditional
  Chinese. Each future UI language must ship the appropriate Noto Serif
  variant and its license before support is enabled. This supersedes Noto
  Sans TC. Never download fonts at runtime. Keep the platform's emoji
  rendering and allow the system to supply genuinely missing glyphs.
  Android-owned launchers, tiles, share sheets, file pickers and similar
  surfaces are outside the app typography contract.
- Keep manual collections and richer inbox timeline work in M3. Trash
  retains captures until the user restores or permanently deletes them.
  M2.2 introduces no automatic purge or retention change.
- Visual verification uses the manual CI screenshot workflow after
  development, not a new automated test suite. A screenshot on an emulator
  is distinct from a physical foldable, API 26, or ChromeOS test.

### M2.3 visual system

The Inbox is a type-filterable staggered card wall. Compact widths use a
floating destination dock and an Add action; medium and expanded widths
retain the rail, with a bounded detail pane at expanded widths. Existing
text, photo, file, and backup-import entry points are collected into a
modal Add sheet. Cards and full-size previews come from local originals:
image thumbnails, PDF page one, URL host, and local text or OCR excerpts.
No remote link previews are requested. Preview decoding is off the UI
thread, bounded, and cached in memory without writing derivative assets.

The app defaults to the central Enfold light/dark brand palettes. Android
12+ dynamic colors are opt-in under Settings. Corners, spacing, and the
bundled Noto Serif typography are shared across surfaces. Detail title,
note, and OCR correction edits use debounced commits to the existing editors. Clipboard
copy uses the effective OCR text and does not alter it. Feedback is
transient; a new status is not permanent page content. Neither the Room
schema, capture format, nor backup format changes in M2.3.

## M3: capture, collections and portable backups

- **Permanent rule: no emoji in anything the project produces.** This covers
  chat and reports, interface strings, code and comments, commits, documentation,
  sample content, fixtures and screenshots. Use vector icons for UI controls.
  Never remove, replace or normalize emoji in user-saved content; render them
  with the platform's glyphs when needed.
- Manual collections contain references to captures. A collection can be
  renamed or deleted without editing or deleting its captures. Hidden Trashed
  captures keep their membership until permanent deletion; restoring a capture
  brings it back to its collections. Inbox Cards and Timeline share the search
  and type filters; Timeline groups by local calendar date.
- The system camera receives a narrowly scoped output URI, not access to the
  library. Enfold requests no camera permission and stores the original through
  the same capture operation before OCR. Sharing out sends only the selected
  capture's original text or original file through Android's Sharesheet. Access
  to a shared file is read-only, and another app can keep what the user shares.
- Launcher shortcuts open New text and New photo. A first-run introduction is
  skippable and has no permission prompts. Direct capture entry points do not
  require finishing the introduction. Expanded unfolded windows use the full
  available grid area until a detail selection is made.
- Room migrates 3 to 4 with a collection table and cascading membership foreign
  keys; no destructive fallback. ZIP schema 3 adds `collections.jsonl` with
  `id`, `name` and `collection-items.jsonl` with `collectionId`, `captureId`.
  References must point to records in the ZIP. Import remains compatible with
  ZIP versions 1 and 2; existing capture and collection IDs are not overwritten.
  Membership from the archive is applied to newly imported collections.
- The optional `.enfold` envelope wraps the same ZIP format. Version 1 uses
  magic `ENFOLDBK`, version byte `1`, a random 16-byte salt, JCA
  PBKDF2-HMAC-SHA256 (600,000 iterations, 32-byte key), and
  [Tink AES-256-GCM-HKDF Streaming](https://developers.google.com/tink/streaming-aead/aes_gcm_hkdf_streaming)
  with 64 KiB ciphertext segments and the outer header as associated data.
  Decryption authenticates through EOF in private temporary storage before
  starting import. Restoring can require room for both the temporary ZIP and
  staged assets. If the password is lost, the archive cannot be recovered.
  The unencrypted ZIP option remains available. Encryption protects exported
  backups, not the live database, or captures shared with other apps.

## M3.1: capture shortcuts and backup review

- The home screen widget only launches the existing text or camera entry point;
  it never reads or shows saved content. The HTTP(S) VIEW intake is intended
  for explicitly targeted links, does not request the browser role and stores
  only the received address after confirmation; no page is opened or fetched.
- The existing backup format supports the entire library, selected item IDs,
  or one collection with its active members. Selection and collection exports
  can be plain or password-encrypted. Single-item/selection exports do not
  include membership metadata.
- Restore first stages and validates the chosen archive (including decrypted
  data) privately. The preview shows counts, duplicate IDs and uncompressed
  size before any live write. Cancel discards staging; confirm imports the
  staged snapshot and checks current duplicates again. Older backups remain
  supported without changing the database or archive versions.
- Settings reports byte sizes for unique originals, database/search index and
  temporary files, plus available device space. It is read-only; no new cleanup
  can delete originals.

## Review branch upgrade

Room 4 to 5 adds per-capture review JSON and a non-null excluded flag. Room 6
takes OCR version history and action audit entries out of the bounded review
JSON. The 5-to-6 migration preserves the embedded entries; corrections append
at most one earlier value per edit session rather than per autosave.
ZIP 5 includes the separate histories in `ocr-versions.jsonl` and `review-audit.jsonl`. Imports still accept ZIP 1 through 4
and move the embedded entries on import. Backup is separate from the
database migration; take a verified pre-upgrade backup. Older Android builds
cannot open a Room 6 database or import a ZIP 5 archive. The desktop snapshot
reader accepts plaintext ZIP 4–6. It projects only explicitly opted-in,
non-private, active records from a selected collection. It does not read
attachments, history, or encrypted archives and does not expand MCP scope.

An excluded record cannot start new OCR. Setting it invalidates an active
ticket. Exclusion cannot undo recognition already performed. Privacy zones are
processing controls, not separate encrypted storage. The original remains in
the inbox and manual backups. Plain outputs can be read by their recipient.
Dates are relative to the source capture day. Several distinct dates or times
are not prefilled. A contextual month and day with no year is labelled inferred
and needs confirmation. Recheck zone, recurrence and duplicates in the
receiving calendar.

Conflict suggestions use all eligible captures, independent of the current
search. Enfold records a handoff only if Android accepted the open request;
this does not prove a calendar entry was saved. A prior identical handoff
warns before opening again. Enfold does not read calendar events or require
calendar permissions.

## Voice

Foreground activity only. A configuration change does not send the
microphone stop signal; leaving the app still does. AudioRecord writes
PCM16 mono WAV at 16 kHz,
capped at 20 minutes. Failed saves retain a recoverable app-private draft.
The capture uses existing file records. Choose a trusted Vosk model ZIP with
a digest obtained independently. Under Settings enter its identity, license
and SHA-256, then choose it in SAF. In a saved recording select the matching
digest. Extraction is temporary and bounded to 1 GiB. Only native Enfold
WAV layout is supported for transcription. Recognition text and edited
transcript are separate review fields. No IME, model, or Internet access.
Recognition and unsaved transcript drafts belong to the activity ViewModel,
not the detail composition. A draft survives navigation and configuration
changes while the ViewModel lives, not process death. Recognition patches
only its own fields in the latest eligible capture, preserving newer review
changes and manual transcript corrections. Trashing or excluding the item
before completion prevents the recognition write. Taiwanese accuracy, device
recording and native recognition remain unverified.

The active transcript participates in the search index. The original audio
and recognition remain separate. Reference offsets in Android comparisons
are inclusive UTF-16 ranges. CSV includes the source ID. Only single matches
are proposed. The user can clear ambiguous values before exporting.
Daily focus checks on active library refresh using the local clock. It can
show one count per day in the app with no notification permission.

### On-device organizer pipeline

Save the original first. Use captured text or a URL as-is for extraction,
wait for OCR on images and PDFs, and wait for a transcript on supported
audio. Read supported text attachments locally. Do not fetch page content
or claim to analyze binary files without an installed extractor.
Before inference, normalize the working copy of Chinese prose to Taiwanese
Traditional Chinese and full-width punctuation; preserve URLs, email,
inline code and numeric literals as machine-readable data. Original text,
OCR, and transcript records remain untouched by this formatting step.
Use the app language for the generated title. Original evidence is selected
by index, not written by the model.

Allow at most two concurrent jobs on devices with at least four logical
cores, 5 GiB of system-reported total RAM, and 2 GiB of available RAM
when starting work, with no low-memory signal. Otherwise serialize heavy
work. Allow only one text generation at a time; the second lane may extract
text through OCR or speech recognition. Time limits count processing, not
waiting to acquire a lane. Drafts and source excerpts are labeled separately.

Scan up to 24,000 characters for source excerpts, but send only up to eight
distinct excerpts or 720 source characters. Keep explicit deadlines and
prohibitions ahead of general excerpts when selecting what fits, then emit
the selected excerpts in source order. Mark the result partial whenever a
cap omits unique source content. The model may still select only some
highlights from its input, and the result is not proof of a missing deadline.


Tap the recognized-text preview to expand or collapse it without changing
the independent OCR editor. Generated organization uses a static, decorative
skeleton and a spoken stage label rather than an indeterminate progress bar.
A standalone inferred source-date label is not shown; structured timelines
and verified calendar actions use their existing rules.

An explicit Save creates one device-local text revision without rewriting OCR,
the original capture, the evidence, or model output. The history view compares
saved revisions and the text before the first edit. Regeneration leaves saved
text intact. Copy, share, and the organization Markdown action use the saved
text when available. The original content and structured evidence remain
separate. These edits and their history are not included in the existing ZIP
backup; permanent capture deletion removes the corresponding local history.


## Offline queue, source export, and calendar handoff

- Settings > Text recognition can pause future OCR starts. An already-claimed
  OCR item may finish; its original, retry count and ticket are not changed by
  pausing. This preference is device-local and intentionally not in a backup.
- Settings > Library offers Source evidence CSV. Each row identifies its
  capture, optional original asset, source lane, UTF-8 SHA-256 of that entire
  lane, and half-open UTF-16 range before spreadsheet-safety escaping. OCR
  and transcript corrections are distinct from recognition results. The export
  excludes Private, excluded and trashed captures. It reads saved text rather
  than opening original files and does not export generated drafts.
- Calendar review uses a saved event's time zone instead of silently replacing
  it after travel. Invalid times, including daylight saving gaps and overlaps,
  are not normalized. Conflict hints compare start instants and all-day civil
  dates in the device's display zone; weekly checks have an eight-week bound
  from the later first date. Duration and the external calendar are not read.
  A handoff to the external editor is not proof of a saved calendar event.

### Local reminders

Capture reminders are opt-in and use the same permission control in first-run
setup and Settings. Explicit requests in the capture's reminder editor are the
only text input that can schedule a reminder. Capture content and local model
outputs cannot schedule anything. See [local reminders](REMINDERS.md) for
persistence, Android permission behavior and verification limits.


### Settings chrome

The Settings index shares the primary collapsing header with Inbox and Collections. On compact screens the list scrolls behind the floating three-tab dock, with enough end padding to leave the last row unobstructed. The adjacent rotating action is About on Settings; it opens the existing About sheet with Privacy and Licenses. The Settings directory does not repeat the About entry, and the sheet also offers first-run replay. Trash does not gain an About action.
