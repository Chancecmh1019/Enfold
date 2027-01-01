"""Offline inventory of one resolved runtime graph and matching packaged artifacts."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import sys
import xml.etree.ElementTree as ET
from zipfile import BadZipFile, ZipFile

APP = "com.enfold.studio"
ANDROID = "{http://schemas.android.com/apk/res/android}"
SURFACE = {
    ("activity", APP + ".MainActivity", None),
    ("service", APP + ".TextCaptureTile", "android.permission.BIND_QUICK_SETTINGS_TILE"),
    ("receiver", "androidx.profileinstaller.ProfileInstallReceiver", "android.permission.DUMP"),
}


def require(value):
    if not value:
        raise ValueError("Unexpected inventory")


def graph(report, variant):
    require("BUILD SUCCESSFUL" in report and "FAILED" not in report)
    sections = re.split(r"(?m)^" + variant + r"RuntimeClasspath - .*\n", report)
    require(len(sections) == 2)
    coordinates = set()
    for raw in sections[1].split("\n\n", 1)[0].splitlines():
        match = re.fullmatch(r"[ |]*[+\\]--- (.+)", raw)
        require(match)
        node = re.sub(r" \((\*|c)\)$", "", match[1])
        if node == "project :shared":
            continue
        source, arrow, chosen = node.partition(" -> ")
        group, artifact, *versions = source.split(":")
        require(len(versions) <= 1)
        version = versions[0] if versions else ""
        if arrow:
            version = chosen
        for part in (group, artifact, version):
            require(re.fullmatch(r"[a-zA-Z0-9_.-]+", part))
        require(not version.lower().startswith("latest") and "snapshot" not in version.lower())
        coordinates.add(f"{group}:{artifact}:{version}")
    require(coordinates)
    return sorted(coordinates)


def manifest(root):
    require(root.get("package") == APP)
    permissions = {n.get(ANDROID + "name") for n in root if n.tag.startswith("uses-permission")}
    require(permissions == {"android.permission.RECORD_AUDIO", APP + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"})
    app = root.find("application")
    require(app is not None and app.get(ANDROID + "allowBackup") == "false")
    exported = set()
    for item in app:
        if item.tag not in {"service", "receiver", "activity", "activity-alias", "provider"}:
            continue
        flag = item.get(ANDROID + "exported")
        require(flag in ("true", "false") or (flag is None and item.find("intent-filter") is None))
        if flag == "true":
            name = item.get(ANDROID + "name")
            require(name)
            if name.startswith("."):
                name = APP + name
            elif "." not in name:
                name = APP + "." + name
            exported.add((item.tag, name, item.get(ANDROID + "permission")))
    require(exported == SURFACE)
    return sorted(permissions)


def inventory(archive):
    paths = archive.namelist()
    require(len(set(paths)) == len(paths) <= 100000)
    hashes = {}
    for name in paths:
        path = PurePosixPath(name)
        require(not path.is_absolute() and ".." not in path.parts and "\\" not in name and ":" not in name)
        if name.startswith(("assets/dependency-licenses/", "assets/font-licenses/", "lib/")) and not name.endswith("/"):
            require(0 < archive.getinfo(name).file_size <= 256 << 20)
            with archive.open(name) as entry:
                hashes[name] = hashlib.file_digest(entry, "sha256").hexdigest()
    for prefix in ("assets/dependency-licenses/", "assets/font-licenses/", "lib/"):
        require(any(name.startswith(prefix) for name in hashes))
    return hashes


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("variant", choices=["debug", "release"])
    parser.add_argument("report", type=Path)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--source-revision", help="Full Git revision of the APK checkout")
    args = parser.parse_args()
    require(args.source_revision is None or re.fullmatch(r"[0-9a-f]{40}", args.source_revision))
    coordinates = graph(args.report.read_text(encoding="utf-8-sig"), args.variant)
    permissions = manifest(ET.parse(args.manifest).getroot())
    with ZipFile(args.apk) as apk:
        entries = inventory(apk)
    with args.apk.open("rb") as binary:
        identity = hashlib.file_digest(binary, "sha256").hexdigest()
    result = dict(variant=args.variant, apkSha256=identity, dependencies=coordinates,
                  permissions=permissions, entries=entries)
    if args.source_revision is not None:
        result["sourceRevision"] = args.source_revision
    print(json.dumps(result, indent=2, sort_keys=True))


if __name__ == "__main__":
    try:
        main()
    except (OSError, BadZipFile, ET.ParseError, ValueError, RuntimeError, KeyError):
        sys.exit("Inventory rejected. Check configuration, resolved versions, manifest and packaged notices.")
