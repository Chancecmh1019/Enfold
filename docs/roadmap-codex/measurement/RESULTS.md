# Measurement evidence

Branch `codex/roadmap-measurement` from `e7c4358362f4cfb22da786cede00b59bcc52edb0` on perf-and-redesign. [Draft PR 12](https://github.com/Chancecmh1019/Enfold/pull/12). Implementation `4e83bbd87ecf2bfb230cfdb7e1bac9418c76e5f4`. [Implementation CI](https://github.com/Chancecmh1019/Enfold/actions/runs/53111302353). [Current checks](https://github.com/Chancecmh1019/Enfold/pull/12/checks). This report is a separate documentation commit.

Only new lane paths were added. No upstream path overlap at the integration check. The follow-up e74e217 changed only EditorialHome.kt. Existing integration points remain owned by Dot.

| Requirement IDs | Bounded status | Change and remaining acceptance |
|---|---|---|
| G03, G04, G05, G06, G07, G08, G09, G10, G15, G17 | Partial | No standalone batch to a guarded launch probe. Only G06, G07, G10 and G15 received new partial evidence. Model, speech, OCR, thermal, sensitive logging and rollback gates remain unverified. |

## Reproduction

From the repository root, run the following checks. The lane fixture is described in ACCEPTANCE.md. See INTEGRATION.md for the entry point, boundaries and required follow-up.

```sh
git diff --check e7c4358362f4cfb22da786cede00b59bcc52edb0 HEAD
python3 -B scripts/check-offline.py
python3 -B scripts/check-design.py
python3 -B scripts/evaluate.py
python3 -B desktop/test_enfold.py
python3 -B scripts/roadmap/measurement/test_lab.py
```

Local offline and design checks passed. Six synthetic fixture sets validated without inference. Four desktop tests passed. All 4 host tests passed. Ran the batch against c0f80a74223f67a97131b7d93f850f078ebb657e, APK SHA-256 ec8ed58f74354ab131939c8cce7f939398b401906f100dfb727a0041333ee4d0. All four launch profiles, no GMS, IME listed, restart and configuration restoration returned true. Low RAM property unset. All six named JVM migrations passed. No TalkBack, physical keyboard or mobile speed result.

No new permission, dependency, schema, backup format, signing or persistent app storage change. Originals and shared resources are unchanged. Drop this isolated branch to roll back. Keep local outputs private. No real model, ASR, physical-device performance or publication claim.

## Decisions in order

1. Review ownership and acceptance at the integration boundary before connecting existing routes.
2. Provision any required device or consented fixtures before claiming device coverage. Keep network, service, model distribution and release decisions separate.

## Exact changed paths

- docs/roadmap-codex/measurement/ACCEPTANCE.md
- docs/roadmap-codex/measurement/INTEGRATION.md
- scripts/roadmap/measurement/lab.py
- scripts/roadmap/measurement/test_lab.py
- docs/roadmap-codex/measurement/RESULTS.md
- docs/roadmap-codex/measurement/DRAFT.md
- scripts/roadmap/measurement/draft.py

## M21-A1 and G07 follow-up

Partial. On the same synthetic AOSP profile and c0f80a7 debug APK, python3 -B scripts/roadmap/measurement/draft.py returned {"background_saved": true, "process_changed": true, "editor_restored": true}. Repeating it with the existing synthetic draft exited nonzero with ValueError as expected. The original behavior was exercised without changing DraftStore. See DRAFT.md for the remaining race and interruption cases.
