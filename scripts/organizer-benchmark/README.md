# Enfold organizer host evaluation

This is a development-fixture comparison, not an Android measurement or a
release-quality claim. Test fixtures are synthetic text with mock OCR boxes;
no real captures, Android OCR execution, network requests from the app, or
phone measurements are involved. The variants share the pinned inference
runtime, checkpoint, 3 CPU threads, greedy sampling, and no saved preferences.

| Arm | Preparation | Prompt and response fields |
| --- | --- | --- |
| old | App legacy excerpt selection, 8 lines / 720 chars | App legacy prompt, category and highlights (up to four excerpts) |
| zh | App structured OCR line extraction, worthiness gate, 24 lines / 900 chars | App Mandarin prompt, type and grouped source IDs |
| en | Same as zh | App English instructions, still requesting a Traditional Chinese title |
| zh-example | Same as zh | App Mandarin instructions plus its single supplied example |

Each structured arm skips model inference on a gate decision. A valid empty
section list also counts as an abstention. Parse errors, native failures,
and truncated generations are never treated as correct abstentions. All
cases contribute to line recall, including failed and gated cases. Precision
counts raw original IDs, translated from the app's merged/clipped excerpts.
The old arm has no predicted content type and its category is not counted as a
type prediction. If an old excerpt does not align verbatim with the fixture,
that case is flagged; its unmapped IDs are not guessed. Structural validation
uses the Android app's actual parser, not a more permissive host parser.

The host evaluates the app's Kotlin sources and its exact JNI generation unit;
Android resource ID declarations and the JNI bridge are substituted, and
`org.json:json:20250517` stands in for Android's platform JSON classes.
It does not exercise package delivery, native Android flags or memory access,
ML Kit geometry generation, database persistence, or rendering. The source
SHA-256 list and timing rows identify exactly what ran. Compiling for x86-64
uses AVX2 in this environment, not the phone's ARM instructions. The shared
host may vary in load. Three parallel CPU-pinned shards accelerate collection;
their wall times are not an isolated speed comparison. For latency, run the
serial command with no other workloads and report the host result as such.

## Reproduce

Use Linux x86-64, JDK 17 or later, CMake, Ninja, g++, Python 3, and the Kotlin
compiler/stdlib in the project's pinned Gradle distribution (point to its
`lib` directory). Acquire the pinned engine and checkpoint via Enfold's
`scripts/prepare-local-ai.sh --realigned` or verify the same files yourself.
Do not commit the checkpoint, downloaded JARs, or build output.

```bash
./build-host.sh /path/to/enfold /path/to/llama.cpp-c5d32a1369bd50305e1371f745d0068dea36de29 /path/to/gradle/lib
./run-host.sh /path/to/enfold-organizer-zh-tw.json /path/to/ReAligned-Qwen3.5-0.8B-Q4_K.gguf \
  06d1b6697ce4ed1a6441b085b766abc764c36aaacd71461a9c4faafa5545ffc6 /tmp/enfold-realigned-serial.jsonl
./score-host.py /tmp/enfold-realigned-serial.jsonl
```

For the 30-case CPU-pinned run on a host where CPUs 0–8 are available,
replace `run-host.sh` with `run-shards.sh` and the JSONL path with an output
prefix. The collector preserves the case ID, arm, selected original IDs, raw
synthetic output and numeric timings. Rows can be scored independently after
the expected number of unique cases for each arm have finished. Report no
winner from partial rows.

Both the fixture and prompt variants were designed as development material;
findings must be checked again on fresh real-world-like input. A flashier
view or higher precision from abstaining more does not compensate for worse
recall on useful inputs.

## Prefix-state experiment

Using the same mapped ReAligned checkpoint and engine, the prefix probe ran
one fixed instruction/synthetic event pair at 3 threads. The first 128 of
210 tokens matched exactly at a tokenizer boundary. Saving that sequence
occupied 21,778,036 bytes. After clearing the context, restoring the prefix
and decoding the remaining tokens gave the same top token and identical
logits on all three trials. See `prefix-result.txt` for timings.

This is a host-side feasibility check, with a shared host and an in-memory
buffer inside one compatible context. It excludes the initial prefix work
and does not demonstrate performance or memory headroom on a phone.
Do not serialize user text, enable a production prefix cache or assume
a buffer can be moved between different model revisions or context settings.

Build and run after `build-host.sh`:

```bash
c++ -O3 -std=c++17 -I"$LLAMA_SRC/include" -I"$LLAMA_SRC/ggml/include" \
    probe-prefix.cpp -Lbuild/bin -Wl,-rpath,'$ORIGIN/build/bin' -lllama -lggml -o probe-prefix
./probe-prefix "$MODEL_PATH" probe-prefix.txt probe-full.txt
```
