# Portable release workflow integration

These paths port the user-facing Android part of draft #20 without replacing the newer release settings, attachment review, language, model delivery, recorder, or permissions behavior.

| Workflow | Reachable path | Output or permission boundary |
| --- | --- | --- |
| Exact source search | Inbox > Search > Source text only | Shows verbatim matching ranges and the current source revision. Stale or privacy-invalidated results are not displayed. |
| Reviewed tables | Eligible item > Reviewed table | Approve individual cited values before saving. CSV and Markdown require a current saved revision and explicit Android document destination. |
| Restore comparison | Settings > Backup and export > Import backup | Shows aggregate collision classes. A matching record ID still never replaces local data. Protected or excluded content is not compared. |
| Collection rules | Settings > Review collection rules | Preview cannot write. Explicit confirmation rereads content and scope before applying an eligible local collection rule. |
| Source consent | Settings > Memory and personalization | Cross-item organization uses only opted-in kinds of pinned source and rechecks live scope; no ordinary library permission is broadened. |
| PDF OCR | Existing recognition queue | Completed pages are checkpointed locally; invalidated or stale work cannot publish under a newer lease. |
| Speech | Voice detail > Transcribe offline, when the installed profile provides speech | Timed evidence is distinct from editable transcript text. Revisions retain user corrections; playback coordinates do not become searchable words. |

The review state introduced here is local to the device unless explicitly exported. Capture, database, and backup versions are unchanged. No new data is sent over the network by these workflows.

The bundled disposable AOSP verification exercises duplicate restore, a non-applying rule preview, confirmed collection membership, reviewed CSV export to the system picker, and exact search offsets. A passing emulator script does not establish accuracy on arbitrary source text, reliable microphone behavior on every device, or Play delivery compatibility.
