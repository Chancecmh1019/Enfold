# Eligibility evidence

Branch `codex/roadmap-eligibility` from `e74e217c236de7532e72c1011b326940015eb5bf` on perf-and-redesign. [Draft PR 14](https://github.com/Chancecmh1019/Enfold/pull/14). Implementation `3943a70dfc8229f7e1d937bab8060407dfba973b`. [Implementation CI](https://github.com/Chancecmh1019/Enfold/actions/runs/53111918713). [Current checks](https://github.com/Chancecmh1019/Enfold/pull/14/checks). This report is a separate documentation commit.

Only new lane paths were added. No upstream path overlap at the integration check. Existing integration points remain owned by Dot.

| Requirement IDs | Bounded status | Change and remaining acceptance |
|---|---|---|
| 03, 05, N3, N5, SEC-04 | Ready for integration | Existing record exclusions to an additional per-purpose deny-first policy. Recheck live policy before disclosure and integrate owner-controlled opt-in and revocation. |

## Reproduction

From the repository root, run the following checks. The lane fixture is described in ACCEPTANCE.md. See INTEGRATION.md for the entry point, boundaries and required follow-up.

```sh
git diff --check e74e217c236de7532e72c1011b326940015eb5bf HEAD
python3 -B scripts/check-offline.py
python3 -B scripts/check-design.py
python3 -B scripts/evaluate.py
python3 -B desktop/test_enfold.py
./gradlew --no-daemon -Pandroid.builder.sdkDownload=false :androidApp:assembleDebug :androidApp:testDebugUnitTest :androidApp:lintDebug
bash scripts/check-apk.sh androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

Local offline and design checks passed. Six synthetic fixture sets validated without inference. Four desktop tests passed. Windows wrapper build, lint and 130 JVM tests passed, including 3 in EligibilityTest. The APK script checked ZIP alignment and ten 64-bit ELF libraries using Git Bash, a local Python ZIP adapter and WSL readelf.

No new permission, dependency, schema, backup format, signing or persistent app storage change. Originals and shared resources are unchanged. Drop this isolated branch to roll back. Keep local outputs private. No real model, ASR, physical-device performance or publication claim.

## Decisions in order

1. Review ownership and acceptance at the integration boundary before connecting existing routes.
2. Provision any required device or consented fixtures before claiming device coverage. Keep network, service, model distribution and release decisions separate.

## Exact changed paths

- androidApp/src/main/java/com/enfold/studio/roadmap/eligibility/Eligibility.kt
- androidApp/src/test/java/com/enfold/studio/roadmap/eligibility/EligibilityTest.kt
- docs/roadmap-codex/eligibility/ACCEPTANCE.md
- docs/roadmap-codex/eligibility/INTEGRATION.md
- docs/roadmap-codex/eligibility/RESULTS.md
