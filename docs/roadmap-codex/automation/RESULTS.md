# Automation evidence

Branch `codex/roadmap-automation` from `e7c4358362f4cfb22da786cede00b59bcc52edb0` on perf-and-redesign. [Draft PR 11](https://github.com/Chancecmh1019/Enfold/pull/11). Implementation `d347be4d40e2ecdb2637c61550e9d2629214d958`. [Implementation CI](https://github.com/Chancecmh1019/Enfold/actions/runs/53111296463). [Current checks](https://github.com/Chancecmh1019/Enfold/pull/11/checks). This report is a separate documentation commit.

Only new lane paths were added. No upstream path overlap at the integration check. The follow-up e74e217 changed only EditorialHome.kt. Existing integration points remain owned by Dot.

| Requirement IDs | Bounded status | Change and remaining acceptance |
|---|---|---|
| 04, 10, N1, N3, G18 | Ready for integration | No general rules to editable typed drafts, preview, veto and replay receipts. Wire controller and atomic commit, then test restart and simultaneous changes. No mutation is executed. |

## Reproduction

From the repository root, run the following checks. The lane fixture is described in ACCEPTANCE.md. See INTEGRATION.md for the entry point, boundaries and required follow-up.

```sh
git diff --check e7c4358362f4cfb22da786cede00b59bcc52edb0 HEAD
python3 -B scripts/check-offline.py
python3 -B scripts/check-design.py
python3 -B scripts/evaluate.py
python3 -B desktop/test_enfold.py
./gradlew --no-daemon -Pandroid.builder.sdkDownload=false :androidApp:assembleDebug :androidApp:testDebugUnitTest :androidApp:lintDebug
bash scripts/check-apk.sh androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

Local offline and design checks passed. Six synthetic fixture sets validated without inference. Four desktop tests passed. Windows wrapper build, lint and 133 JVM tests passed, including 6 in RuleSessionTest. The APK script checked ZIP alignment and ten 64-bit ELF libraries using Git Bash, a local Python ZIP adapter and WSL readelf.

No new permission, dependency, schema, backup format, signing or persistent app storage change. Originals and shared resources are unchanged. Drop this isolated branch to roll back. Keep local outputs private. No real model, ASR, physical-device performance or publication claim.

## Decisions in order

1. Review ownership and acceptance at the integration boundary before connecting existing routes.
2. Provision any required device or consented fixtures before claiming device coverage. Keep network, service, model distribution and release decisions separate.

## Exact changed paths

- androidApp/src/main/java/com/enfold/studio/roadmap/automation/RuleSession.kt
- androidApp/src/test/java/com/enfold/studio/roadmap/automation/RuleSessionTest.kt
- docs/roadmap-codex/automation/ACCEPTANCE.md
- docs/roadmap-codex/automation/INTEGRATION.md
- docs/roadmap-codex/automation/RESULTS.md
