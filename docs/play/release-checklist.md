# Google Play release checklist

Scope: the standard offline release of Enfold, `com.enfold.studio`, version name `0.0.1`, version code
`1`, Android 8.0+ (API 26). Phone, tablet, foldable, and supported ChromeOS
devices are in scope; Wear OS, TV, and Auto are not. No Play Console upload or submission is performed by this repository. Read the
[release audit and evidence](../GOOGLE_PLAY_AUDIT.md) before filling the forms.

## Build and device gates

- [ ] Download the signed release AAB and APK from a green CI run. The AAB is
  for Play upload; the universal APK is for sideloading. Compare the CI
  signer checks, confirm the APK is not debuggable, and keep all packaged ABIs.
  Play generates ABI splits for the bundle.
- [ ] Verify `targetSdk 36` and the package/version codes against the current
  [target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en-en).
  Play lists API 36 for new standard Android apps. Do not increment the
  version in M2.1. If Play already consumed code 1 for this package, stop:
  a later upload requires a higher code and owner approval.
- [ ] Check bundle page alignment and the APK's ZIP and 64-bit ELF alignment
  against [Android's 16 KB guide](https://developer.android.com/guide/practices/page-sizes).
  Play requires 16 KB compatibility for qualifying submissions targeting
  Android 15+ devices; the current guide states that incompatible updates
  cannot be released starting February 1, 2027. Also run on a 16 KB
  device/image when available;
  build inspection alone does not test load and runtime behavior.
- [ ] Test the release build at phone and tablet sizes and, before advertising
  those devices as verified, on a foldable and ChromeOS. Cover rotation,
  fold/unfold, arbitrary window resize, portrait/landscape, 200% system
  font, keyboard/mouse/IME reachability, in-app privacy access,
  interrupted draft and OCR restoration, partial PDF OCR, and offline OCR.
  Test the minSdk when a compatible device/image is available. Android 16
  [ignores layout restrictions on large screens for target API 36 apps](https://developer.android.com/about/versions/16/behavior-changes-16#adaptive-layouts);
  don't use device exclusions or orientation locks to conceal layout problems.

## Owner-only: Play App Signing

**Goal: preserve the existing self-distributed APK identity.** The app signing
key signs APKs installed on users' devices. The upload key only authenticates
what the owner submits. Signing the AAB with your existing key does **not**
make Google use that key for distribution.

1. Keep a secure private backup of the existing release keystore. The CI
   APK/AAB currently use that key. Its public certificate SHA-256 is
   `31077f1c6556a64a9c8fb70014324252e02cb9b17a9c271f5f7e1a32ee9b3ffa`.
2. In [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756),
   choose to **provide a copy of your own app signing key**, not a new
   Google-generated key. Play Help says new apps default to Google-generated
   quantum-ready hybrid signing and describes changing that choice under
   **Protected with Play → Play Store distribution → Play app signing →
   Manage Play app signing → Change key** before open testing or production.
   Follow the console's encrypted key export/import instructions (PEPK where
   offered). Use the PEPK tool and encryption material provided by Play for
   this app; do not submit an unencrypted keystore, commit the exported
   package, or change GitHub secrets for this step.
3. Confirm that the **app signing** certificate, not just the upload
   certificate, matches the pinned fingerprint. If the console registers a
   different **upload** certificate, the current CI AAB will not pass upload
   validation; register the current signer as the upload certificate if
   allowed by the chosen setup, or arrange a separately signed Play upload
   after approving a change to the workflow. Google recommends distinct
   keys for long-term security. Do not change the sideload APK key to fix
   an upload-key mismatch.
4. Do not proceed merely because the legacy certificate matches. Play's
   hybrid mode can use a different classical signing identity on Android 17+
   in addition to its post-quantum signature. If the Console cannot keep the
   intended certificate identity on both older Android and Android 17+,
   stop before rollout and resolve it with Play support. From a normal
   Play test track (not an Internal App Sharing re-signing), inspect
   the app-signing certificate(s) on Play-delivered APKs and verify update
   continuity against the CI APK on both version groups. Same package,
   compatible signer lineage, and acceptable version codes all matter.
   Do not rotate or upgrade a signing key without planning cross-channel updates.

## Distribution integrity and track test

- CI verifies package, version, release-only flags, permitted network access,
  the allowed externally visible components, and the pinned signer for the
  two signed APKs. It also verifies the signed AAB; the Play-delivered signing
  certificate is a separate owner check. See the
  [defensive verification notes](release-integrity.md).
- Do not enable Play-only installation requirements in the official sideload
  APK. Do not treat Android's installer-name field, a local list of installed
  packages, or code obfuscation as security attestation.
- [ ] For a Play-only release, check **Protected with Play** for
  [automatic protection](https://support.google.com/googleplay/android-developer/answer/10183279?hl=en-en).
  Confirm eligibility, installer protection, and any separate runtime
  anti-tamper option actually present before making a protection claim.
  Keep telemetry off unless its effect on privacy and Data safety is reviewed.
- [ ] Install the intended release from a regular Play test track on a
  Play-certified phone. Verify first launch offline, normal capture and backup,
  and signer/update continuity. Separately install the approved sideload
  artifact on a disposable phone and verify it does not require Play or block
  its official model-download flow. Document the exact artifact and outcome
  for each lane; a local AAB/APK verification pass is not a Play-origin test.

## Owner-only: listing, disclosures, and release

- [ ] Finish developer verification and required profile/contact details.
  Provide a real monitored support email in Play Console. Check the account's
  requirements for release and for [Android developer verification](https://developer.android.com/developer-verification)
  when distributing outside Play.
- [ ] Verify the [official Enfold Privacy Policy](https://enfoldone-official.pages.dev/privacy/) at a public,
  active, read-only, non-geofenced HTML URL with no login requirement.
  Verify it loads when signed out; add it in **App content** and confirm the
  app includes the same policy text and a working policy link. Do not use a PDF.
  Android packages the four-language website policy as an offline asset. See
  [Privacy policy release procedure](privacy.md) to check content parity.
  See the [User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311).
- [ ] Complete the [Data safety worksheet](data-safety.md) for the actual
  release, especially bundled ML Kit telemetry. Finish the applicable
  [App content declarations](https://support.google.com/googleplay/android-developer/answer/9859455):
  app access (no account restriction), ads (none), IARC content rating,
  target audience, and any other declarations required for the account.
  Choose the target audience deliberately; this checklist does not designate
  the app as directed to children.
- [ ] Paste both locales from the [store listing](store-listing.md). Supply
  the Play listing icon, feature graphic, and screenshots that reflect the
  real build (including the supported large-screen layout); the adaptive
  launcher icon in the APK does not replace the Play listing asset. Follow
  the [official image specifications](https://support.google.com/googleplay/android-developer/answer/9866151).
- [ ] Check **Device catalog** for unexpected requirements or exclusions on
  phones, tablets, foldables, and ChromeOS. Exclude form factors outside the
  agreed scope if needed. Upload the signed AAB to the appropriate test track
  and resolve all bundle, form-factor, and policy findings before rollout.
- [ ] If the account is a personal account created after November 13, 2023,
  check the [closed test requirement](https://support.google.com/googleplay/android-developer/answer/14151465):
  at least 12 testers opted in continuously for the preceding 14 days before
  applying for production access. Confirm actual eligibility in the account.

- [ ] Declare trader status by February 1, 2027, and complete the
  [MediaProjection foreground service declaration](https://support.google.com/googleplay/android-developer/answer/13392821)
  with a video of the actual flow. Verify the developer and privacy contacts.
- [ ] Confirm the exact DEX size and applicable optimization coverage in App
  Bundle Explorer, and review low-memory device results and the 2027-02-15
  [quality thresholds](https://support.google.com/googleplay/android-developer/answer/18852573).
  Do not treat a green lint result as policy or memory compliance.
- [ ] Review the Pre-launch report on the test-track upload and Android Vitals
  after release. Use staged rollout only for updates, not initial publication.
