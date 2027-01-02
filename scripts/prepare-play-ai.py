#!/usr/bin/env python3
"""Stage the pinned public Play model inputs without signing credentials."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[1]
CATALOG = json.loads((ROOT / "gradle/play-ai-inputs.json").read_text())
APACHE = ROOT / "androidApp/src/main/assets/licenses/Qwen3.5-0.8B-APACHE-2.0.txt"


def matches(path, size, digest):
    if path.is_symlink() or not path.is_file() or (size is not None and path.stat().st_size != size):
        return False
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest() == digest


def fetch(url, path, size, digest):
    if matches(path, size, digest):
        return
    partial = path.with_suffix(path.suffix + ".part")
    try:
        if partial.exists() or partial.is_symlink():
            partial.unlink()
        subprocess.run(["curl", "--fail", "--silent", "--show-error", "--location",
                        "--proto", "=https", "--proto-redir", "=https", "--retry", "3",
                        "--connect-timeout", "20", "--max-time", "420", "--max-filesize",
                        str(size if size is not None else 1 << 20), url, "--output", str(partial)], check=True)
        if not matches(partial, size, digest):
            raise ValueError(f"Unexpected upstream bytes for {path.name}")
        partial.replace(path)
    finally:
        partial.unlink(missing_ok=True)


def stage(item):
    pack, source, revision, name = (item[key] for key in ("pack", "source", "revision", "file"))
    assets = ROOT / pack / "src/main/assets"
    assets.mkdir(parents=True, exist_ok=True)
    base = (source if pack == "play_speech" else f"https://huggingface.co/{source}/resolve/{revision}")
    fetch(f"{base}/{name}", assets / name, item["bytes"], item["sha256"])
    license_file = assets / item["legal"][0]
    if pack == "play_lfm":
        fetch(f"{base}/LICENSE", license_file, None, item["licenseSha256"])
    else:
        license_file.unlink(missing_ok=True)
        shutil.copyfile(APACHE, license_file)
    attribution = {
        "play_lfm": "Liquid AI LFM2.5-1.2B-Instruct GGUF",
        "play_granite": "IBM Granite 4.0 H 1B GGUF",
        "play_realigned": "Lazarus-Ai ReAligned Qwen3.5 0.8B; based on Qwen3.5-0.8B by the Qwen team",
        "play_speech": "Alpha Cephei Vosk Small Chinese 0.22",
    }
    original = "The upstream model file is distributed without modification."
    notice = assets / item["legal"][1]
    notice.unlink(missing_ok=True)
    notice.write_text(f"{attribution[pack]}\nSource: {source}\nRevision: {revision}\n{original}\nSee {license_file.name}.\n",
                      encoding="utf-8")
    print(f"Staged {pack} ({item['bytes']:,} bytes).", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--lfm-terms-reviewed", action="store_true")
    options = parser.parse_args()
    if not options.lfm_terms_reviewed:
        parser.error("Confirm eligibility and redistribution terms before preparing the release bundle.")
    with ThreadPoolExecutor(max_workers=4) as pool:
        list(pool.map(stage, CATALOG))
    subprocess.run(["python3", "-B", str(ROOT / "scripts/verify-play-ai-inputs.py"),
                    "--lfm-terms-reviewed"], check=True)
