# Enfold

An Android-first, offline personal inbox. M1 preserves shared or manually captured
content, helps find it again, and supports portable backups. There are no accounts
or Internet permissions.

## Build and verify

Prerequisites: JDK 21, Android SDK 37.1, and Build Tools 36.0.0.

```sh
./gradlew :androidApp:assembleDebug :androidApp:testDebugUnitTest :androidApp:lintDebug
bash scripts/check-apk.sh androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

The debug APK is also available from successful Android build workflow runs.
See the [M1 specification](docs/SPEC.md) for scope and data handling.
