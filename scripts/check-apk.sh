#!/usr/bin/env bash
set -euo pipefail
apk=${1:?Supply an APK}
mode=${2:-offline}
verification=${3:-}
case "$verification" in ""|--release) ;; *) echo "Unknown verification scope" >&2; exit 2 ;; esac
case "$mode" in offline|sideload|play-web) ;; *) echo "Unknown APK check mode" >&2; exit 2 ;; esac
tools="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/36.0.0"
"$tools/zipalign" -c -P 16 -v 4 "$apk"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
if [[ "$verification" == --release ]]; then
    root=$(cd "$(dirname "$0")" && pwd)
    "${ANDROID_HOME}/cmdline-tools/latest/bin/apkanalyzer" manifest print "$apk" > "$work/release-manifest.xml"
    python3 -B "$root/check-release-security.py" "$mode" "$work/release-manifest.xml"
fi
unzip -q "$apk" -d "$work"
# Android's 16 KB page-size target applies to 64-bit ABIs. ZIP alignment is
# still checked above for every uncompressed native library, including 32-bit.
while IFS= read -r -d '' lib; do
    case "${lib#"$work"/}" in
        lib/arm64-v8a/*|lib/x86_64/*|lib/riscv64/*) ;;
        *) continue ;;
    esac
    readelf -lW "$lib" | python3 -c 'import sys; levels = [int(l.split()[-1], 16) for l in sys.stdin if l.strip().startswith("LOAD ")]; sys.exit(not levels or min(levels) < 16384)'
    printf '16 KB ELF segment alignment verified: %s\n' "${lib#"$work"/}"
done < <(find "$work" -name '*.so' -print0)
permissions=$("$tools/aapt" dump permissions "$apk")
printf '%s\n' "$permissions"
expected='android\.permission\.(RECORD_AUDIO|POST_NOTIFICATIONS|RECEIVE_BOOT_COMPLETED|FOREGROUND_SERVICE|FOREGROUND_SERVICE_MEDIA_PROJECTION)|com\.enfold\.studio\.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
if [[ "$mode" != offline ]]; then
    expected+='|android\.permission\.INTERNET'
    grep -F "uses-permission: name='android.permission.INTERNET'" <<< "$permissions"
fi
if grep '^uses-permission' <<< "$permissions" | grep -Ev "name='($expected)'"; then
    echo 'Unexpected permission' >&2
    exit 1
fi
if grep -Eq "android\.permission\.(ACCESS_NETWORK_STATE|ACCESS_WIFI_STATE|CAMERA)" <<< "$permissions"; then exit 1; fi
if [[ "$mode" == offline ]] && grep -Fq "android.permission.INTERNET" <<< "$permissions"; then exit 1; fi
