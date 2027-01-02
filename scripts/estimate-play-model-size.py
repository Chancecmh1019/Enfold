#!/usr/bin/env python3
"""Estimate ZIP compression of the exact staged weights without copying them."""
from concurrent.futures import ThreadPoolExecutor
import json
from pathlib import Path
import zlib

ROOT = Path(__file__).resolve().parents[1]
inputs = json.loads((ROOT / "gradle/play-ai-inputs.json").read_text())

def estimate(item):
    model = ROOT / item["pack"] / "src/main/assets" / item["file"]
    compressor = zlib.compressobj(wbits=-15)
    result = 0
    with model.open("rb") as fd:
        while data := fd.read(4 * 1024 * 1024):
            result += len(compressor.compress(data))
    result += len(compressor.flush())
    return item["pack"], item["bytes"], result

if __name__ == "__main__":
    with ThreadPoolExecutor(max_workers=3) as pool:
        estimates = list(pool.map(estimate, inputs))
    for pack, raw, compressed in estimates:
        print(f"{pack}: {raw:,} raw bytes, {compressed:,} estimated ZIP bytes")
    print(f"Combined weights estimate: {sum(row[2] for row in estimates):,} bytes, excluding base APK and metadata.")
