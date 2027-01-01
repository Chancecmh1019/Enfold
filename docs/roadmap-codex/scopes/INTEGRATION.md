# Live scoped projections

`desktop/enfold.py` uses the production grant, serve and revoke paths, with
`desktop/scope_projection.py` owning the projections. The default and legacy
scopes are search-only; `list` or `excerpt` need separate explicit operation
consent. The versioned local scope is immutable for a serving process.
Every response is rechecked against the original unexpired scope. Audit only
operation, count and time. Read [Desktop MCP](../../CONNECTIONS.md#desktop-mcp)
for the consent and revocation commands.

The production CLI regression uses synthetic plaintext ZIP 6 exports,
supplementary Unicode, real child processes and private temporary scope
files. It covers excluded, private and trashed captures, legacy restrictions,
expiry, replacement, revocation, and audit failure without disclosure.
ZIP 4–6 compatibility remains covered by the desktop reader tests.
No live Android consent lookup, raw attachments, hosted MCP client, desktop
window interaction or device approval is implied.
