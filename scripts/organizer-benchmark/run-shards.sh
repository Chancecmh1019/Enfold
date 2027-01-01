#!/usr/bin/env bash
# This configuration requires nine logical CPUs available as 0–8.
set -euo pipefail
[[ $# -ge 4 && $# -le 5 ]] || {
  echo "Usage: $0 FIXTURES MODEL SHA256 OUT_PREFIX [VARIANT_LIST]" >&2; exit 2;
}
harness="$(cd "$(dirname "$0")" && pwd)"
fixtures="$(realpath "$1")"
model="$(realpath "$2")"
prefix="$(realpath -m "$4")"
variants="${5:-old,zh,en,zh-example}"
pids=()
for shard in 0 1 2; do
  [[ ! -e "$prefix.$shard.jsonl" ]] || { echo "Shard $shard already exists" >&2; exit 2; }
done
for shard in 0 1 2; do
  cpus="$((shard * 3))-$((shard * 3 + 2))"
  ENFOLD_BENCH_OFFSET="$((shard * 10))" taskset -c "$cpus" "$harness/run-host.sh" "$fixtures" "$model" "$3" \
    "$prefix.$shard.jsonl" "$variants" 10 >"$prefix.$shard.stdout" 2>"$prefix.$shard.log" &
  pids+=("$!")
done
failed=0
for pid in "${pids[@]}"; do wait "$pid" || failed=1; done
(( failed == 0 )) || { echo "At least one inference shard failed; partial rows retained" >&2; exit 1; }
cat "$prefix".{0,1,2}.jsonl >"$prefix.jsonl"
"$harness/score-host.py" "$prefix.jsonl" >"$prefix.summary.json"
