# On-device summarization release checklist

Enfold summarizes a selected capture only after a person requests it. It does not expose
a chat prompt, run tool calls, overwrite the source, or save the draft automatically.
Private, excluded and trashed captures do not get this action. A request uses at most
720 characters and generates at most 128 tokens. The interface labels the draft for review.
This text model is not an audio transcription model.

## Packaging

- Use NDK 28.2.13676358 and SDK CMake 3.22.1. CPU builds target arm64-v8a and x86_64.
  The rest of Enfold keeps its existing ABI coverage. Test a device or emulator for each
  distributed engine ABI.
- `bash scripts/prepare-local-ai.sh` fetches the pinned official upstream source and
  GGUF at build time and validates the model SHA-256. It never adds either to Git.
  Set `ENFOLD_VERIFIED_MODEL` to reuse an already downloaded copy.
- `./gradlew -PenfoldLocalAi=true :androidApp:bundleRelease` includes the install-time
  `local_ai` pack. Use the existing release signing environment. Ordinary debug and
  sideload builds omit the model and accurately report that it is unavailable.
- Inspect the AAB for `local_ai/assets/Qwen3.5-0.8B-Q4_0.gguf`; verify its size and SHA-256.
  Verify the installed base/splits have no Internet permission and 16 KiB native page
  alignment. Run bundletool local testing, then verify actual installation via Play's test track.
- Keep the app ID, signing key and version untouched until the owner authorizes a release.
  If version code 1 has already been used in this Play listing, publishing an update will
  require an unused higher version code.

## Provenance and distribution

- [Qwen3.5-0.8B](https://huggingface.co/Qwen/Qwen3.5-0.8B): Apache-2.0.
- [GGUF conversion by ggml-org](https://huggingface.co/ggml-org/Qwen3.5-0.8B-GGUF/tree/9447f74101aeb4e93621884dfa36ee8effb8831b):
  Q4_0 quantization of the Qwen weights; 563,036,064 bytes,
  SHA-256 `57d1997790d1744fba5b40a7317df71ea5e2acee28c47e78f0cce39c0703f8cf`.
- [llama.cpp](https://github.com/ggml-org/llama.cpp/tree/c5d32a1369bd50305e1371f745d0068dea36de29):
  MIT; linked CPU engine. License texts are included in the app under `assets/licenses/`.
- [Play for On-device AI](https://developer.android.com/google/play/on-device-ai):
  install-time delivery through Google Play, not an Enfold network request. This feature is
  documented as beta; confirm availability for this listing before declaring the release ready.
- [Google Play AI-generated content policy](https://support.google.com/googleplay/android-developer/answer/14094294):
  check the applicability and reporting requirement for Enfold, a multi-feature inbox.
  Do not assume the sole-feature summarization exception applies. This remains a release
  gate; no remote reporting pipeline or in-app reporting flow is included in this change.

## Device acceptance

Check flight-mode inference after Play installs the pack, cancellation, low storage/memory,
and removal of the package. The first inference copies the validated model into app-private
storage; allow about 563 MB in addition to the installed pack. Confirm localized summaries
with factual evaluation in English and Taiwanese Traditional Chinese. Also test that text,
OCR, backups and voice recording continue to work when the model is unavailable.
