#!/usr/bin/env bash
set -euo pipefail
tool=${1:?Supply the pinned bundletool JAR}
aab=${2:?Supply an AAB}
root=$(cd "$(dirname "$0")" && pwd)
mode=${4:-offline}
case "$mode" in offline|play-web) ;; *) echo "Unexpected bundle network profile." >&2; exit 2 ;; esac
case "${3:-}" in
  "") java "$root/VerifyBundleSigner.java" "$aab" 31077f1c6556a64a9c8fb70014324252e02cb9b17a9c271f5f7e1a32ee9b3ffa ;;
  --unsigned-premerge)
    if unzip -Z1 "$aab" | grep -Ei '^META-INF/[^/]+\.(SF|RSA|DSA|EC)$'; then
      echo "Expected an unsigned pre-merge bundle." >&2
      exit 1
    fi ;;
  *) echo "Unexpected verification mode." >&2; exit 2 ;;
esac
java -jar "$tool" validate --bundle="$aab"
config=$(java -jar "$tool" dump config --bundle="$aab")
grep -F PAGE_ALIGNMENT_16K <<< "$config"
manifest=$(mktemp)
trap 'rm -f -- "$manifest"' EXIT
java -jar "$tool" dump manifest --bundle="$aab" > "$manifest"
python3 -B "$root/check-release-security.py" "$mode" "$manifest"
python3 - "$manifest" "$aab" "$root/../androidApp/src/main/assets/privacy.json" "$mode" <<'PY'
from pathlib import Path
import sys
from xml.etree import ElementTree as ET
from zipfile import ZipFile

manifest = ET.parse(sys.argv[1]).getroot()
ns = "{http://schemas.android.com/apk/res/android}"
assert manifest.get("package") == "com.enfold.studio"
assert manifest.get(ns + "versionCode") == "1"
assert manifest.get(ns + "versionName") == "0.0.1"
sdk = manifest.find("uses-sdk")
assert sdk.get(ns + "minSdkVersion") == "26"
assert sdk.get(ns + "targetSdkVersion") == "36"
app = manifest.find("application")
activity = app.find("activity")
assert app.get(ns + "debuggable") != "true"
assert app.get(ns + "resizeableActivity") != "false"
assert activity.get(ns + "resizeableActivity") != "false"
assert activity.get(ns + "screenOrientation") in (None, "unspecified")
assert all(f.get(ns + "required") == "false" for f in manifest.findall("uses-feature"))
permissions = {p.get(ns + "name") for p in manifest if p.tag.startswith("uses-permission")}
expected_permissions = {
    "com.enfold.studio.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
    "android.permission.RECORD_AUDIO",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.RECEIVE_BOOT_COMPLETED",
    "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION",
}
if sys.argv[4] == "play-web":
    expected_permissions.add("android.permission.INTERNET")
assert permissions == expected_permissions, permissions
projection = next(s for s in app.findall("service") if s.get(ns + "name", "").endswith(".ScreenCaptureService"))
assert projection.get(ns + "exported") == "false"
assert projection.get(ns + "foregroundServiceType") in ("mediaProjection", "0x00000020", "0x20", "32")
with ZipFile(sys.argv[2]) as bundle:
    native = {entry.split("/")[2] for entry in bundle.namelist()
              if entry.startswith("base/lib/") and entry.endswith(".so")}
    assert native == {"arm64-v8a", "armeabi-v7a", "x86", "x86_64"}, native
    assert bundle.read("base/assets/privacy.json") == Path(sys.argv[3]).read_bytes(), "Bundled privacy policy differs"
    assert "base/assets/privacy.md" not in bundle.namelist() and "base/assets/privacy.zh-TW.md" not in bundle.namelist()
    dex = sorted((entry.filename, entry.file_size) for entry in bundle.infolist()
                 if entry.filename.startswith("base/dex/") and entry.filename.endswith(".dex"))
    assert dex, "The base module must contain DEX code"
    for name, size in dex:
        print(f"{name}: {size:,} uncompressed bytes")
    total = sum(size for _, size in dex)
    print(f"Base DEX total: {total:,} uncompressed bytes")
    if total > 10_000_000:
        print("Verify the applicable DEX optimization coverage metrics in Play Console.")
print("AAB manifest, distribution permissions, local privacy policy, and four ABIs verified.")
PY
