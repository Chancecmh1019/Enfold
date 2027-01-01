#!/usr/bin/env bash
# Debug-only speech input. No runtime network access.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
dir="$root/androidApp/src/speechPreview/assets"
name=vosk-model-small-cn-0.22.zip
sha=3af8b0e7e0f835ae9d414ce5df580237a3cfb08d586c9fbbb0f7ff29ad5b14ba
mkdir -p "$dir"
if printf '%s  %s\n' "$sha" "$dir/$name" | sha256sum --check --status; then exit 0; fi
trap 'rm -f -- "$dir/$name.part"' EXIT
if [[ -n "${ENFOLD_VERIFIED_SPEECH:-}" ]]; then
    cp -- "$ENFOLD_VERIFIED_SPEECH" "$dir/$name.part"
else
    curl --fail --silent --show-error --location --retry 3 \
        "https://alphacephei.com/vosk/models/$name" -o "$dir/$name.part"
fi
printf '%s  %s\n' "$sha" "$dir/$name.part" | sha256sum --check
mv -- "$dir/$name.part" "$dir/$name"
