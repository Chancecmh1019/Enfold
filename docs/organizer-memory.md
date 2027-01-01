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
