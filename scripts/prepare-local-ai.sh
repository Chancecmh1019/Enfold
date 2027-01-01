#!/usr/bin/env bash
# Fetch immutable inputs at build time, never on a user's device.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
work="$root/androidApp/build/local-ai-inputs"
assets="$root/local_ai/src/main/assets"
mkdir -p "$work" "$assets"
engine=c5d32a1369bd50305e1371f745d0068dea36de29
engine_sha=843652055f79d794d783542f992394cb44836aa70287d28c85876afbb179dbe3
model=9447f74101aeb4e93621884dfa36ee8effb8831b
sha=57d1997790d1744fba5b40a7317df71ea5e2acee28c47e78f0cce39c0703f8cf
name=Qwen3.5-0.8B-Q4_0.gguf
trap 'rm -f -- "$work/llama.tar.gz.part" "$assets/$name.part"' EXIT
if [[ ! -f "$work/llama.cpp-$engine/include/llama.h" ]]; then
  curl --fail --silent --show-error --location --retry 3 "https://codeload.github.com/ggml-org/llama.cpp/tar.gz/$engine" -o "$work/llama.tar.gz.part"
  printf '%s  %s\n' "$engine_sha" "$work/llama.tar.gz.part" | sha256sum --check
  tar -xf "$work/llama.tar.gz.part" -C "$work"
fi
if ! printf '%s  %s\n' "$sha" "$assets/$name" | sha256sum --check --status; then
  if [[ -n "${ENFOLD_VERIFIED_MODEL:-}" ]]; then
    cp -- "$ENFOLD_VERIFIED_MODEL" "$assets/$name.part"
  else
    curl --fail --silent --show-error --location --retry 3       "https://huggingface.co/ggml-org/Qwen3.5-0.8B-GGUF/resolve/$model/$name" -o "$assets/$name.part"
  fi
  printf '%s  %s\n' "$sha" "$assets/$name.part" | sha256sum --check
  mv -- "$assets/$name.part" "$assets/$name"
fi
