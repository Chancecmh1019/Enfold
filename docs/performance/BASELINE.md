# On-device performance baseline

Start from recovery commit `59a787a9749a2aeb845a195c7b6b3c4f397666ea` (short `59a787a`).
This change adds observability only. Do not change optimization, model lifecycle,
thread count, OCR scheduling, scaling, timeout policy, or the inference grammar
until the real-phone baseline is captured. The baseline preview uses the existing
model-enabled debug variant; a new non-debuggable preview comes afterwards.

## Real-phone procedure

On a spare ARM64 phone, use the pinned baseline APK with both offline models.
Do not uninstall the production app to make room for this preview.
In Settings > Diagnostics run Test model twice (first use and repeat), then
Test text recognition twice. Copy each block separately and label first run
versus repeat. Leave the phone normally charged, keep other captures idle,
and note whether battery saver is on. A debug-signed APK cannot replace a
differently signed installation. No user captures, prompts or output text are
included in the diagnostics or `EnfoldPerf` logs.

The OCR fixture is rendered from bundled source at 1080 × 1920 and saved to a
disposable, separate Room database and file store. The test calls the same
recognizer and database completion path as regular captures; its database
timing is measured on that isolated database, not on a loaded user inbox.
Fixture construction is outside OCR timing. The model uses the current
organizer and a fixed 720-character input with no memory context.

Model milliseconds distinguish queue wait, first copy/verification, model
load, native context creation, prefill, first token from native start, and total.
Generation throughput excludes the first token; an incomplete prefill does not
report a rate. Disk copy measures copying, verifying and flushing the model
file, not subsequent demand paging. OCR reports the last decoded page
dimensions for a PDF and the total number of pages passed to recognition.

| Workload | Device | Build / variant | First run | Repeat | Status |
| --- | --- | --- | --- | --- | --- |
| LLM | Not recorded | Baseline debug preview | — | — | Awaiting physical phone |
| OCR | Not recorded | Baseline debug preview | — | — | Awaiting physical phone |

Targets are not measurements. Do not substitute emulator or host timings.

## Source audit before optimization

- The old preview builds the model-enabled `assembleDebug`; Enfold's CMake
  file has no build-type override. Actual compiler flags and the runtime
  optimization bit must be measured before claiming which kernels are at -O0.
- Enfold disables native architecture selection and links ggml statically.
  This alone does not prove the emitted ARM instructions or the active
  runtime variants. Inspect effective flags and CPU backends on the ARM64 build.
- Native code loads and frees a model and context for each request and specifies
  three generation and prefill threads. The runtime diagnostic separates these
  costs; it does not claim that repeated requests page in all weights from disk.
- The legacy inference path has a 120-second native budget and a separate
  150-second Kotlin processing budget. Queue time is already outside the latter
  on the pinned baseline.
- The OCR client is acquired and closed per item. This does not prove the
  underlying ML Kit model has a cold load on each request.
- The image decoder caps the longest edge at 2400 pixels. At 1080 × 8000
  the API 28+ target is 324 × 2400; older devices choose a power-of-two sample.
  Effect on recognition accuracy still needs the long-screen regression.
- OCR and speech share an inference exclusion lock on memory-constrained
  devices; where overlap is allowed they can compete for cores. The OCR queue
  is serialized and each store change can trigger a scan of organizer job files.
  The amount of contention and scan cost on a phone are not yet measured.

Local ARM64 NDK r28c configuration of the same CMake project in Debug found no
`-O` option in the compile commands for `local_ai.cpp`, `ggml-cpu.c`, or
`vec.cpp` (Clang default: no optimization). The JNI source compiled with
those flags. This is direct cross-compile evidence, not a kernel or
on-device latency measurement. The pinned upstream Android example sets
`CMAKE_BUILD_TYPE=Release`, enables dynamic CPU variants, and loads backends
from the app's native library directory. Those are follow-up changes, not
baseline settings.
