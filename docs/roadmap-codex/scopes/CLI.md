# MCP-01 and R14 acceptance

Require a real local client subprocess run spanning refusal, an explicitly approved synthetic scope, protocol initialization, search-only discovery, a mixed-script query, rejection of writes, minimal audit and revocation. The fixture includes two allowed rows, a legacy Private row without exclusion, an excluded record, a trashed record and a record without opt-in. Neither token nor raw protocol output is retained. Test separately from the proposed operation projections.

## Reproduced defect and working entry point

The unmodified desktop/enfold.py grant path at e74e217 calls Path.open with an opener keyword at line 115. It raises TypeError after approval. The previous desktop test initializes its own scope and misses creation. Run the regression directly with python3 -B scripts/roadmap/scopes/test_lifecycle.py --stock to reproduce the failure. Without --stock it runs the new adapter and the stock serve and revoke commands. It also checks that an existing scope cannot be overwritten.

On a trusted workstation use a private, access-restricted directory. On Windows restrict access via directory ACLs. Supply a plaintext, explicitly selected export only. Follow docs/CONNECTIONS.md using this replacement for the grant invocation:

    python3 -B scripts/roadmap/scopes/grant_scope.py review.scope selected.zip COLLECTION_UUID

Review the preview locally. Approval creates a new scope. Keep the token local to the intended offline process. Do not include it in command lines, project files, logs or reports. Use the existing desktop/enfold.py serve and revoke commands. A snapshot cannot reflect later phone edits. Revoke it immediately when eligibility changes.

## Minimal proposed owner patch

In desktop/enfold.py grant at line 115, retain exclusive creation and the restricted opener. Do not apply to this PR.

```diff
-        with path.open("x", encoding="utf8", opener=lambda p, flags: os.open(p, flags, 0o600)) as out:
+        with open(path, "x", encoding="utf8", opener=lambda p, flags: os.open(p, flags, 0o600)) as out:
```

Repeat the --stock regression on Windows and Linux after integration. The adapter can be removed after both pass.
