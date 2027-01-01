# Lab adapter

Use an empty disposable API 35 AOSP EnfoldLab AVD on port 5574, 1080x1920 at 420 dpi. No external services or physical phones. The app remains installed after the test. Discard the AVD between runs. The script temporarily changes display settings, then restores the required starting configuration. Run only with a trusted local Enfold debug APK and its matching migration report.

From the checkout containing lab.py, APP points to the androidApp build directory of the subject revision:

```sh
python3 -B scripts/roadmap/measurement/test_lab.py
python3 -B scripts/roadmap/measurement/lab.py --revision "$SHA" --apk "$APP/outputs/apk/debug/androidApp-debug.apk" --migrations "$APP/test-results/testDebugUnitTest/TEST-com.enfold.studio.MigrationTest.xml" > report.json
python3 -B scripts/roadmap/measurement/lab.py --verify report.json
```

No workflow change needed. The revision is caller-supplied. Match the digest against the built APK separately. The smoke test checks for an enabled clickable app node on the launch surface and the reported display configuration. No assertion about specific screens, TalkBack order, IME interaction, actual tablet hardware, frame time or visual quality. Host XML checks cover the six named migration cases only. A failed probe exits nonzero. Keep raw diagnostics local.
