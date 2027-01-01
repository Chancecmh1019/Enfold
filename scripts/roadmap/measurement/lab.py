"""Bounded lab smoke checks. Accept only a disposable, empty EnfoldLab AVD."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import time
from xml.etree import ElementTree as ET

APP = "com.enfold.studio"
CASES = {
    "migrationPreservesVersionOneCaptureAndIndex",
    "migrationFromVersionTwoKeepsOcrAndInitializesRecoveryFields",
    "migrationFromVersionThreeKeepsCapturesAndCascadesOnlyMembership",
    "upgradeKeepsOcrAndDefaultsWithoutFabricatingReviews",
    "migrateFiveToSixKeepsWholeHistoryPrivacyAndOriginals",
    "migration6To7PreservesExistingCaptures",
}
PROFILES = {
    "compact-light": ("no", "1.0", "420", "0"),
    "compact-dark-large": ("yes", "2.0", "420", "0"),
    "wide-light-large": ("no", "2.0", "240", "1"),
    "wide-dark": ("yes", "1.0", "240", "1"),
}
CHECKS = {"no_gms", "ime_listed", "restart", "restored", "host_migrations", *PROFILES}


def require(condition):
    if not condition:
        raise ValueError("Invalid or failed lab evidence")


def validate(record):
    require(type(record) is dict and set(record) == {"revision", "sha256", "checks", "low_ram"})
    for key, length in (("revision", 40), ("sha256", 64)):
        value = record[key]
        require(type(value) is str and len(value) == length and re.fullmatch("[0-9a-f]+", value))
    require(record["low_ram"] in ("true", "false", "unset"))
    checks = record["checks"]
    require(type(checks) is dict and set(checks) == CHECKS and all(v is True for v in checks.values()))


def unique(pairs):
    result = dict(pairs)
    require(len(result) == len(pairs))
    return result


def migrations(path):
    root = ET.parse(path).getroot()
    require(root.tag == "testsuite" and root.get("name") == APP + ".MigrationTest")
    require(all(root.get(k) == "0" for k in ("errors", "failures", "skipped")))
    tests = root.findall("testcase")
    require(len(tests) == len(CASES) and root.get("tests") == str(len(CASES)))
    require({case.get("name") for case in tests} == CASES)
    require(all(case.get("classname") == APP + ".MigrationTest" and len(case) == 0 for case in tests))
    return True


def adb(*args):
    result = subprocess.run(["adb", "-s", "emulator-5574", *args], capture_output=True, timeout=90, check=True)
    return result.stdout.decode("utf-8").strip()


def shell(command):
    return adb("shell", command)


def visible():
    # Never store a dump or print its node labels.
    for _ in range(3):
        time.sleep(1)
        dump = adb("exec-out", "uiautomator", "dump", "/dev/tty")
        if "<hierarchy" in dump and "</hierarchy>" in dump:
            xml = dump[dump.index("<hierarchy"):dump.index("</hierarchy>") + len("</hierarchy>")]
            nodes = [n for n in ET.fromstring(xml).iter("node") if n.get("package") == APP]
            if any(n.get("clickable") == "true" and n.get("enabled") == "true" for n in nodes):
                return True
    return False


def profile_settled(night, font, density, rotation):
    """Wait for Android to apply every setting before checking the app's accessibility tree."""
    orientation = "port" if rotation == "0" else "land"
    deadline = time.monotonic() + 25
    while time.monotonic() < deadline:
        actual = {
            "density": shell("wm density").endswith(": " + density),
            "font": shell("settings get system font_scale") == font,
            "theme": shell("cmd uimode night") == "Night mode: " + night,
            "lock": shell("wm user-rotation") == "lock " + rotation,
            "orientation": f"-{orientation}-" in shell("am get-config"),
        }
        if all(actual.values()) and visible():
            return True
        time.sleep(1)
    print(json.dumps({"profile": orientation, "checks": actual, "accessible": False}), file=sys.stderr)
    return False


def run(apk, revision, report):
    require(re.fullmatch("[0-9a-f]{40}", revision))
    with apk.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    checks = {"host_migrations": migrations(report)}
    require(adb("emu", "avd", "name").splitlines()[0] == "EnfoldLab")
    require(shell("getprop sys.boot_completed") == "1" and shell("getprop ro.kernel.qemu") == "1")
    require(shell("getprop ro.build.version.sdk") == "35")
    physical_density = shell("wm density")
    require(re.fullmatch(r"Physical density: \d+", physical_density) and shell("wm user-rotation") == "free")
    require(shell("settings get system font_scale") == "1.0" and shell("cmd uimode night") == "Night mode: no")
    require(not shell("pm list packages -3"))
    checks["no_gms"] = not shell("pm list packages com.google.android.gms")
    checks["ime_listed"] = bool(shell("ime list -s"))
    low_ram = shell("getprop ro.config.low_ram") or "unset"
    require("Success" in adb("install", "-t", str(apk)))
    try:
        shell("am start -W -n " + APP + "/.MainActivity")
        require(visible())
        for name, (night, font, density, rotation) in PROFILES.items():
            shell("wm density " + density)
            shell("wm user-rotation lock " + rotation)
            shell("cmd uimode night " + night)
            shell("settings put system font_scale " + font)
            checks[name] = profile_settled(night, font, density, rotation)
        old = shell("pidof " + APP)
        shell("am force-stop " + APP)
        shell("am start -W -n " + APP + "/.MainActivity")
        checks["restart"] = visible() and bool(old) and old != shell("pidof " + APP)
    finally:
        shell("wm density reset")
        shell("wm user-rotation free")
        shell("cmd uimode night no")
        shell("settings put system font_scale 1.0")
    checks["restored"] = (shell("wm density") == physical_density and shell("wm user-rotation") == "free"
                          and shell("cmd uimode night") == "Night mode: no"
                          and shell("settings get system font_scale") == "1.0")
    return dict(revision=revision, sha256=digest, checks=checks, low_ram=low_ram)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--verify", type=Path)
    parser.add_argument("--apk", type=Path)
    parser.add_argument("--revision")
    parser.add_argument("--migrations", type=Path)
    args = parser.parse_args()
    if args.verify:
        result = json.loads(args.verify.read_text(encoding="utf-8-sig"), object_pairs_hook=unique)
        validate(result)
    else:
        require(args.apk and args.migrations and args.revision)
        result = run(args.apk, args.revision, args.migrations)
        print(json.dumps(result, sort_keys=True))
        validate(result)


if __name__ == "__main__":
    try:
        main()
    except (ValueError, ET.ParseError, OSError, subprocess.SubprocessError, IndexError) as error:
        print(json.dumps({"failed": type(error).__name__}), file=sys.stderr)
        sys.exit(1)
