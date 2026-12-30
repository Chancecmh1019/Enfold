#!/usr/bin/env bash
set -euo pipefail
apk=${1:?Supply an APK}
tools="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/36.0.0"
"$tools/zipalign" -c -P 16 -v 4 "$apk"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
unzip -q "$apk" -d "$work"
while IFS= read -r -d '' lib; do
    readelf -lW "$lib" | python3 -c 'import sys; levels = [int(l.split()[-1], 16) for l in sys.stdin if l.strip().startswith("LOAD ")]; sys.exit(not levels or min(levels) < 16384)'
    printf '16 KB ELF segment alignment verified: %s\n' "${lib#"$work"/}"
done < <(find "$work" -name '*.so' -print0)
permissions=$("$tools/aapt" dump permissions "$apk")
printf '%s\n' "$permissions"
if grep -q "android.permission.INTERNET" <<< "$permissions"; then exit 1; fi
