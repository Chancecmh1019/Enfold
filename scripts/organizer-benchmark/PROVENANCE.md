# Host run provenance

- Code snapshot: Enfold [41ec7d9](https://github.com/Chancecmh1019/Enfold/commit/41ec7d98d411727f02fd5b8dcfdd1af2a365b2f7), equivalent to the benchmark checkout. Exact
  digest for each compiled app source is in `source-sha256.txt`.
- Inference engine: Enfold's pinned llama.cpp
  `c5d32a1369bd50305e1371f745d0068dea36de29`; see the repository's preparation
  script for its archive checksum.
- Input fixture: 30 author-labeled synthetic zh-TW cases, file SHA-256
  `e90f6f4944b01c58b19cb0d1808d1e8a730dc59a70ef1f466c034a602bb13e32`.
- Host: x86-64 AMD EPYC 9V74, nine logical CPUs exposed. C++ compiler Debian
  GCC 14.2.0, CMake 3.22.1, Eclipse Temurin OpenJDK 21.0.13.1. CPU only.
- Engine flags from the ggml-cpu build and JNI call:
  `-O3 -fPIC -msse4.2 -mf16c -mfma -mbmi2 -mavx -mavx2`.
  AVX2 and LLAMAFILE were enabled; this is not an ARM or Android measurement.
- Three CPU-pinned shards at 0–2, 3–5 and 6–8, with consecutive fixture
  offsets 0, 10 and 20. Within each case the order was old, zh, en,
  zh-example. Each model call has a 90-second host budget. Model mapping
  and grammar sampling are included in the native timings; converting them
  to a phone-speed claim is not valid.
- The host uses `org.json:json:20250517`; parser acceptance may differ from
  Android's platform JSON implementation on malformed edge cases. Resource
  ID stubs have no render or translation behavior. Captured text in
  JSONL is synthetic fixture text or its generated output, not user data.

## Stage A/B isolation

Measured all 30 fixtures independently of the model: 86/86 gold source
identifiers survived input preparation. The screen worthiness gate skipped
one of the four gold-abstention cases and none of the 26 non-abstention
cases. It missed the settings, calendar and garbled-interface fixtures;
none contained a false extracted fact. This specifically tests the app's
preprocessing on authored text with normalized mock OCR geometry, not ML Kit
accuracy. These measurements do not justify revising thresholds on the
same fixtures and claiming held-out performance.

`StageAProbe.kt` is the isolated test entry point; it compiles as a Kotlin
friend of the harness jar. The resulting per-case rows are in `stage-a.jsonl`.
