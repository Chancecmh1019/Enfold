# Retrieval evidence

Branch `codex/roadmap-retrieval` from `e7c4358362f4cfb22da786cede00b59bcc52edb0` on perf-and-redesign. [Draft PR 10](https://github.com/Chancecmh1019/Enfold/pull/10). Implementation `c6d8ce5223905a3b234ce8ba965513e7d89ab5fd`. [Implementation CI](https://github.com/Chancecmh1019/Enfold/actions/runs/53111092920). [Current checks](https://github.com/Chancecmh1019/Enfold/pull/10/checks). This report is a separate documentation commit.

Only new lane paths were added. No upstream path overlap at the integration check. The follow-up e74e217 changed only EditorialHome.kt. Existing integration points remain owned by Dot.

| Requirement IDs | Bounded status | Change and remaining acceptance |
|---|---|---|
| 03, DATA-02, LOCALE-01, AI-04, AI-07 | Ready for integration | Exact lexical candidates to scoped phrase and all-term matches. Compare metrics in INTEGRATION.md. Wire revision-aware display. No semantic or model evidence. Broader independent multilingual evaluation is open. |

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

Local offline and design checks passed. Six synthetic fixture sets validated without inference. Four desktop tests passed. Windows wrapper build, lint and 131 JVM tests passed, including 4 in RetrievalTest. The APK script checked ZIP alignment and ten 64-bit ELF libraries using Git Bash, a local Python ZIP adapter and WSL readelf. Frozen inputs and metrics commit cb9876ee21627e2e56b3528f2afedd80f40c251c. See the test XML system output for measured host times.

No new permission, dependency, schema, backup format, signing or persistent app storage change. Originals and shared resources are unchanged. Drop this isolated branch to roll back. Keep local outputs private. No real model, ASR, physical-device performance or publication claim.

## Decisions in order

1. Review ownership and acceptance at the integration boundary before connecting existing routes.
2. Provision any required device or consented fixtures before claiming device coverage. Keep network, service, model distribution and release decisions separate.

## Exact changed paths

- androidApp/src/main/java/com/enfold/studio/roadmap/retrieval/LexicalRanking.kt
- androidApp/src/test/java/com/enfold/studio/roadmap/retrieval/RetrievalTest.kt
- docs/roadmap-codex/retrieval/ACCEPTANCE.md
- docs/roadmap-codex/retrieval/INTEGRATION.md
- docs/roadmap-codex/retrieval/RESULTS.md
