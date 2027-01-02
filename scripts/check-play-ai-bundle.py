#!/usr/bin/env python3
"""Verify the signed bundle really contains the pinned AI delivery modules."""
import hashlib
import json
from pathlib import Path
import struct
import subprocess
import sys
from xml.etree import ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
DIST = "{http://schemas.android.com/apk/distribution}"

def verify_native_page_size(bundle, names):
    candidates = [name for name in names if name.startswith(("base/lib/arm64-v8a/", "base/lib/x86_64/"))
                  and name.endswith(".so")]
    assert candidates, "No 64-bit native libraries to verify"
    for name in sorted(candidates):
        data = bundle.read(name)
        assert data[:6] == b"\x7fELF\x02\x01", f"Unexpected 64-bit ELF header: {name}"
        offset = struct.unpack_from("<Q", data, 32)[0]
        entry_size, count = struct.unpack_from("<HH", data, 54)
        assert entry_size >= 56 and offset + entry_size * count <= len(data), name
        loads = 0
        for index in range(count):
            kind, _, file_offset, address, _, _, _, alignment = struct.unpack_from(
                "<IIQQQQQQ", data, offset + index * entry_size)
            if kind == 1:  # PT_LOAD
                loads += 1
                assert alignment >= 16_384 and (file_offset - address) % 16_384 == 0, name
        assert loads, name
    print(f"16 KiB ELF PT_LOAD alignment verified for {len(candidates)} actual AAB libraries.")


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
    verify_native_page_size(bundle, names)
    total_compressed = sum(info.compress_size for info in bundle.infolist())
    print(f"Total compressed AAB entry bytes: {total_compressed:,}.", flush=True)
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
        if item["licenseKind"] == "gemma":
            assert "Gemma is provided under and subject to the Gemma Terms of Use found at gemma.ai/resources/terms" in notice, pack
        pack_manifest = subprocess.check_output(["java", "-jar", tool, "dump", "manifest",
                                                 f"--bundle={path}", f"--module={pack}"])
        delivery = ET.fromstring(pack_manifest).find(f"{DIST}module/{DIST}delivery")
        assert delivery is not None and [node.tag for node in delivery] == [DIST + item["mode"]], pack
        compressed = sum(bundle.getinfo(name).compress_size for name in actual)
        assert compressed < 1_500_000_000, (pack, compressed)
        print(f"Verified {pack}: {item['mode']}, {item['bytes']:,} model bytes, {compressed:,} compressed pack bytes.")
    assert total_compressed < 4_000_000_000, "The bundle exceeds the conservative 4 GB compressed AI delivery preflight. Verify all generated download sizes before publishing."
