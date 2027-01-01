# Local-only scoped projections

No server, client or open port added. In desktop/enfold.py serve, only after Dot implements a new explicit per-operation scope consent flow, keep the existing 120-request, request-size, expiry and local stdio gates. Never enlarge a previously granted search-only scope.

```diff
+ hits = query(load_approved_operation, tool_name, args, write_minimal_audit)
```

load_approved_operation must check a fresh consent grant and call authorized each time. Use only snippets returned by snapshot after collection membership, opt-in, zone, exclusion and Trash checks. The adapter cannot re-read phone state or distinguish corrected and raw OCR in the existing desktop snippet field. Revoke the local scope on changes. The title-only list exposes at most ten entries. Excerpt offsets identify the selected prefix in Python code points and UTF-16 units. Never fetch originals, action details or memory without independent scope approval. Re-test expiry between projection and response, audit failure, client disconnect and immediate revoke.
