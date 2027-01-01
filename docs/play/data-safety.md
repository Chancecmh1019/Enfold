# Google Play Data safety worksheet

## Opt-in web reading review

A link request sends its address, query and connection metadata to the target
site and eligible redirect destinations, not to an Enfold server. Reassess
collection/sharing disclosures for this optional transfer on the final build;
do not assume automatic follow-on requests qualify for the user-initiated
exception. Do not file the historical offline answers for this variant.
The new network permission also removes the old UID-level socket barrier for
packaged SDKs. Compare actual traffic with web reading both disabled and
enabled, and audit packaged SDK telemetry on Play-services devices before
approval or submission. The [Play Data safety guide](https://support.google.com/googleplay/android-developer/answer/10787469)
requires reviewing third-party library behavior as well as app code.

Scope: Enfold M2.1, package `com.enfold.studio`. These are proposed answers and
release checks, not a submitted declaration. Review the exact artifact and all
active Play-distributed versions before filing.

| Form topic | Proposed answer / verification |
| --- | --- |
| Accounts | No app account or login; the Play account-deletion answers for apps that create accounts do not apply. |
| Captures and OCR contents | Notes, links, files, drafts, and OCR inputs and outputs processed and stored on-device are not collected or shared by Enfold. Google's [ML Kit Terms & Privacy](https://developers.google.com/ml-kit/terms) also distinguishes on-device inputs/outputs from SDK metrics. |
| Explicit export or support | A plain ZIP or password-encrypted backup is written through Android's picker to a user-chosen destination. The user may choose an off-device provider or explicitly share the original of a selected capture with another app. Neither action sends anything to Enfold by default. Apply Play's explicit user-initiated transfer rules to these flows; do not assume this exemption applies to SDK telemetry. A visit to GitHub support is separate from app data collection. |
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

The permission check establishes that Enfold's own UID cannot directly use
ordinary Internet sockets; Android permission checks do not establish what a
separately privileged service can send. Before choosing **No data collected**,
audit the resolved runtime dependencies and check the released artifact on a
device with Google Play services for delegation and telemetry, including first
use, repeated OCR, reboot, and network reconnection. A single offline session
or no observed packets is not enough to rule out delayed or delegated
reporting. If the behavior is unresolved, do not file a blanket no-collection
answer: complete the audit, reconcile the SDK provider's documented
collection with the final form, and align the privacy policy with the result.

Official references: [Play Data safety guide](https://support.google.com/googleplay/android-developer/answer/10787469)
and [User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311).

Review branch delta. RECORD_AUDIO is requested at Start only. Review
Vosk/JNA native components, audio handling, manual export and Calendar
handoff before any Play submission. The M2.1 rows above are historical.
