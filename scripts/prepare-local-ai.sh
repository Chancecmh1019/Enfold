#!/usr/bin/env bash
# Fetch immutable inputs at build time, never on a user's device.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
work="$root/androidApp/build/local-ai-inputs"
assets="$root/local_ai/src/main/assets"
engine=c5d32a1369bd50305e1371f745d0068dea36de29
engine_sha=843652055f79d794d783542f992394cb44836aa70287d28c85876afbb179dbe3
model=9447f74101aeb4e93621884dfa36ee8effb8831b
sha=57d1997790d1744fba5b40a7317df71ea5e2acee28c47e78f0cce39c0703f8cf
name=Qwen3.5-0.8B-Q4_0.gguf
publisher=ggml-org/Qwen3.5-0.8B-GGUF
engine_only=false
case "${1:-}" in
  "") ;;
  --engine-only) engine_only=true ;;
  --realigned)
    assets="$root/androidApp/src/reAlignedPreview/assets"
    publisher=Lazarus-Ai/ReAligned-Qwen3.5-0.8B-GGUF
    model=79c9a4ab055e2eebcd41b766f938c9dfe9890dcc
    sha=06d1b6697ce4ed1a6441b085b766abc764c36aaacd71461a9c4faafa5545ffc6
    name=ReAligned-Qwen3.5-0.8B-Q4_K.gguf
    ;;
  *) echo "Usage: $0 [--realigned|--engine-only]" >&2; exit 2 ;;
esac
mkdir -p "$work"
if ! "$engine_only"; then mkdir -p "$assets"; fi
trap 'rm -f -- "$work/llama.tar.gz.part" "$assets/$name.part"' EXIT
if [[ ! -f "$work/llama.cpp-$engine/include/llama.h" ]]; then
  curl --fail --silent --show-error --location --retry 3 "https://codeload.github.com/ggml-org/llama.cpp/tar.gz/$engine" -o "$work/llama.tar.gz.part"
  printf '%s  %s\n' "$engine_sha" "$work/llama.tar.gz.part" | sha256sum --check
  tar -xf "$work/llama.tar.gz.part" -C "$work"
fi
if "$engine_only"; then exit 0; fi
if ! printf '%s  %s\n' "$sha" "$assets/$name" | sha256sum --check --status; then
  if [[ -n "${ENFOLD_VERIFIED_MODEL:-}" ]]; then
    cp -- "$ENFOLD_VERIFIED_MODEL" "$assets/$name.part"
  else
    curl --fail --silent --show-error --location --retry 3       "https://huggingface.co/$publisher/resolve/$model/$name" -o "$assets/$name.part"
  fi
  printf '%s  %s\n' "$sha" "$assets/$name.part" | sha256sum --check
  mv -- "$assets/$name.part" "$assets/$name"
fi
