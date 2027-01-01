# Local organizer memory

[ChatGPT's documented Memory controls](https://help.openai.com/en/articles/8590148-memory-in-chatgpt)
are an interaction reference: saved preferences can be reviewed and removed,
and context sources have separate controls. Enfold does not use the ChatGPT
service or try to reproduce its private retrieval implementation.

Enfold stores only user-authored preferences and only uses them when memory
is enabled. It does not mine new memories or train model weights. The
preferences are saved atomically in device-private storage, outside both
Android backup and Enfold's capture ZIP. Turning memory off preserves entries
unless the user explicitly forgets them. The one-draft opt-out excludes both
preferences and related titles. Each draft can receive all eight saved
preferences; entries are capped at 120 characters each. The optional deadline-first
setting stably reorders selected current-source excerpts with explicit deadline
wording. It does not infer dates, add highlights, or alter saved content.

The separate reference option can include up to two relevant pinned **titles**.
It matches only eligible captures in the same personal/work zone, excluding
the active item, empty, private, trashed, excluded and expired items. The
organizer receives this as context for presentation and categorization, not
as source data. A draft can cite only excerpts of the current source; with
memory enabled its title must remain grounded in that source. The UI makes
any included context count visible. This is not a guarantee of category
quality or of exact compliance with any stylistic preference.

Item-level privacy and MCP rights remain under Item access, reachable from either Personalization or Privacy. OCR and its queue
are separate from personalization and remain under Recognition and background
tasks. No new permission, external service, dependency, database migration or
backup schema was added.

## Automatic organization

New locally captured items enter a device-local job journal when the original
is saved. A single in-process dispatcher drains the journal without requiring
a detail screen, and resumes unfinished work when Enfold next starts. It does
not start a foreground service or promise execution while Android has stopped
the process. Existing imports and restored archives do not start inference by
themselves.

Text, URL strings, OCR from images and PDF pages, text-file excerpts and local
WAV transcripts can feed the organizer. URLs are never fetched. The bundled
or already installed pinned speech model supplies Mandarin transcription,
then OpenCC converts its output before the transcript is saved and organized.
Unsupported binaries, unavailable models and missing OCR are not treated as
successful drafts. Generated results stay on device, outside the capture ZIP;
original files and user corrections remain unchanged. Private, excluded,
expired or trashed items do not produce or display a derived draft.
