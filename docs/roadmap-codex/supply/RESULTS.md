# Supply evidence

Branch `codex/roadmap-supply` from `e74e217c236de7532e72c1011b326940015eb5bf` on perf-and-redesign. [Draft PR 17](https://github.com/Chancecmh1019/Enfold/pull/17). Implementation `bf9c10dd356e443b759e731d03999654ae7a3f36`. [Current checks](https://github.com/Chancecmh1019/Enfold/pull/17/checks). This report is a separate documentation commit.

Only new lane paths were added. No upstream path overlap at the integration check. Existing integration points remain owned by Dot.

| Requirement IDs | Bounded status | Change and remaining acceptance |
|---|---|---|
| SEC-05, REL-01, REL-04 | Partial | No runtime inventory helper to an offline debug graph, permission and packaged notice inventory. Audit legal sufficiency, secrets and the actual release graph separately. |

## Reproduction

From the repository root, run the following checks. The lane fixture is described in ACCEPTANCE.md. See INTEGRATION.md for the entry point, boundaries and required follow-up.

```sh
git diff --check e74e217c236de7532e72c1011b326940015eb5bf HEAD
python3 -B scripts/check-offline.py
python3 -B scripts/check-design.py
python3 -B scripts/evaluate.py
python3 -B desktop/test_enfold.py
python3 -B scripts/roadmap/supply/test_inventory.py
```

Local offline and design checks passed. Six synthetic fixture sets validated without inference. Four desktop tests passed. All 3 host tests passed. Used the offline debugRuntimeClasspath report at e74e217 and matching dependency configuration in the recovery debug build at e469e52. APK SHA-256 888db480ff563045f86583747f17b37fb46b01d43120c2295bce82844ed12e3f. Recorded 190 resolved external coordinates and 31 entry hashes. No release package examined.

No new permission, dependency, schema, backup format, signing or persistent app storage change. Originals and shared resources are unchanged. Drop this isolated branch to roll back. Keep local outputs private. No real model, ASR, physical-device performance or publication claim.

## Decisions in order

1. Review ownership and acceptance at the integration boundary before connecting existing routes.
2. Provision any required device or consented fixtures before claiming device coverage. Keep network, service, model distribution and release decisions separate.

## Exact changed paths

- docs/roadmap-codex/supply/ACCEPTANCE.md
- docs/roadmap-codex/supply/INTEGRATION.md
- scripts/roadmap/supply/inventory.py
- scripts/roadmap/supply/test_inventory.py
- docs/roadmap-codex/supply/RESULTS.md
