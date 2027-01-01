#!/usr/bin/env bash
set -euo pipefail
[[ $# -ge 4 && $# -le 6 ]] || {
  echo "Usage: $0 FIXTURES.json MODEL.gguf EXPECTED_MODEL_SHA256 RESULTS.jsonl [VARIANTS] [LIMIT]" >&2; exit 2;
}
harness="$(cd "$(dirname "$0")" && pwd)"
[[ "$3" =~ ^[0-9a-f]{64}$ ]]
printf '%s  %s\n' "$3" "$2" | sha256sum --check >&2
sha256sum "$1" >&2
fixture="$(realpath "$1")"
model="$(realpath "$2")"
results="$(realpath -m "$4")"
export LD_LIBRARY_PATH="$harness/build/bin${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
java="${JAVA_HOME:?Set JAVA_HOME to the host JDK}/bin/java"
classpath="$(cat "$harness/generated/classpath.txt")"
cd "$harness"
"$java" -classpath "$harness/organizer-benchmark.jar:$classpath" com.enfold.studio.OrganizerBenchmarkKt \
  "$fixture" "$model" "$harness/organizer-jni.so" "$results" "${5:-old,zh,en,zh-example}" "${6:-30}"
