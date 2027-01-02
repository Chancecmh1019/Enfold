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
LICENSES = ROOT / "androidApp/src/main/assets/licenses"
APACHE = LICENSES / "Qwen3.5-0.8B-APACHE-2.0.txt"
GEMMA = LICENSES / "Gemma-3-TERMS.md"
LFM_LICENSE = "https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/resolve/8ed288026e23958ad9dfa92d53ed773a8eee7125/LICENSE"
GEMMA_NOTICE = "Gemma is provided under and subject to the Gemma Terms of Use found at gemma.ai/resources/terms"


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
    if item["licenseKind"] == "lfm":
        fetch(LFM_LICENSE, license_file, None, item["licenseSha256"])
    else:
        license_file.unlink(missing_ok=True)
        shutil.copyfile({"apache": APACHE, "gemma": GEMMA}[item["licenseKind"]], license_file)
    notice = assets / item["legal"][1]
    notice.unlink(missing_ok=True)
    text = (f"{item['attribution']}\nSource: {source}\nRevision: {revision}\n"
            f"The upstream file is distributed without further modification by WAM Studio.\nSee {license_file.name}.\n")
    if item["licenseKind"] == "gemma":
        text += GEMMA_NOTICE + "\nGemma and its derivatives are subject to Section 3.2 use restrictions.\n"
    notice.write_text(text, encoding="utf-8")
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
