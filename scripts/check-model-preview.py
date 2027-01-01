#!/usr/bin/env python3
"""Verify the exact bundled fixtures and native engine in the model preview."""
import hashlib
from pathlib import Path
import sys
import zipfile

pins = {
    "assets/ReAligned-Qwen3.5-0.8B-Q4_K.gguf": "06d1b6697ce4ed1a6441b085b766abc764c36aaacd71461a9c4faafa5545ffc6",
    "assets/vosk-model-small-cn-0.22.zip": "3af8b0e7e0f835ae9d414ce5df580237a3cfb08d586c9fbbb0f7ff29ad5b14ba",
}
apk = Path(sys.argv[1])
with zipfile.ZipFile(apk) as archive:
    engine = archive.read("lib/arm64-v8a/libenfold_ai.so")
    if b"-O3 -march=armv8.2-a+dotprod+fp16" not in engine:
        raise SystemExit("Missing optimized ARM build information in packaged JNI")
    if "assets/licenses/open-essential-mit.txt" not in archive.namelist():
        raise SystemExit("Missing the Open Essential MIT notice")
    for name, expected in pins.items():
        with archive.open(name) as content:
            if hashlib.file_digest(content, "sha256").hexdigest() != expected:
                raise SystemExit(f"Bundled fixture hash mismatch: {name}")
        print(f"Verified bundled fixture: {name}")
with apk.open("rb") as content:
    print("Verified APK SHA-256:", hashlib.file_digest(content, "sha256").hexdigest())
