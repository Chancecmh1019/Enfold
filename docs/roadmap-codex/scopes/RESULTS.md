# Scopes evidence

Branch `codex/roadmap-scopes` from `e74e217c236de7532e72c1011b326940015eb5bf` on perf-and-redesign. [Draft PR 18](https://github.com/Chancecmh1019/Enfold/pull/18). Implementation `d61785bb551e514b50d204657f6e5e81cfc53b79`. [Implementation CI](https://github.com/Chancecmh1019/Enfold/actions/runs/53112537964). [Current checks](https://github.com/Chancecmh1019/Enfold/pull/18/checks). This report is a separate documentation commit.

Only new lane paths were added. No upstream path overlap at the integration check. Existing integration points remain owned by Dot.

| Requirement IDs | Bounded status | Change and remaining acceptance |
|---|---|---|
| 08, MCP-02, G14 | Partial | Search-only scopes to bounded projections in a standalone adapter. Connect only with new operation-specific consent. Full memory, action or binary access stays unavailable. |

## Reproduction

From the repository root, run the following checks. The lane fixture is described in ACCEPTANCE.md. See INTEGRATION.md for the entry point, boundaries and required follow-up.

```sh
git diff --check e74e217c236de7532e72c1011b326940015eb5bf HEAD
python3 -B scripts/check-offline.py
python3 -B scripts/check-design.py
python3 -B scripts/evaluate.py
python3 -B desktop/test_enfold.py
python3 -B scripts/roadmap/scopes/test_projections.py
```

Local offline and design checks passed. Six synthetic fixture sets validated without inference. Four desktop tests passed. All 4 host tests passed.

No new permission, dependency, schema, backup format, signing or persistent app storage change. Originals and shared resources are unchanged. Drop this isolated branch to roll back. Keep local outputs private. No real model, ASR, physical-device performance or publication claim.

## Decisions in order

1. Review ownership and acceptance at the integration boundary before connecting existing routes.
2. Provision any required device or consented fixtures before claiming device coverage. Keep network, service, model distribution and release decisions separate.

## Exact changed paths

- docs/roadmap-codex/scopes/ACCEPTANCE.md
- docs/roadmap-codex/scopes/INTEGRATION.md
- scripts/roadmap/scopes/projections.py
- scripts/roadmap/scopes/test_projections.py
- docs/roadmap-codex/scopes/RESULTS.md
- docs/roadmap-codex/scopes/CLI.md
- scripts/roadmap/scopes/test_lifecycle.py
- scripts/roadmap/scopes/grant_scope.py

## Grant follow-up

MCP-01 and R14 local read-only proof is reachable through the adapter. The original grant command is still broken. See CLI.md. The default test_lifecycle.py passed on Windows and Ubuntu WSL including refusal, permitted search, write refusal, audit minimization and revocation. It also verified exclusive creation and, on Linux, owner-only file permissions. The --stock regression failed before approval output could be saved, as expected. Remote pairing, new operations and live revocation from a phone remain out of scope.
