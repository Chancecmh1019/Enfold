# Google Play Data safety worksheet

Scope: the Play model-delivery Enfold 0.0.1 (1) Play build, package
`com.enfold.studio`. These are proposed answers, not a submitted declaration.
See the [release audit](../GOOGLE_PLAY_AUDIT.md). Review all active Play versions
before answering. The separately distributed APK is not covered by these proposed answers.

| Form topic | Proposed answer / verification |
| --- | --- |
| Accounts | No app account or login; the Play account-deletion answers for apps that create accounts do not apply. |
| Captures and OCR contents | Notes, files, drafts, and OCR contents remain on the device unless the user explicitly exports or shares them. Web reading has the limited URL transfer described below. Google's [ML Kit Terms & Privacy](https://developers.google.com/ml-kit/terms) also distinguishes on-device inputs/outputs from SDK metrics. |
| Explicit export or support | A plain ZIP or password-encrypted backup is written through Android's picker to a user-chosen destination. The user may choose an off-device provider or explicitly share the selected original or recognized text with another app. Neither action sends anything to Enfold by default. Apply Play's explicit user-initiated transfer rules to these flows; do not assume this exemption applies to SDK telemetry. A visit to GitHub support is separate from app data collection. |
| Enfold-operated collection, sharing, ads, or tracking | None implemented. This does not by itself answer the questions about SDK collection or sharing. |
| Is any data collected? | Review the ML Kit branch below before answering. If any SDK data goes off-device, answer **Yes** for those types, even if Enfold never receives it. |
| Is any data shared? | No Enfold-operated sharing. The SDK guide states that ML Kit does not transfer the documented metrics onward to third parties. Separately classify any transfer from the app to Google using the Play definition and the applicable terms for this build. Claim a service-provider exemption only if its conditions are met. |
| Encryption in transit | Google's documented ML Kit metrics use HTTPS. Answer **Yes** only if every in-scope transfer in the released artifact is confirmed encrypted. If there are no transfers, follow the form's not-applicable handling. Do not describe the live database or plain ZIP as app-encrypted. Optional encrypted backup protects only the exported envelope and is not transport encryption. |
| Deletion | Local action: remove a capture permanently from Trash or clear the app's data. Exports are managed separately by the user. Do not promise server-side SDK metrics deletion via Enfold or claim that clearing app storage erases metrics already transmitted. |

## Bundled ML Kit: disclosure branch

Enfold uses `com.google.mlkit:text-recognition-chinese` 16.0.1. The official
[Android data disclosure](https://developers.google.com/ml-kit/android-data-disclosure)
describes the latest SDK versions; confirm the same behavior for the resolved
version and Google Play services environment. For bundled features, Google
lists a per-installation identifier, not the additional device identifier
listed for thin features. It also lists manufacturer/model, OS/build and
accelerator capabilities, app package/version, latency and other metrics, API
settings (such as image dimensions), input/output sizes, feature version,
event types, and error codes. No OCR content is declared in this documentation.

If off-device collection is present, start with these form mappings and
finish them against the exact form and data flow:

- **Device or other IDs:** the per-installation identifier.
- **App info and performance → Diagnostics:** device/app environment, error
  codes, performance metrics, model/version details, configuration and size
  diagnostics; add **Other app performance data** if required for the
  measured metrics.
- **App activity → App interactions:** OCR feature-use events, when collected
  as interaction/usage analytics. Do not translate them into a claim that
  images or recognized text leave the device.
- **Purpose:** Analytics for use/performance diagnostics; add the
  account-security/fraud-prevention category only if the SDK's applicable
  collection for misuse/abuse detection maps to it. Do not indicate
  advertising, personalization, user communications, or crash logs without
  evidence that those purposes or types apply.
- Do not assert that transmitted diagnostics are ephemeral. Do not mark
  collection optional merely because the app can be used offline; establish
  whether a user can avoid it without relying on network failure. OCR may be
  started automatically after an image or PDF capture.

The [signed AAB SDK inventory](release-sdk-inventory.md) includes Google
DataTransport's API, runtime and CCT backend. Their presence is evidence of a
packaged transport path, not proof that a given device sent data.

The Play candidate uses Internet permission for webpage reading and invokes Play model delivery when the user selects a model.
Assess both direct SDK transport and delegated transport via Google Play services. Before choosing **No data collected**,
audit the resolved runtime dependencies and check the released artifact on a
device with Google Play services for delegation and telemetry, including first
use, repeated OCR, reboot, and network reconnection. A single offline session
or no observed packets is not enough to rule out delayed or delegated
reporting. If the behavior is unresolved, do not file a blanket no-collection
answer: complete the audit, reconcile the SDK provider's documented
collection with the final form, and align the privacy policy with the result.

Official references: [Play Data safety guide](https://support.google.com/googleplay/android-developer/answer/10787469)
and [User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311).

## Additional local permissions and data flows

- **Microphone and screen capture:** Optional recording can be authorized in
  first-run setup or when the user chooses to record. Android separately asks
  for consent for each capture session, and the MediaProjection service ends
  after the frame. Audio and screenshots remain on-device unless the user
  explicitly shares or exports them. File, photo and system camera selection
  do not require broad media/storage or camera permission.
- **Reminders:** Item references and times are held locally. Enfold restores
  future reminders on boot and posts generic text through Android. No remote
  push service receives their contents.
- **Browser and calendar:** Opening an external link or confirming a calendar
  handoff delegates the requested action to the selected app. There is no server-based calendar service.
- **Web reading:** On by default where available if no preference was saved. The user
  can disable it in Settings, and an existing choice is preserved. While enabled, saving a standalone link or requesting a reading copy can transmit its URL
  (including the query) and connection data directly to a public HTTPS site and
  allowed redirects. It does not go through an Enfold server. Assess whether
  automatic or manually requested URL transfers qualify for a user-initiated/consent exception;
  do not apply a generic WebView exception to this direct fetcher.
- **Models:** The Mandarin Vosk model is delivered at installation; ML Kit OCR
  is bundled. The optional text models are delivered on demand through Google
  Play. Inference, captured content, and recordings remain on-device. The
  [Play Asset Delivery disclosure](https://developer.android.com/guide/playcore/asset-delivery#data-safety)
  documents app version and device metadata collected for delivery and updates,
  encrypted in transit, not shared onward. Reconcile the exact Play Console
  declarations with the resolved SDKs and active tracks. The delivery library
  adds the `dataSync` foreground-service capability for pack extraction.
  The SDK's AndroidX WorkManager dependency also uses the normal
  `WAKE_LOCK` and `ACCESS_NETWORK_STATE` permissions during scheduled delivery.
  Neither permission grants access to captures or prompts.
- **Android backup:** Application-level Android backup is disabled. User-chosen
  exports may land in a cloud document provider under that provider's terms.
