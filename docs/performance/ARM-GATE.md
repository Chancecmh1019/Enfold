# ARM release-preview gate (steps 1 and 2)

The owner supplied the baseline below from a Nothing A069P (SDK 37). The
measurement used the built-in Diagnostics fixture, ReAligned Qwen3.5-0.8B
Q4_K, three threads and a pre-existing verified model file. The new preview
keeps that fixture, model, grammar, batch size, threads and job scheduling
unchanged.

| Step | Build | Threads | Instruction / source tokens | Prefill tok/s | Generation tok/s | First token | Total elapsed | Peak RSS |
| --- | --- | ---: | --- | --- | --- | --- | --- | --- |
| Baseline, owner measurements | Debuggable, unoptimized | 3 | Not split (749 prompt tokens) | Not valid: 6.31 shown for interrupted prefill | No generation | No token | 209,908 ms | Not measured |
| 1–2: optimize and enable ARM dot product / FP16 | Non-debuggable preview | 3 | Not split at this gate | Awaiting owner measurement | Awaiting owner measurement | Awaiting owner measurement | Awaiting owner measurement | Not measured |
| 3–7 | Not started | | | | | | | |

The original run waited 89,488 ms, loaded in 1,501 ms, and spent 118,729 ms in
prefill before timing out without a token. The original rate divided **all**
prompt tokens by the elapsed time even on a timeout; it is not proof of the
completed-token rate. New diagnostics include the number of successfully
decoded prompt tokens and do not report a full-prompt rate for a partial
prefill. Baseline OCR took 181 ms (decode 29 ms, recognize 142 ms, lock wait
0 ms); this work does not alter OCR.

The reference is [Open Essential at b6ff737](https://github.com/X0D4N/Open-Essential/tree/b6ff737):
`build.gradle.kts`, `src/main/cpp/CMakeLists.txt`, `src/main/cpp/llama_jni.cpp`,
and `src/main/java/com/craft/capturespace/ai/{Native,LocalAi}.kt`. See NOTICE
for the MIT license. There are no corresponding reference speed figures.
Unlike the reference, an unreadable or incomplete ARM feature list is
rejected before library loading. In addition to dot product and FP16, the
ARM target enables LSE atomics, CRC32 and RDM; the feature gate checks them
on all reported ARM CPUs (they can execute inference threads). No GPU or
network permission is involved.

CI checks the actual Android ggml and JNI commands for effective `-O3`,
the `armv8.2-a+dotprod+fp16` target, DOTPROD/FP16 compiler feature probes, all
packaged 64-bit ELF alignments, and the absence of networking permissions.
The app reports the CMake configuration flags and `llama_print_system_info()`
for runtime confirmation. CI validation is not evidence of phone speed.

On the same phone, use Settings > Diagnostics > Test model. Paste the second
run as the warm result; paste the first as well if it copied the model.
Keep the same energy mode if known. This preview uses a CI debug signing
certificate, not the release key; it cannot update an app with an unrelated
certificate. Android checks signatures for the application ID across users;
a work profile is not a way to install an incompatible signature. Do not
uninstall an installation with captures or other state to run this test.
Use the original A069P for this gate only if its current installation can be
replaced without data loss. A clean second device can test compatibility but
does not replace the A069P comparison.

Target: at least 60 prefill tok/s, not a measured expectation. Below 30,
inspect the saved compile evidence and device report before proceeding.
Do not change batch size, threads, queue behavior, instructions, sampler
or session lifetime until the physical-device gate is recorded.
