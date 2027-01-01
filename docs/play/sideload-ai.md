# Sideload model downloads

The optional sideload release downloads only the organizer chosen by the user.
It does not ask Play for asset packs, bundle organizer weights, use a remote
inference service, send captures, include telemetry, or request storage access.
Ordinary Enfold and Play AI builds retain their existing delivery and network
policies. The sideload profile is intended for an APK rather than Play upload.

## Build or verify

```sh
bash scripts/prepare-local-ai.sh --engine-only
# Optional: package the existing offline Mandarin speech recognizer.
bash scripts/prepare-test-speech.sh
./gradlew --no-daemon -PenfoldSideloadAi=true :androidApp:testDebugUnitTest :androidApp:lintRelease :androidApp:assembleRelease
```

The profile uses the existing release signing setup. A build without the
release key produces an unsigned APK for CI verification, not user
installation. Check the final manifest for INTERNET (the only added permission),
blocked cleartext, and unchanged package and version. Check alignment, signing
certificate, arm64-v8a and x86_64 engine libraries. No model or key is committed.

## Download behavior and source terms

Go to **Settings > Smart Models**, select one organizer and confirm its size.
The status includes progress, cancellation, retry and removal. Changing
organizers keeps saved captures and removes the previous organizer before
fetching another. Leave Enfold running during a download. If Android ends its
process, any interrupted partial file is discarded next time; there is no
foreground-service permission, background replay, or resumed transfer.

Requests use the [catalog's pinned upstream revisions](smart-model-catalog.md)
and only HTTPS destinations from the [Hugging Face CDN
list](https://huggingface.co/docs/hub/en/models-downloading) or documented [Xet
bridge](https://huggingface.co/blog/migrating-the-hub-to-xet). The server may
observe a regular model-download request and the connecting IP address. The app
does not transmit prompts, user fields or local library data. Files stay in
unbacked app-private storage, are streamed with exact byte and SHA-256 checks,
and are named as complete only after verification and atomic publication. The
existing on-device synthetic inference check still gates model activation. It
can fail on incompatible or memory-constrained hardware.

The model is fetched directly from its publisher repository in the user's app;
Enfold does not mirror or redistribute those organizer weights. The
confirmation offers the pinned source and license. Use of a model remains
subject to its own terms. LFM is subject to the [pinned Liquid AI
license](https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/blob/8ed288026e23958ad9dfa92d53ed773a8eee7125/LICENSE);
a separate redistribution authorization is still required before bundling
it in a Play asset pack. The optional speech ZIP is the pinned Apache-2.0
[Vosk Small Chinese model](https://alphacephei.com/vosk/models); this retains the
included license and the original ZIP. ML Kit OCR is unchanged and works
without an organizer download.

The unit suite uses fabricated byte sequences to cover redirect trust,
incorrect length, digest mismatch and cancellation. Verify actual downloads,
free space, offline inference, repeated switches, and cancel/retry on a
physical device before considering device behavior confirmed.

## Optional webpage text

Only the sideload profile can download reading copies; it reuses the network permission already declared by that profile. Standard and Play configurations neither expose the control nor initialize the service. The first-run Capture page and Settings share a default-off control. With consent, a newly saved standalone public link is queued; an existing link can be fetched explicitly from its detail. HTTP addresses are attempted over HTTPS only when the address uses the standard port, without modifying the saved URL. Redirects must also be HTTPS.

Only the requested URL and ordinary connection data go to the requested website and allowed redirect destinations. No capture text, note, account credential, cookie, audio or image is sent. Pages are not executed and embedded resources are not retrieved. The downloaded text stays on-device and is not a substitute for the original item. Reading copies are excluded from capture backups. Turning off the feature prevents new downloads and suppresses in-flight results. Deleting the item removes its copy. The reader bounds each request's time, redirects, body size and stored text; truncated copies are labeled. Captive portals, sign-in requirements, JavaScript-only pages, HTTP errors and unsupported responses may prevent retrieval. A failed, empty or URL-only response does not start local organization.
