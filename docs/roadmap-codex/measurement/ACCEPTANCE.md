# Lab protocol v1

Run only on a disposable EnfoldLab AOSP emulator at emulator-5574. Use a fresh empty profile and a debug APK built from the recorded revision. Freeze APK SHA-256 and revision before observations. No screenshots, UI text, serials or user content in output. Validate strict JSON types and allowlists, malformed results, omitted checks, wrong AVD, missing migrations and false states.

One batch covers boot, AOSP without GMS, memory class observation, light/dark with font 1.0/2.0, compact and tablet-size windows, rotation, process relaunch and exposed actionable nodes. Inspect input-method availability separately. Screen reader ordering, real keyboard interaction, physical performance, genuine low-memory behavior, speech, OCR and model quality are unverified. Check actual host migration JUnit XML separately from emulator outcomes. No model experiment.
