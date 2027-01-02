#!/usr/bin/env bash
set -euo pipefail
apk=${1:?Supply a sideload APK}
tools="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/36.0.0"
badging=$("$tools/aapt" dump badging "$apk")
grep -F "package: name='com.enfold.studio' versionCode='2' versionName='0.0.1'" <<< "$badging"
! grep -Eq '^application-debuggable|^uses-feature:|^uses-implied-feature:' <<< "$badging"
manifest=$("$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer" manifest print "$apk")
python3 - "$apk" "$manifest" <<'PY'
import sys
from xml.etree import ElementTree as ET
from zipfile import ZipFile

ns = "{http://schemas.android.com/apk/res/android}"
manifest = ET.fromstring(sys.argv[2])
assert manifest.find("application").get(ns+"usesCleartextTraffic") == "false"
with ZipFile(sys.argv[1]) as apk:
    names = set(apk.namelist())
    assert "assets/vosk-model-small-cn-0.22.zip" in names
    assert not any(name.endswith(".gguf") for name in names)
    for abi in ("arm64-v8a", "x86_64"):
        assert f"lib/{abi}/libenfold_ai.so" in names, abi
print("Sideload configuration: pinned offline speech, native inference, no bundled organizer and no cleartext.")
PY
