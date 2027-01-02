#!/usr/bin/env python3
"""Verify the signed bundle really contains the pinned AI delivery modules."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys
from xml.etree import ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
DIST = "{http://schemas.android.com/apk/distribution}"

tool, path = sys.argv[1:]
entries = json.loads((ROOT / "gradle/play-ai-inputs.json").read_text())
with ZipFile(path) as bundle:
    names = set(bundle.namelist())
    expected_packs = {item["pack"] for item in entries}
    actual_packs = {name.split("/")[0] for name in names if name.endswith("/manifest/AndroidManifest.xml")} - {"base"}
    assert expected_packs == actual_packs, (actual_packs, expected_packs)
    assert {"base/lib/arm64-v8a/libenfold_ai.so", "base/lib/x86_64/libenfold_ai.so"} <= names
    assert not any(name.startswith("base/assets/") and (name.endswith(".gguf") or
                   name.endswith("vosk-model-small-cn-0.22.zip")) for name in names)
    for item in entries:
        pack = item["pack"]
        expected_assets = {f"{pack}/assets/{name}" for name in [item["file"], *item["legal"]]}
        actual = {name for name in names if name.startswith(f"{pack}/") and not name.endswith("/")}
        required = expected_assets | {f"{pack}/manifest/AndroidManifest.xml"}
        assert required <= actual <= required | {f"{pack}/assets.pb"}, f"Unexpected files in {pack}"
        member = f"{pack}/assets/{item['file']}"
        assert bundle.getinfo(member).file_size == item["bytes"], pack
        with bundle.open(member) as stream:
            assert hashlib.file_digest(stream, "sha256").hexdigest() == item["sha256"], pack
        assert hashlib.sha256(bundle.read(f"{pack}/assets/{item['legal'][0]}")).hexdigest() == item["licenseSha256"], pack
        notice = bundle.read(f"{pack}/assets/{item['legal'][1]}").decode("utf-8")
        assert item["source"] in notice and item["revision"] in notice, pack
        pack_manifest = subprocess.check_output(["java", "-jar", tool, "dump", "manifest",
                                                 f"--bundle={path}", f"--module={pack}"])
        delivery = ET.fromstring(pack_manifest).find(f"{DIST}module/{DIST}delivery")
        assert delivery is not None and [node.tag for node in delivery] == [DIST + item["mode"]], pack
        print(f"Verified {pack}: {item['mode']}, {item['bytes']:,} bytes.")
