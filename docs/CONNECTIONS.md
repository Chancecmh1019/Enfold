# Manual integrations and future setup

| ID | Current path and data | Future owner steps |
|---|---|---|
| I01, I03–06, I10 | Share selected files or text, copy where sharing is unavailable. No message history. | For Gmail register separate clients and redirects, justify minimal scopes and complete restricted-scope review. For Outlook and Teams choose tenant and delegated Graph scopes and obtain admin consent. Review workspace policies per provider. No listener or SMS path. |
| I02, I08 | Review event fields before opening Calendar. Use Markdown export for a selected notes directory. | Verify edits, calendar identity, duplicates and recurrence in destination. Approve provider scopes separately. |
| I07 | Choose an encrypted backup in SAF. The chosen provider can synchronize it. | Configure provider in Android Files. Keep password elsewhere. Use a new filename and check a restore before retiring copies. |
| I09 | System phone-number picker previews one selection. Maps receives only edited query after confirmation. Share a URL or select a saved feed as a file. | Check picker grants and receiving apps on each device. No feed polling. |
| I11–12, AI-09 | No network client or account. | Register exact callback URIs, system browser authorization code with PKCE, validate state, nonce and redirect, isolate vaults per account, preview derivative data, retention and cost before transfers. Test disconnect, token revocation, local removal and provider deletion independently. |

Manual copies and derived reviews remain until permanent deletion, including
the intermediate Trash state. Provider copies and exported files have separate
retention. Disconnecting a Files provider cannot remove an existing export.
Do not put keys or credentials in the application, repo or support logs.

## Desktop MCP

On Android, open **Settings > Data > Desktop MCP**, select a collection, and
review the exact excerpt projection before saving. The phone rechecks the
same collection and permissions when the save picker returns; it refuses to
write changed content. The picker requests local-only destinations; the
selected document provider still owns the destination. The default export
is a metadata-only JSON file with no originals or review data. Keep it in
private local storage and transfer it
to the trusted desktop yourself. Unencrypted files already exported cannot
be recalled.


Use Python 3.11+ on a trusted local account. Only mark specific captures for
desktop reading in each item’s privacy settings. Save them in a manual
collection. Use the metadata-only Enfold desktop excerpt export where available. It
keeps originals and unrelated metadata on Android. Save it in private local
storage and never upload it. A legacy plaintext collection ZIP (4–6) is
still accepted, but carries Android restore data beyond the desktop scope.
Use the viewer to find its collection ID. Use an access-controlled temporary
folder. Quit any untrusted process with access.

    python desktop/enfold.py grant review.scope selected-excerpts.json
    python desktop/enfold.py grant excerpts.scope selected-excerpts.json --allow list --allow excerpt
    python desktop/enfold.py grant legacy.scope selected.zip COLLECTION_UUID
    python desktop/enfold.py serve review.scope
    python desktop/enfold.py revoke review.scope

Review the listed operations and projected content before typing ALLOW.
A grant without `--allow`, including any pre-existing scope, permits only
`search`. Each repeated `--allow` explicitly selects one operation. Use a
separate scope and token per local client. Do not edit the scope file; revoke
and create a new grant to change it. Configure the returned token only in the
intended local stdio client's environment as ENFOLD_TOKEN. Use the same
environment for revoke. A trusted local folder is required; the scope is a
plaintext snapshot, not linked to Android or live consent. Revoke it when
finished or when a source's privacy or eligibility changes. Delete the input
export separately. Only a local, offline client should receive the stream. Do not
connect an externally hosted assistant. Returned data cannot be recalled.

| Tool | Inputs | Output |
|---|---|---|
| `search` | `query` (1–120 characters) | At most ten approved title/excerpt pairs and source IDs. |
| `list` | `offset` (zero-based nonnegative integer) | At most ten approved IDs and titles; no text. |
| `excerpt` | `id` (a capture ID from this scope) | At most 240 code points from the approved source prefix, with exclusive-end ranges in code points and UTF-16 units. |

New scopes expire after at most one hour and no later than the local
computer's midnight. Approved items with an elapsed or malformed expiry in
the exported snapshot are not granted. A scope is frozen: later changes on
Android still require the user to revoke it. Each process accepts at most
120 messages; it rechecks the scope before returning data and stops if
revoked, expired or changed. The adjacent audit file contains only time,
operation and result count. No sockets, raw attachments, external transfers,
mutation or automatic pairing.

The client launches the Python process and communicates through [MCP stdio](https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/stdio).
Current clients can use [2026-07-28 discovery](https://modelcontextprotocol.io/specification/2026-07-28/server/discover)
and supply per-request protocol metadata. Handshake-based clients can
negotiate 2025-11-25 or 2025-06-18. Neither protocol changes the local consent
record or unlocks additional data. Protocol tests use the subprocess wire;
Enfold does not certify every MCP host or provide an MCP host itself.

The JSON format is `enfold-desktop-excerpts`, schema version 1. It contains
`format`, `schemaVersion`, `collectionId`, and `items`. Each of at most 1,000
items contains only `id`, `title` (at most 160 Unicode code points),
`excerpt` (at most 240), `field` (`text` or `ocr`), and `expires` (empty
or an ISO date). The collection and capture identifiers are canonical UUIDs.
The desktop validates these fields and derives offsets; the separate local
grant still has to be approved. No desktop check attests that an arbitrary
plaintext input genuinely came from Android; review its preview and keep it
in a trusted local folder. The legacy ZIP reader checks the capture's
desktop opt-in and exclusion, Trash, and private-zone flags before projecting
the same fields. A ZIP contains restore fields, not approved MCP records:
actions, pinned memory, reviews, notes, history, transcripts and raw files
are not exposed. Excerpt spans are coordinates within one approved original
text or OCR field, not evidence links to pages, audio offsets or the live
Android database.

## Desktop viewer and continuity

Run python desktop/viewer.py with Tk support. Open a local excerpt JSON or
selected plaintext collection ZIP 4, 5, or 6, choose a collection, copy its
ID for the legacy grant or search opted-in snippets locally.
It never uploads a file or opens network links. The viewer has no password
reader. For device-to-device recovery use Enfold's encrypted backup and
restore preview on Android. Keep passwords separate. Identical IDs are
skipped rather than overwritten. Changes to an existing ID require manual
comparison. No sync, pairing, background transport or account is implied.
