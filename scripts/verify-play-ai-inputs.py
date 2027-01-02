#!/usr/bin/env python3
"""Offline preflight for already staged, redistribution-approved pack inputs."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
MAX_PACK = 1_500_000_000
GEMMA_NOTICE = "Gemma is provided under and subject to the Gemma Terms of Use found at gemma.ai/resources/terms"


def sha256(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def manifest():
    return json.loads((ROOT / "gradle/play-ai-inputs.json").read_text(encoding="utf-8"))


def metadata_errors(entries):
    errors = []
    expected = {"play_lfm25_26b", "play_granite_dense", "play_lfm2_700m", "play_gemma3_1b", "play_lfm2_12b", "play_speech"}
    if len(entries) != len(expected) or {item["pack"] for item in entries} != expected:
        errors.append("Unexpected, duplicate, or missing pack.")
    owners = {}
    for item in entries:
        pack = item["pack"]
        if item.get("licenseKind") not in ("lfm", "apache", "gemma") or not item.get("attribution"):
            errors.append(f"{pack}: missing attribution or unexpected license.")
        for name in [item["file"], *item["legal"]]:
            if name in owners:
                errors.append(f"Duplicate bundle asset {name}: {owners[name]} and {pack}.")
            owners[name] = pack
        if not 0 < item["bytes"] < MAX_PACK:
            errors.append(f"{pack}: beyond the conservative per-pack payload limit.")
        if Path(item["file"]).name != item["file"] or item["legal"] != [f"{pack}-LICENSE.txt", f"{pack}-NOTICE.txt"]:
            errors.append(f"{pack}: unexpected staged paths.")
        if not all(re.fullmatch(r"[a-f0-9]{64}", item[key]) for key in ("sha256", "licenseSha256")):
            errors.append(f"{pack}: invalid SHA-256 metadata.")
        if pack in expected:
            expected_mode = "install-time" if pack == "play_speech" else "on-demand"
            module = (ROOT / pack / "build.gradle.kts").read_text(encoding="utf-8")
            if (item["mode"] != expected_mode or f'deliveryType.set("{expected_mode}")' not in module
                    or 'id("com.android.ai-pack")' not in module or f'packName.set("{pack}")' not in module):
                errors.append(f"{pack}: unexpected delivery configuration.")
    return errors


def payload_errors(item):
    pack = item["pack"]
    assets = ROOT / pack / "src/main/assets"
    names = [item["file"], *item["legal"]]
    if not assets.is_dir() or set(path.name for path in assets.iterdir()) != set(names):
        return [f"{pack}: stage only {', '.join(names)}."]
    for name in names:
        path = assets / name
        if path.is_symlink() or not path.is_file():
            return [f"{pack}: refusing non-regular or linked input {name}."]
    payload = assets / item["file"]
    license_file = assets / item["legal"][0]
    notice_file = assets / item["legal"][1]
    if payload.stat().st_size != item["bytes"] or sha256(payload) != item["sha256"]:
        return [f"{pack}: model size or SHA-256 differs."]
    if any(not 0 < path.stat().st_size <= 1 << 20 for path in (license_file, notice_file)):
        return [f"{pack}: invalid legal file size."]
    if sha256(license_file) != item["licenseSha256"]:
        return [f"{pack}: wrong LICENSE.txt."]
    notice = notice_file.read_text(encoding="utf-8")
    if item["source"] not in notice or item["revision"] not in notice:
        return [f"{pack}: NOTICE.txt must identify the pinned source and revision."]
    if item["licenseKind"] == "gemma" and GEMMA_NOTICE not in notice:
        return [f"{pack}: required Gemma distribution notice is missing."]
    return []


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--metadata-only", action="store_true", help="No staged assets are required.")
    parser.add_argument("--lfm-terms-reviewed", action="store_true", help="Assert redistribution review was completed.")
    args = parser.parse_args()
    entries = manifest()
    errors = metadata_errors(entries)
    if not errors and not args.metadata_only:
        if not args.lfm_terms_reviewed:
            errors.append("LFM distribution terms must be reviewed first.")
        else:
            for item in entries:
                errors.extend(payload_errors(item))
    if errors:
        print("\n".join(errors), file=sys.stderr)
        return 1
    print("Verified pinned Play pack metadata. No payload verification performed." if args.metadata_only
          else "Verified all staged Play pack payloads and legal input files.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
