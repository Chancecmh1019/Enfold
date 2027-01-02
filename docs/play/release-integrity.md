# Release integrity verification

Two authorized distributions exist: the standard Google Play release with optional HTTPS webpage reading and the
separately built model-download sideload APK. Both use the same application ID,
version and pinned CI signer; they are not parallel installs. Switching variants
should be verified as an update in a disposable environment, not tested by
uninstalling on a user's device. The sideload build is allowed to use HTTPS; the
Play release adds only Internet permission for webpage reading, not model downloads.
It defaults to on in network-enabled distributions only when no choice was saved;
debug and explicitly offline builds remain offline.

## Automated enforcement

- The Android package manager requires compatible signing identity for an update.
  The signed APK jobs verify with `apksigner` and pin Enfold's release certificate
  by SHA-256. The AAB job verifies the bundled entries and certificate. Source
  builds or unsigned review artifacts do not prove publication identity.
- `check-release-security.py` reads the actual merged APK or base AAB manifest.
  It verifies the expected package/version, exact distribution permissions,
  no debug or test-only flags, no platform backup or cleartext, explicit
  externally visible components, protected Quick Settings services, the opt-in
  screen-capture alias and private activity/service, and both non-exported
  file providers with URI grants.
- The FileProvider XML limits camera output and sharing to their designated
  app-private subdirectories. The outbound capture share passes a read grant
  for the requested file.
- Media projection still requires the Android consent prompt. A launcher alias
  or Quick Settings tile does not grant it. Imported attachments are staged
  before user confirmation; the capture path checks supported types and content
  for supported media and documents and caps copied attachment data.
- Optional model downloads use HTTPS across an explicit host list and check the
  expected file size and SHA-256 before acceptance. This does not make
  general HTTPS webpage imports trusted model inputs.

## What remains a distribution decision

Android's [install-source information](https://developer.android.com/reference/android/content/pm/InstallSourceInfo)
is descriptive; it is not proof that a binary came from Play. Release
obfuscation makes inspection harder but does not establish app identity.
No installed-package denylist, accessibility block, crack detector, new
permission, Play API call, or fake attestation is added by these checks.
These are defensive package tests, not execution of cracking tools or proof that
all modified apps or compromised devices can be detected.

Use [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756)
and compare the **app signing** certificate used for delivered APKs separately
from the upload certificate. If eligible, use
[Google Play automatic protection](https://support.google.com/googleplay/android-developer/answer/10183279?hl=en-en)
for the Play release only. Installer checks and advanced anti-tamper protection
are different; advanced tamper protection is not offered to all developers.
Verify actual console availability, test-track install, offline launch, and
legitimate sideload separately. Do not assume a local APK is protected.

If Enfold later adds a high-value server action with a suitable privacy model,
[Play Integrity](https://developer.android.com/google/play/integrity/overview)
can have the server evaluate request-bound verdicts, including
[app and account integrity](https://developer.android.com/google/play/integrity/verdicts).
It is not a replacement for signing or for the documented official sideload
channel. This release does not have that backend or live Play evidence.
