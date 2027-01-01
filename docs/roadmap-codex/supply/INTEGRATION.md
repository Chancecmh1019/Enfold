# Debug supply inventory

The existing Android development job checks the inventory after building and
verifying the debug APK. It resolves the already-built configuration offline,
decodes the manifest directly from that APK using
[APK Analyzer](https://developer.android.com/tools/apkanalyzer), and publishes
only `inventory.json` as `Enfold-debug-supply-evidence`. The JSON pins the
checkout's full Git revision and exact APK SHA-256 and records resolved
external coordinates, allowed permissions and packaged notice/native entry
hashes. The source task report and manifest remain in runner-temporary storage.

To reproduce with the Android SDK and an already built debug APK:

```sh
./gradlew --offline --no-daemon --console=plain :androidApp:dependencies --configuration debugRuntimeClasspath > graph.txt
apk=androidApp/build/outputs/apk/debug/androidApp-debug.apk
"$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer" manifest print "$apk" > packaged-manifest.xml
python3 -B scripts/roadmap/supply/test_inventory.py
python3 -B scripts/roadmap/supply/inventory.py debug graph.txt packaged-manifest.xml "$apk" \
  --source-revision "$(git rev-parse HEAD)" > inventory.json
```

Keep raw reports and inventories outside tracked files. The checks require
the current exported components, service permissions, disabled system
backup, expected uses-permission set, and nonempty packaged dependency
notices, font notices and native entries. Runtime coordinates exclude the
local shared project.

The integration leaves the main signing and release steps unchanged.
This is a debug inventory, not license clearance, vulnerability verification,
a release SBOM, a signed artifact or Google Play approval. The original
limited debug trial remains recorded in [RESULTS.md](RESULTS.md).
