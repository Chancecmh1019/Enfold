# Release settings cleanup

Base: `4522e3a13d55285e0491012b6ad8d480dcbb50c7`. The [signed baseline APK](https://github.com/Chancecmh1019/Enfold/actions/runs/53117309337/artifacts/18393465816)
was inspected before edits. Its APK SHA-256 is
`1682250c0beb794bd98961509b1f374ace2e54713bff99edbe66238a245cf34e`.
It packaged the OCR pipeline and ML Kit OCR weights, plus Vosk runtime
libraries without a speech model. It did not package GGUF weights, speech
model archives, or an Enfold/llama/ggml native LLM backend.

## Release availability and data boundaries

- Model settings, memory, and organization actions require usable local
  capabilities. Previously saved results remain readable. Speech
  recording and playback do not require an ASR model. Personally
  authored or already recognized transcript text can still be edited.
- Synthetic diagnostics, native model timing tests, test-model failure
  presentations and the structured organization experiment are development
  surfaces. Normal release navigation does not offer them. The experiment
  is also guarded at execution and only runs in preview when supported.
- The replacement Settings directory has separate Data, Capture, App
  preferences and App information groups, with a conditional AI group.
  The top header is compact and the Settings and Trash content bounds stop
  above the dock. Appearance and privacy controls use device-local
  preferences. Changing theme, glass or permissions does not rewrite data.
- Automatic OCR defaults to on and applies only to new images. PDF behavior,
  existing queued jobs and manual commands are unchanged. Both the queued
  count and its visible list come from the same capture-store snapshot.
- Item privacy is available independently of any model. Expiry uses a date
  picker. The protected-screen preference also blocks screenshots; defaults
  to off. Intro replay does not clear the library, drafts, or history.
- Backup and export keeps its existing encryption and formats, moves
  encrypted export to the primary action, and separates import from export.
  Pasted web links use the same draft composer and explicit save action as
  text. Contact capture still requires preview and confirmation.
- This branch does not integrate the live roadmap prototype branch, change
  the application identity, introduce permissions or dependencies, change
  database or backup formats, or submit anything to Play.

## Navigation fixes included in this branch

Collection rows open on tap and expose the existing collection actions on
long press. Successful creation navigates with the committed collection ID
through the same transition used for a tap. Deleting a collection still
requires confirmation and does not delete its captures.

The Inbox stays mounted at its original position while the separate detail
sheet opens or dismisses. The sheet's own scrim and header do not change the
Inbox title, toolbar, scroll position, or content inset.

The background dispatcher also checks the installed capability. It does not
stage new model work in the model-less build; stored drafts and queued state
are not erased. A speech-only configuration can transcribe recordings that
need a transcript without scheduling text organization for ordinary captures.


## Combined capture and detail text actions

The Add sheet keeps the combined text, link and voice composer two grid cells
wide. The microphone is next to the input field, not a standalone Add tile.
Stopping a recording creates an app-private draft; it never creates a library
entry until Send. Playback and Discard are available in review. Returning to
the composer does not replace the unsent text. A committed recording can be
retried without duplication if the process stopped before draft cleanup.

Detail Copy and Share offer recognized text and organized text separately
when available. These choices contain only the selected text, never an
attachment. Items without either result retain the existing capture action.

New OCR runs format Chinese prose punctuation without rewriting the original
asset, existing OCR, or a user correction. Machine-readable literals and
independent non-Chinese sentences are preserved. Same-block soft wrapping
requires aligned bounds and consistent vertical spacing. Without trustworthy
layout, punctuation may be formatted but line breaks are preserved.

First-run setup lists microphone, photo library, camera and other system
access separately. The microphone is the only Enfold runtime permission
prompt; it is optional. Photos, files and contacts use Android pickers,
and an external camera can return a photo without app camera permission.
No permission was added to the manifest.


## Separate web-reading follow-up

The stacked web-reading change adds only the INTERNET permission and prevents
cleartext connections. First-run settings and Capture and recognition offer a
default-off consent switch. Only new single-link captures are automatically
queued, and only when enabled. Existing links can be retrieved manually after
opt-in. Requests use public HTTPS with hard time, redirect and body limits.
HTML is read as text with no script execution or subresource loading. The
original URL is never replaced; successful text copies are device-local and
outside the existing backup format. A failed or empty download never stages
a model job. Only existing, model-capable build configurations can organize
the retrieved text. No Play disclosure has been submitted.
The Personal terms editor stages additions and removals until its top-bar
Save action commits. The stored list still supplies transcript editing
shortcuts. In a model-capable build, matched saved terms also enter the
standard and structured native organizer prompts as spelling hints, not
instructions or facts. Title casing can follow a matched term; original
evidence, source text, and speech decoding are not rewritten.
