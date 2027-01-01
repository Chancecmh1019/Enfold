# PDF text recognition restart checkpoints

The serial OCR worker claims the existing database ticket, incrementing the
durable attempt number before doing work. For a PDF it can resume after the
last fully recognized page. Image recognition remains a single native call.
A checkpoint is private, bounded by the OCR text limit and bound to the
capture ID, OCR ticket, immutable asset hash and PDF page count. It is
written to a temporary file, synced, and atomically replaced. If its file is
missing, invalid or unwritable, recognition can still finish from the source.

Every page commit and final result checks the current lease. A late result
from a previous attempt, a revoked scope, or a prior trash/restore generation
is discarded. Pause still lets a claimed item finish. Pending items,
retry semantics, originals, corrections, backups and the Room schema are
unchanged. No text in an unfinished checkpoint is shown or exported.

The JVM tests use the production PDF page loop with a controlled page reader.
They simulate interruption between pages, reopening the store, rejection of a
previous attempt, duplicate completion, trash/restore, revoking access, and
checkpoint cleanup. Android process kill, PDF rendering, ML Kit, external
power-loss behavior and physical-device behavior require Android testing.
This change does not add generic cross-engine slots, power/storage budgets,
backoff scheduling, or mid-inference model checkpoints.

The organizer already stores a completed transcription in Room; restarting
a later organization attempt does not re-transcribe a nonblank transcript.
Terminal organizer output now rechecks eligibility and its exact source under
the same store lock that protects edits and revocation. A source change
requeues work rather than publishing the old result; a replacement job's
ticket is not overwritten, and an edit made during a run is not silently
discarded. The host check covers the current-row publication boundary, not
the Android dispatcher, ASR, model execution or crash recovery.
