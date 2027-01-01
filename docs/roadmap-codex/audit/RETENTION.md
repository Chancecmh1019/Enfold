# I11. Current offline data flows and retention

Scope reviewed at e74e217. These are local contracts for Enfold 0.0.1 (1). No online API, refresh token, delegated account authorization or provider deletion is implemented. Sending apps control how much they share. Importing a screenshot cannot recover a full message history. Providers' own policies and retention periods are unverified.

| IDs and source | Authorized input and local derivative | External handoff and revocation boundary |
|---|---|---|
| I01, I09 Android share, picker, camera | Selected text, links or file bytes, optional OCR, corrections and user notes | Temporary grants do not govern the saved copy. Sharing an original requires a user-selected receiver. |
| I03 Gmail | Only manually shared text, file or screenshot. No mailbox identity or headers inferred. | No Google scope to revoke. Original mail and sent copies remain under the account. |
| I04 Outlook and Microsoft 365 | Manual selected text, file or screenshot. No tenant index. | No Graph connection. No provider-side change on local deletion. |
| I05 messaging, I06 SMS and RCS | Explicit share or paste. Screenshots use ordinary OCR. No message listener, conversation sync or contact history. | Stop sharing to stop intake. Removing a local copy never retracts messages. |
| I02 calendar | Local reviewed draft and original source. No calendar readback. | Confirm the payload before the external editor. Cancel or remove any saved event in the calendar. |
| I07 Drive, OneDrive, Dropbox, Box and WebDAV-backed Files | Selected backup document via SAF. Local restore preview precedes new records. | Destination controls independent copies, sync and trash. Revoke file access separately from deleting external backups. |
| I08 tasks and note apps | Manual Markdown or explicit handoff. No account-level history or automatic reconciliation. | Remove exported files at the destination. Imported downstream copies have independent lifetimes. |
| I09 maps, contacts, feeds | Edited query, selected phone number or user-chosen document. No continuous location, browser history, polling or contacts scan. | User decides whether to send a query to a handler. Handler logs and copies remain external. |
| I10 GitHub, Slack, Teams and Discord | Manual text or file only. No workspace credentials, repository enumeration or channel history. | No app-managed workspace membership or server delete permission. |
| MCP-01 and MCP-02 | User-approved snippets and IDs in a local plaintext scope. No original binary or full-library grant. | One-hour authorization and 120-message process bound. Revoke the scope and remove plaintext exports independently. Already returned results cannot be recalled. |

Android captures, corrections and stored history remain through Trash until permanent deletion. Referenced bytes can outlive one deleted row if shared. Analysis settings do not erase historical exports. No provider audit log is supplied by manual imports. Local review history and desktop operation counts are narrower than provider audit trails. Do not record contents or account identifiers in diagnostics.

Before any API path, establish the exact provider and policy revision, new scopes, retention and audit duration, encryption, explicit disconnect, provider-side revocation and optional separate local removal. Delete-at-source requires its own owner and user authorization. A new approval for one provider does not grant access to others.
