# Tables evidence

Branch `codex/roadmap-tables` from `e7c4358362f4cfb22da786cede00b59bcc52edb0` on perf-and-redesign. [Draft PR 9](https://github.com/Chancecmh1019/Enfold/pull/9). Implementation `c0f80a74223f67a97131b7d93f850f078ebb657e`. [Implementation CI](https://github.com/Chancecmh1019/Enfold/actions/runs/53110493172). [Current checks](https://github.com/Chancecmh1019/Enfold/pull/9/checks). This report is a separate documentation commit.

Only new lane paths were added. No upstream path overlap at the integration check. The follow-up e74e217 changed only EditorialHome.kt. Existing integration points remain owned by Dot.

| Requirement IDs | Bounded status | Change and remaining acceptance |
|---|---|---|
| 11, N7, DATA-01, G09 | Ready for integration | Single evidence CSV to three reviewed labeled templates. Quote ranges refer to exact original or derived lanes. Connect explicit selection, latest-record resolution, source navigation and the new-document chooser. Verify on-device editing, rotation and stale-result cancellation. |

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

Local offline and design checks passed. Six synthetic fixture sets validated without inference. Four desktop tests passed. Windows wrapper build, lint and 132 JVM tests passed, including 5 in TableReviewTest. The APK script checked ZIP alignment and ten 64-bit ELF libraries using Git Bash, a local Python ZIP adapter and WSL readelf. The review panel compiled. The emulator lab exercised only the launch surface.

No new permission, dependency, schema, backup format, signing or persistent app storage change. Originals and shared resources are unchanged. Drop this isolated branch to roll back. Keep local outputs private. No real model, ASR, physical-device performance or publication claim.

## Decisions in order

1. Review ownership and acceptance at the integration boundary before connecting existing routes.
2. Provision any required device or consented fixtures before claiming device coverage. Keep network, service, model distribution and release decisions separate.

## Exact changed paths

- androidApp/src/main/java/com/enfold/studio/roadmap/tables/TableReviewPanel.kt
- androidApp/src/main/java/com/enfold/studio/roadmap/tables/Tables.kt
- androidApp/src/main/res/values-zh-rTW/roadmap_tables.xml
- androidApp/src/main/res/values/roadmap_tables.xml
- androidApp/src/test/java/com/enfold/studio/roadmap/tables/TableReviewTest.kt
- docs/roadmap-codex/tables/ACCEPTANCE.md
- docs/roadmap-codex/tables/INTEGRATION.md
- docs/roadmap-codex/tables/RESULTS.md
