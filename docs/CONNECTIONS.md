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

Use Python 3.11+ on a trusted local account. Only mark specific captures for
desktop access in Actions and memory. Save them in a manual collection.
Export just that collection via plain ZIP to private local storage. Never
upload this file. Run the desktop viewer to find the collection ID. Use an
access-controlled temporary folder. Quit any untrusted process with access.

    python desktop/enfold.py grant review.scope selected.zip COLLECTION_UUID
    python desktop/enfold.py serve review.scope
    python desktop/enfold.py revoke review.scope

Preview every title and snippet before ALLOW. Configure the returned token
only in the local stdio client environment as ENFOLD_TOKEN. Use the same
environment for revoke. The scope is a plaintext snapshot, not a live link.
Remove it when finished or when changing a source's privacy. Delete the ZIP
separately. Only a local, offline client should receive the stream. Do not
connect an externally hosted assistant. Data returned earlier cannot be
recalled. Expires after one hour or 120 messages per process. Search emits
up to ten title/excerpt pairs with source identifiers. Only the timestamp,
operation and result count are written to the adjacent audit log. No sockets,
raw attachments, external transfers, mutation or automatic pairing.

## Desktop viewer and continuity

Run python desktop/viewer.py with Tk support. Open a selected local plaintext ZIP 4, 5, or 6,
choose a collection, copy its ID for MCP or search opted-in snippets locally.
It never uploads a file or opens network links. The viewer has no password
reader. For device-to-device recovery use Enfold's encrypted backup and
restore preview on Android. Keep passwords separate. Identical IDs are
skipped rather than overwritten. Changes to an existing ID require manual
comparison. No sync, pairing, background transport or account is implied.
