# Play AI release bundle

The main Android release workflow builds this profile as an Android App Bundle.
Use the separately signed sideload APK outside Google Play. The application ID,
version, signing certificate and on-device inference engine are shared; only
the optional text model delivery channel differs. No weights are checked in.

## Prepare the external inputs

1. Review [Play for On-device AI](https://developer.android.com/google/play/on-device-ai)
   and the exact checkpoint and redistribution terms in the model catalog. Review
   [the pinned Liquid AI license](https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/blob/8ed288026e23958ad9dfa92d53ed773a8eee7125/LICENSE),
   including its commercial-use limitation, before authorizing that variant.
2. Run `python3 -B scripts/prepare-play-ai.py --lfm-terms-reviewed` once the
   distribution is approved. It stages only the pinned payload and pack-prefixed `<pack>-LICENSE.txt`
   and `<pack>-NOTICE.txt` in each module listed in `gradle/play-ai-inputs.json`.
   Unique paths prevent Bundletool from rejecting different licenses or notices across packs.
   Use the exact pinned Liquid license for LFM and the repository's canonical
   Apache-2.0 text at
   `androidApp/src/main/assets/licenses/Qwen3.5-0.8B-APACHE-2.0.txt` for the
   approved Apache-licensed models. Each notice must identify the upstream
   source and revision and retain all applicable upstream notices, attribution,
   and modification history. A hash or completed preflight is not an approval
   of redistribution.
3. Stage only the pinned inference engine: `bash scripts/prepare-local-ai.sh --engine-only`.
   This does not fetch legacy model weights. The existing native
   CPU and inference validation still applies. Test each in isolation:
   architecture, chat template, EOS, structured output, memory and latency can
   differ; a valid GGUF is not evidence that the pinned native engine can run it.
4. Run preflight locally before using the existing release signing setup:

   ```sh
   python3 -B scripts/verify-play-ai-inputs.py --metadata-only
   python3 -B scripts/verify-play-ai-inputs.py --lfm-terms-reviewed
   ./gradlew -PenfoldPlayAi=true -PenfoldLfmTermsReviewed=true -PenfoldPlayDataSyncReviewed=true :androidApp:bundleRelease
   ```

The three organizer packs are on demand; refreshing their status does not request
a download. Request exactly one after the user confirms. Explicitly cancel an
existing request or remove the previous pack before switching. Use Play's consent
interface when needed. Never treat a download request as a model activation:
re-resolve the returned asset path and verify the pinned size/SHA before loading.

Speech uses the existing Vosk ZIP and the supported install-time asset mechanism.
OCR stays in the existing bundled Chinese ML Kit dependency: the SDK owns and
loads its weights with the application, and this profile does not attempt to
repackage undocumented ML Kit internals. The app never sends captured content
to Play as part of requesting a model pack.

Before publication, inspect the merged manifest and signed bundle, including
transitive Play permissions, and verify that a Play-installed app can request,
activate, cancel and remove each candidate without another model arriving.
Confirm offline OCR and speech after install, signed update behavior and pack
absence/failure handling. Sideloaded apps intentionally cannot request Play
models in this adapter. Play Console acceptance and device compatibility must
be checked by a separately authorized test track; this profile does not submit
anything, change the signing key or approve licensing.


## Manifest and release blockers

The pinned AI Delivery library contains no uses-permission declarations in its
own AAR. Its Play Asset Delivery 2.3.0 dependency adds
`android.permission.FOREGROUND_SERVICE` and
`android.permission.FOREGROUND_SERVICE_DATA_SYNC`. Its WorkManager dependency
also uses the normal `WAKE_LOCK` and `ACCESS_NETWORK_STATE` permissions. Preserve
them only for the Play AI build so network constraints work during delivery. This profile requires an explicit build flag acknowledging the Play-only permission
and disclosure change. The main release workflow applies this profile. Inspect the actual merged manifest of the signed bundle
before accepting the profile. Do not suppress these permissions just to make
an offline APK check pass.

The app verifies the selected pack and runs a built-in synthetic inference
smoke test before activation. Failed or incomplete models are not presented
as ready, and no user capture is included in the smoke test. Changing models
waits for the old pack to disappear before requesting the next pack. The
native runtime reads the verified Play path without making a second copy.

The user must select a model explicitly in the guide or Settings. There is no
automatic choice and only one installed text-model target. Normal capture and
ML Kit OCR do not depend on selecting one. Play Console submission, prior
version-code availability on the intended track, and Android inference quality
have not been tested. Version 0.0.1 (1) is unchanged.
