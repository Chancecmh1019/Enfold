# Google Play release audit

Reviewed January 2, 2027 (Asia/Taipei). This is a release worksheet, not an approval or a submitted Play Console declaration.

- **Candidate:** the ordinary offline release from main at `c1978bc72bdd399070e29bd30a0870accd359104`: [signed AAB](https://github.com/Chancecmh1019/Enfold/actions/runs/53171583478/artifacts/18413544070), [matching offline APK](https://github.com/Chancecmh1019/Enfold/actions/runs/53171583478/artifacts/18413369341), and [successful Android release job](https://github.com/Chancecmh1019/Enfold/actions/runs/53171583478/job/164654745765). The artifact ZIP matched its published checksum. The downloaded AAB is 86,124,045 bytes, SHA-256 `9f91923563aef0912e98bebb47ab79015d156da88bd8de5a95f890082d471dd3`. Its signer and every non-metadata entry were independently verified.
- **Not the candidate:** the [separate signed sideload job](https://github.com/Chancecmh1019/Enfold/actions/runs/53171583422/job/164654746102) adds internet access and optional model and webpage networking. [PR #34](https://github.com/Chancecmh1019/Enfold/pull/34), inspected at `b82c74d`, is unmerged and has no new production signature. Its manifest and Gradle configuration are unchanged from the audited candidate. The opt-in Play AI delivery profile is also not the ordinary AAB.
- **Decision:** prepare a test-track submission after closing the privacy, store-material and permission declaration gaps below. Do not promote to production on the strength of CI alone.

## 1. Account and declarations

| Item | Evidence | Status | Action |
| --- | --- | --- | --- |
| Developer verification, trader status, contact details | [Trader declaration](https://support.google.com/googleplay/android-developer/answer/17594752) | Owner only | Confirm identity verification, public contact details and the correct trader status in Play Console. Active accounts worldwide must declare by February 1, 2027, even if not targeting the EEA or UK. Do not infer legal status from an app category. Check Android developer verification separately for sideload distribution. |
| Personal account closed test | [Account testing rule](https://support.google.com/googleplay/android-developer/answer/14151465) | Owner only | If a personal account was created after November 13, 2023, confirm eligibility in the dashboard, then keep at least 12 testers opted in continuously for the preceding 14 days before applying for production access. Internal testing does not satisfy this rule. |
| Reviewer access; account deletion | [Release capability evidence](testing/release-capabilities.md), [privacy policy](play/privacy.md) | No account in audited build | Choose all functionality is available without special access. No test credentials are needed and account deletion is not applicable. Verify local Delete forever and clear-data behavior separately; they do not delete copies previously exported. |
| Privacy policy | [Policy page opened without signing in](https://github.com/Chancecmh1019/Enfold/blob/c1978bc72bdd399070e29bd30a0870accd359104/docs/play/privacy.md), [check-aab.sh](../scripts/check-aab.sh#L53-L58) | Needs correction and owner confirmation | The source snapshot is publicly readable and the audited bundle contains in-app policy text. Use the corrected policy, on a stable public, non-geofenced, view-only HTML URL, and verify it signed out. Confirm the exact operator name and monitored privacy contact. Do not rely solely on a repository issue tracker if its accessibility might change. |
| Content rating, audience, special categories | [App content](https://support.google.com/googleplay/android-developer/answer/9859455), [Target audience](https://support.google.com/googleplay/android-developer/answer/9867159) | Owner only | Complete IARC and select actual age groups. No health, finance, news, government or crypto product surface was identified in the audited scope. Private notes, links and user-controlled sharing are not an in-app public feed. Evaluate Families rules only against the actual audience. Do not assume an IARC result. |
| AI-generated content and model delivery | [Build profile checks](../androidApp/build.gradle.kts#L11-L34), [AI rules](https://support.google.com/googleplay/android-developer/answer/13985936), [coverage guidance](https://support.google.com/googleplay/android-developer/answer/14094294) | Not shipped in this standard AAB; blocked for AI profile | Bundled OCR is recognition, not generative AI. The ordinary AAB has neither an organizer runtime nor speech weights. Before enabling an AI AAB, resolve classification, prevention and in-app flagging if in scope; do not assume that a document-summarization exception covers an app with capture and other features. Verify model licenses, in-Play delivery, final permissions and listings against that separate signed artifact. |

## 2. Build, signature and quality

| Item | Evidence | Status | Action |
| --- | --- | --- | --- |
| Application identity | [Gradle](../androidApp/build.gradle.kts#L71-L78), [manifest assertions](../scripts/check-aab.sh#L24-L38), signed sideload job | Pass | `com.enfold.studio`, `0.0.1` (`1`) across audited release and sideload. minSdk 26, targetSdk 36. PR #34 matches in source. Verify that this version code has not already been consumed by another upload on the intended Play app; do not bump it without owner approval. [Target API](https://support.google.com/googleplay/android-developer/answer/11926878) |
| Signed bundle and APK | [Android release job](https://github.com/Chancecmh1019/Enfold/actions/runs/53171583478/job/164654745765), [signing workflow](../.github/workflows/android.yml#L48-L115) | Pass on CI; Play identity pending | AAB signature and 698 signed entries verified. Both APK profiles match certificate SHA-256 `31077f1c6556a64a9c8fb70014324252e02cb9b17a9c271f5f7e1a32ee9b3ffa`. AAB and offline APK are non-debuggable; the signed offline universal APK is 140,920,193 bytes. Use the AAB in Play, not the sideload APK. Verify the app-signing certificate separately from the upload certificate, and test Play-to-sideload update compatibility on Android 17+ as well as older Android. Follow [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756) and retain a private keystore backup; do not put credentials or key material in this repository. |
| 16 KB native pages and ABIs | [Native and bundle checks](../scripts/check-apk.sh#L6-L20), [bundle checks](../scripts/check-aab.sh#L18-L58), [Android guidance](https://developer.android.com/guide/practices/page-sizes) | Binary checks pass; runtime pending | AAB reports `PAGE_ALIGNMENT_16K`; four ABIs are present. The offline APK passed ZIP alignment and ELF load-segment checks for every arm64-v8a/x86_64 library. The separate sideload APK also passed its own checks. Run a real 16 KB runtime test or use the official 16 KB emulator image before claiming compatibility. Google's current guide identifies February 1, 2027 as the block on nonconforming updates. |
| DEX and R8 | [Release Gradle](../androidApp/build.gradle.kts#L95-L98), [ZIP offsets and four DEX entries in release job](https://github.com/Chancecmh1019/Enfold/actions/runs/53171583478/job/164654745765), [memory and DEX thresholds](https://support.google.com/googleplay/android-developer/answer/18852573) | Needs remediation; exact Play metric pending | R8 is off. Direct ZIP inspection of the signed AAB found four DEX entries totaling **35,718,728 bytes uncompressed** (12,504,592 bytes compressed). Both totals exceed 10 MB. Console coverage scores are not available from this inspection. Read the exact DEX size and coverage for the shipped bundle in App Bundle Explorer. Plan a separately validated release optimization change, including native bridges if used, Room, OCR, export and reminder regression coverage. If above 10 MB, meet at least 25% in the applicable optimization, shrinking and obfuscation metrics; merely enabling R8 is not proof. Enforcement starts February 15, 2027. |
| Memory, stability and monitoring | [Play requirements](https://support.google.com/googleplay/android-developer/answer/18852573), [technical quality](https://support.google.com/googleplay/android-developer/answer/17492799) | Device and Console pending | Exercise long screenshots, PDFs, recording, rotation and foreground/background transitions on low-memory and large-screen devices. Review memory and bitmap P90 by device class and app state; the app does not have demonstrated production P90. Use Pre-launch report and Android Vitals, including overall 1.09% user-perceived crashes and 0.47% ANRs. No dedicated remote crash SDK was found in the reviewed configuration; avoid adding network telemetry just for this check. |
| Secrets, diagnostics and content links | [Release workflow](../.github/workflows/android.yml#L51-L71), [capability checks](testing/release-capabilities.md), [manifest link filters](../androidApp/src/main/AndroidManifest.xml#L35-L48) | Configuration passes; full binary secret scan not attested | Signing uses protected CI secrets and a temporary keystore. A targeted scan across the AAB DEX and text assets found no common Google, GitHub, AWS or OpenAI key signatures or PEM private key blocks, and no keystore-named archive entries. This does not rule out obfuscated or unrecognized secrets. Perf diagnostics are debug/preview-only. Generic confirmed URL capture is not a verified link for an owned domain; no `assetlinks.json` is required for that flow. Recheck the exact final binary and clean-install release for credentials and test surfaces. |

## 3. Permissions and SDKs

The signed ordinary AAB's exact `uses-permission` allowlist is asserted in
[check-aab.sh](../scripts/check-aab.sh#L39-L52) and the same six appear in the
signed offline APK's `aapt` output. The custom permission is signature-level
AndroidX plumbing, not a user prompt.

| Merged permission | Evidence / purpose | Status and next action |
| --- | --- | --- |
| `android.permission.RECORD_AUDIO` | Optional voice capture with user consent; no camera or microphone background-service type | Present; verify deny/revoke, background stop, and save/delete on device. |
| `android.permission.POST_NOTIFICATIONS` | Local reminder notifications on API 33+ | Present; verify opt-in, denial and reboot behavior. |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Reconcile scheduled local reminders | Present; not data collection. Verify restored scheduling without exact-alarm permission. |
| `android.permission.FOREGROUND_SERVICE` | Base permission for screen capture service | Present; declare associated type below. |
| `android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION` | Non-exported MediaProjection service; user chooses the capture, one frame and stop | [App content declaration](https://support.google.com/googleplay/android-developer/answer/13392821) required. Provide a demo of trigger, Android consent, short-lived notification, preview/send, and refusing protected or denied capture. Check real OEM/Android behavior; do not claim hardware-key interception. |
| `com.enfold.studio.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX signature permission | Present; no user authorization required. |

**Absent from this AAB:** internet, network/Wi-Fi state, camera, broad
photo/media/files, location, SMS/call log, contacts, overlays, accessibility
service, exact alarms, Google advertising ID, foreground dataSync. The photo
picker, document picker and system camera do not require broad permissions.
The January 27, 2027 location and call-log policy changes do not apply to
this manifest. [Official deadlines](https://support.google.com/googleplay/android-developer/table/12921780)

**Third-party SDK inventory:** [Gradle declarations](../androidApp/build.gradle.kts#L190-L207),
[version catalog](../gradle/libs.versions.toml#L1-L35) and
[third-party notices](third-party-notices.md). Direct families are bundled
ML Kit Chinese/Latin OCR 16.0.1; Compose, Activity and Window; Room and
bundled SQLite; Kotlin coroutines; Tink; OpenCC4J; JNA and Vosk. The [resolved AAB inventory](play/release-sdk-inventory.md) includes Play
services, Firebase components/encoders and three Google DataTransport artifacts,
including the CCT backend. Their presence is not proof of off-device transfer
or Firebase Analytics, but it is concrete reason to test the SDK data path.
The offline candidate does not include Play AI Delivery or the side profile's
native organizer. No app ads, billing or ad ID use was found in the audited
configuration. Before submission, review the resolved transitive SDK tree,
Google Play SDK warnings and each applicable SDK disclosure for the final
binary. An update to an SDK or profile invalidates this conclusion.

**Data safety:** [worksheet](play/data-safety.md) and
[ML Kit Android disclosure](https://developers.google.com/ml-kit/android-data-disclosure).
Input images, PDFs and OCR output stay on device during recognition.
Google separately documents per-installation identifiers and diagnostic/use
metrics, such as event and error codes and processing dimensions. Restrict the
form to the Google Play distribution and all active Play versions, and verify
actual off-device behavior on Google Play services. Absence of INTERNET is
not proof a separate privileged process never transmits. Do not submit a
blanket No collection or promise complete transport encryption until the
SDK path is resolved. User-selected exports/shares are separate; do not
apply the user-initiated transfer exemption to SDK telemetry.

## 4. Release flows to verify

| Item | Existing evidence | Status and next action |
| --- | --- | --- |
| Core capture, review, local OCR, backup, Trash | [Release CI](https://github.com/Chancecmh1019/Enfold/actions/runs/53171583478), [screen capture protocol](testing/screen-capture.md), [capability checks](testing/release-capabilities.md) | Code/CI evidence, not a full clean-install device pass. Use the signed candidate to exercise first run; text, image, PDF, file and link flows; denied permission; recording/listening/discard; offline OCR; reminders; trash/restore; encrypted/plain backup; original/OCR sharing; cancellation, empty states, recovery and Back. |
| Layout and connectivity | [PR #34 Settings AOSP run](https://github.com/Chancecmh1019/Enfold/actions/runs/53178781443) passed on its own unsigned test configuration; not the target artifact | Verify light/dark, 100%/200%, rotation, a small screen, tablet/foldable/ChromeOS, touch and IME. Offline capture must work in airplane mode. Retry and background download checks belong to the separately distributed sideload build or a future Play model profile, not the ordinary offline AAB. |
| Accounts, purchases, subscriptions, ads | Not implemented in audited scope | No credentials, payment SDK review or subscription cancellation instructions needed. Reassess if any of these are introduced. |

## 5. Store listing and assets

| Item | Evidence | Status and next action |
| --- | --- | --- |
| Title / short / full copy | [Existing store copy](play/store-listing.md); original source counts: en-US 6/69/662, zh-TW 6/26/263, including copy line breaks | Pass 30/80/4,000. Use Enfold, proposed Productivity category and en-US/zh-TW. Do not market organizer downloads, transcription, webpage fetching or testing-only functionality for the offline AAB. Owner supplies monitored support email and confirms countries, languages and final copy. |
| Store icon | [512 px SVG artwork](play/icon.svg) | Needs production asset: export a 512 × 512, 32-bit PNG with alpha, maximum 1,024 KB. SVG and the adaptive app icon are not Play listing uploads. |
| Feature graphic | No upload-ready 1,024 × 500 graphic found in the reviewed repository | Needs production asset: JPEG or 24-bit PNG without alpha, showing only the actual Play release. |
| Screenshots | CI and design captures are not a release listing set | Needs prepared and reviewed assets. [Play assets guide](https://support.google.com/googleplay/android-developer/answer/9866151): at least two screenshots overall for the basic listing, not two different device types as a universal rule. Use JPEG or 24-bit PNG without alpha, 320–3,840 px and max 2.3:1. Supply real phone and applicable tablet/large-screen sets and the required localization; separate promotional and device-specific criteria may be stricter. |

## 6. Play Console handoff

1. Confirm developer identity and trader status, audience and IARC answers, app access (unrestricted), ads (no), and package/version-code availability. Confirm the key arrangement, private backup and cross-channel update test. Keep any future test credentials in private Console fields, not in the repository.
2. Publish the matching policy, finalize Data safety for all active Play artifacts, provide the MediaProjection video and declaration, and upload the actual store artwork. Confirm no new Play AI permissions or functions appear in this candidate.
3. Run [Play Policy Insights](https://developer.android.com/studio/publish/insights) in Android Studio. Google documents an optional CI lint artifact; ordinary lint is not the same check. No new dependency or CI rerun was requested for this documentation audit.
4. Upload the signed AAB to the applicable test track and inspect App Bundle Explorer, [Pre-launch report](https://support.google.com/googleplay/android-developer/answer/9842757) and Device catalog. Preserve the package/signing choice and do not upload the network-enabled side APK instead. Complete the closed test when required.
5. Only the owner submits for review. Use [staged rollout](https://support.google.com/googleplay/android-developer/answer/6346149) on updates, not the first production release. After publishing, review Android Vitals for the exact release and halt a staged update if serious regressions appear.

The [third-party publishing skill](https://github.com/hamzaig/android-google-play-publishing-skill)
was inspected as a worksheet reference, not installed or executed. Official
Google sources define the requirements; no repository checklist is a Console
approval.
