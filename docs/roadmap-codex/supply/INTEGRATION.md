# Run the inventory locally

From the repository root with the Android SDK available, use a debug APK and manifest from the same build.

```sh
./gradlew --offline --no-daemon :androidApp:dependencies --configuration debugRuntimeClasspath > graph.txt
app=androidApp/build
python3 -B scripts/roadmap/supply/test_inventory.py
python3 -B scripts/roadmap/supply/inventory.py debug graph.txt "$app/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml" "$app/outputs/apk/debug/androidApp-debug.apk" > inventory.json
```

Review the JSON locally against the third-party notice register. Keep the graph, path-bearing Gradle output, APK and inventories outside tracked files. No Gradle, workflow or release changes. Runtime component coordinates exclude the local shared project. The checks require the current exported components, their service permissions, disabled system backup, current uses-permission set, and nonempty packaged dependency and font notice groups. Revisit these expectations explicitly for a new variant. The checker cannot prove APK-to-report correspondence, complete licenses, vulnerability status or supply-chain integrity. Do not use this trial to authorize distribution.
