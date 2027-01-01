#!/usr/bin/env python3
"""Verify the unsigned Settings review build without depending on signing secrets."""

import argparse
from collections import defaultdict
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
from xml.etree import ElementTree as ET
from zipfile import ZipFile

APP = "com.enfold.studio"
ANDROID = "{http://schemas.android.com/apk/res/android}"
PERMISSIONS = frozenset(("android.permission.RECORD_AUDIO", "android.permission.FOREGROUND_SERVICE",
                         "android.permission.POST_NOTIFICATIONS", "android.permission.RECEIVE_BOOT_COMPLETED",
                         "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION",
                         APP + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"))
FAMILIES = frozenset(("arm64-v8a", "armeabi-v7a", "x86", "x86_64"))
LEGACY_JNA = frozenset(("armeabi", "mips", "mips64"))
NATIVE_LIBS = frozenset(("libandroidx.graphics.path.so", "libjnidispatch.so",
                         "libmlkit_google_ocr_pipeline.so", "libsqliteJni.so", "libvosk.so"))
LEGAL_PREFIXES = ("assets/dependency-licenses/", "assets/font-licenses/", "assets/licenses/")
OCR_PREFIX = "assets/mlkit-google-ocr-models/"
OCR_SUFFIXES = frozenset((".tflite", ".fb", ".pb", ".binarypb", ".bincfg", ".conv_model", ".lstm_model"))
MODEL_SUFFIXES = frozenset((".gguf", ".ggml", ".onnx", ".ort", ".safetensors", ".task", ".pte", ".litertlm",
                            ".tflite", ".pt", ".pth", ".ptl", ".ckpt", ".mdl", ".ark", ".fst", ".mlmodel",
                            ".mlpackage", ".npz", ".keras", ".h5", ".pb", ".onnx_data"))
POLICY_ASSET = "assets/privacy.json"
POLICY_SOURCE = Path(__file__).resolve().parents[1] / "androidApp/src/main" / POLICY_ASSET
RESOURCE_ASSETS = frozenset(("assets/dexopt/baseline.prof", "assets/dexopt/baseline.profm",
                            POLICY_ASSET))


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def check_manifest(root):
    require(root.tag == "manifest" and root.get("package") == APP, "Unexpected application ID")
    require(root.get(ANDROID + "versionCode") == "1", "Unexpected version code")
    require(root.get(ANDROID + "versionName") == "0.0.1", "Unexpected version name")
    sdk = root.find("uses-sdk")
    require(sdk is not None and sdk.get(ANDROID + "minSdkVersion") == "26"
            and sdk.get(ANDROID + "targetSdkVersion") == "36", "Unexpected Android SDK range")
    names = {n.get(ANDROID + "name") for n in root if n.tag.startswith("uses-permission")}
    require(names == PERMISSIONS, f"Unexpected permissions: {sorted(str(n) for n in names)}")
    app = root.find("application")
    require(app is not None and app.get(ANDROID + "debuggable") in (None, "false"), "APK is debuggable")
    require(app.get(ANDROID + "allowBackup") == "false", "Unexpected platform backup state")
    for node in [app, *app.findall("activity"), *app.findall("activity-alias")]:
        require(node.get(ANDROID + "resizeableActivity") != "false", "APK prevents window resizing")
        require(node.get(ANDROID + "screenOrientation") in (None, "unspecified"), "APK fixes screen orientation")
    require(all(n.get(ANDROID + "required") == "false" for n in root.findall("uses-feature")),
            "APK declares required hardware features")
    require(not any(n.get(ANDROID + "required") != "false" for n in app.findall("uses-library")),
            "APK declares unexpected required libraries")
    return sorted(names)


def check_entries(archive):
    names = archive.namelist()
    require(len(names) == len(set(names)) <= 100000, "Repeated or excessive ZIP entries")
    natives = defaultdict(set)
    ocr = []
    for entry in archive.infolist():
        name = entry.filename
        path = PurePosixPath(name)
        require(not path.is_absolute() and ".." not in path.parts and "\\" not in name,
                f"Invalid APK entry: {name}")
        if entry.is_dir():
            continue
        if name.startswith("lib/"):
            require(len(path.parts) == 3, f"Unexpected native path: {name}")
            _, abi, lib = path.parts
            require((abi in FAMILIES and lib in NATIVE_LIBS)
                    or (abi in LEGACY_JNA and lib == "libjnidispatch.so"),
                    f"Unexpected native library: {name}")
            require(entry.file_size > 0, f"Empty native library: {name}")
            natives[abi].add(lib)
        elif name.startswith(OCR_PREFIX):
            require(path.suffix in OCR_SUFFIXES and 0 < entry.file_size < 8 << 20,
                    f"Unexpected bundled OCR asset: {name}")
            ocr.append(name)
        elif name.startswith("assets/"):
            allowed = name in RESOURCE_ASSETS or (name.startswith(LEGAL_PREFIXES) and path.suffix in (".txt", ".md"))
            require(allowed and 0 < entry.file_size < 256 << 10, f"Unexpected application asset: {name}")
        else:
            require(path.suffix.lower() not in MODEL_SUFFIXES, f"Unexpected model payload: {name}")
    require(all(natives.get(abi) == NATIVE_LIBS for abi in FAMILIES), "Missing Android native family or runtime")
    require(any(name.endswith(".tflite") for name in ocr), "Bundled OCR assets were not found")
    require(POLICY_ASSET in names, f"Missing offline policy: {POLICY_ASSET}")
    require(archive.read(POLICY_ASSET) == POLICY_SOURCE.read_bytes(), "Packaged privacy policy differs")
    return sorted(ocr), {abi: sorted(libs) for abi, libs in sorted(natives.items())}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path, help="XML printed from this APK by apkanalyzer")
    parser.add_argument("apk", type=Path)
    parser.add_argument("revision", help="Full Git revision of the APK checkout")
    args = parser.parse_args()
    require(re.fullmatch("[a-f0-9]{40}", args.revision), "Full checkout revision required")
    permissions = check_manifest(ET.parse(args.manifest).getroot())
    with ZipFile(args.apk) as archive:
        ocr, natives = check_entries(archive)
    with args.apk.open("rb") as source:
        digest = hashlib.file_digest(source, "sha256").hexdigest()
    result = dict(applicationId=APP, versionName="0.0.1", versionCode=1, minSdk=26, targetSdk=36,
                  sourceRevision=args.revision, unsignedApkSha256=digest, unsignedApkBytes=args.apk.stat().st_size,
                  permissions=permissions, nativeFamilies=sorted(FAMILIES), nativeLibraries=natives, bundledOcr=ocr)
    print(json.dumps(result, sort_keys=True, indent=2))


if __name__ == "__main__":
    main()
