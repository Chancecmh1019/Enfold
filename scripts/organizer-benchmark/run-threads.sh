#!/usr/bin/env bash
# Host-only, sequential paired thread-count run. Never run alongside quality shards.
set -euo pipefail
[[ $# == 6 ]] || {
  echo "Usage: $0 REPO LLAMA FIXTURES MODEL EXPECTED_SHA256 OUTPUT_PREFIX" >&2; exit 2;
}
harness="$(cd "$(dirname "$0")" && pwd)"
repo="$(realpath "$1")"
llama="$(realpath "$2")"
fixtures="$(realpath "$3")"
model="$(realpath "$4")"
prefix="$(realpath -m "$6")"
java_home="${JAVA_HOME:?Set JAVA_HOME to the host JDK}"
printf '%s  %s\n' "$5" "$model" | sha256sum --check
[[ ! -e "$prefix.3.jsonl" && ! -e "$prefix.4.jsonl" ]]
cd "$harness"
source_path="$repo/androidApp/src/main/cpp/local_ai.cpp"
python3 - "$source_path" >generated/thread-test.cpp <<'PY'
import sys
from pathlib import Path
source = Path(sys.argv[1]).read_text()
for needle in ("value[2] = 3;", "config.n_threads = 3;", "config.n_threads_batch = 3;"):
    assert source.count(needle) == 1, needle
    source = source.replace(needle, needle.replace("3;", "4;"))
print(source, end="")
PY
c++ -std=c++17 -O3 -fPIC -shared -I"$java_home/include" -I"$java_home/include/linux" \
  -I"$llama/include" -I"$llama/ggml/include" -Igenerated generated/thread-test.cpp \
  -Lbuild/bin -Wl,-rpath,'$ORIGIN/build/bin' -lllama -lggml -o organizer-jni-4.so
export LD_LIBRARY_PATH="$harness/build/bin${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
classpath="$harness/organizer-benchmark.jar:$(cat generated/classpath.txt)"
for threads in 3 4; do
  library="$harness/organizer-jni.so"
  [[ $threads == 3 ]] || library="$harness/organizer-jni-4.so"
  taskset -c "${BENCH_THREAD_CPUS:-0-3}" "$java_home/bin/java" -classpath "$classpath" \
    com.enfold.studio.OrganizerBenchmarkKt "$fixtures" "$model" "$library" "$prefix.$threads.jsonl" zh-example 3 \
    >"$prefix.$threads.stdout" 2>"$prefix.$threads.log"
done
python3 - "$prefix" <<'PY'
import json
import sys
prefix = sys.argv[1]
results = {}
for n in (3, 4):
    with open(f"{prefix}.{n}.jsonl") as file:
        results[n] = {row["id"]: row for row in map(json.loads, file)}
if results[3].keys() != results[4].keys() or len(results[3]) != 3:
    raise ValueError("Missing or unpaired observations")
for case in results[3]:
    a, b = (results[n][case] for n in (3, 4))
    assert a["telemetry"]["threads"] == 3 and b["telemetry"]["threads"] == 4
    record = {"case": case, "same_output": a["raw_output"] == b["raw_output"]}
    for run in (a,b):
        t = run["telemetry"]
        record[t["threads"]] = {
            "state": run["state"],
            "prompt_tokens": t["prompt_tokens"],
            "generated_tokens": t["generated_tokens"],
            "prefill_tok_s": round(1e6*t["prefilled_tokens"]/t["prefill_us"], 2) if t["prefill_us"] else None,
            "generation_tok_s": round(1e6*t["generated_tokens"]/t["generation_us"], 2) if t["generation_us"] else None,
            "native_ms": round(t["native_total_us"]/1e3, 2),
        }
    print(json.dumps(record, ensure_ascii=False))
PY
