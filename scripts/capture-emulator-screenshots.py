#!/usr/bin/env python3
"""Collect review screenshots from a fresh, isolated Android emulator."""

import json
from pathlib import Path
import re
import shlex
import struct
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


PACKAGE = "com.enfold.studio"
ACTIVITY = f"{PACKAGE}/.MainActivity"
FIXTURE = "Forest notes"
CJK_FIXTURE = "臺灣山徑"
REMOTE_XML = "/sdcard/enfold-review-window.xml"


def adb(*args, binary=False, timeout=40):
    result = subprocess.run(
        ["adb", *args],
        check=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        timeout=timeout,
    )
    return result.stdout if binary else result.stdout.decode("utf-8", errors="replace").strip()


def shell(*args):
    return adb("shell", shlex.join(str(arg) for arg in args))


def display(width, height, density, rotation=0):
    shell("cmd", "window", "user-rotation", "lock", "0")
    shell("wm", "size", f"{width}x{height}")
    shell("wm", "density", density)
    shell("cmd", "window", "user-rotation", "lock", rotation)


def where_is_app():
    result = shell("dumpsys", "activity", "activities")
    return any(
        PACKAGE in line
        for line in result.splitlines()
        if "ResumedActivity" in line
    )


def snapshot():
    shell("rm", "-f", REMOTE_XML)
    shell("uiautomator", "dump", REMOTE_XML)
    xml = shell("cat", REMOTE_XML)
    return ET.fromstring(xml)


def has_labels(tree, *labels):
    accessible = [
        value
        for node in tree.iter("node")
        if node.get("package") == PACKAGE
        for value in (node.get("text", ""), node.get("content-desc", ""))
    ]
    return all(any(label in value for value in accessible) for label in labels)


def poll(description, condition, seconds=65):
    deadline = time.monotonic() + seconds
    last_error = None
    while time.monotonic() < deadline:
        try:
            value = condition()
            if value:
                return value
        except (ET.ParseError, subprocess.CalledProcessError, subprocess.TimeoutExpired) as error:
            last_error = error
        time.sleep(0.6)
    raise RuntimeError(f"Timed out waiting for {description}; last ADB failure: {last_error!r}")


def wait_labels(*labels):
    def ready():
        tree = snapshot()
        return tree if has_labels(tree, *labels) else None

    return poll(f"app labels {labels!r}", ready)


def tap_label(label):
    tree = wait_labels(label)
    android_nodes = [node for node in tree.iter("node") if node.get("package") == PACKAGE]
    exact = [
        node
        for node in android_nodes
        if label in (node.get("text", ""), node.get("content-desc", ""))
    ]
    partial = [
        node
        for node in android_nodes
        if label in node.get("text", "") or label in node.get("content-desc", "")
    ]
    for node in sorted(exact or partial, key=lambda item: item.get("clickable") != "true"):
        bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
        if bounds and node.get("enabled") != "false":
            x1, y1, x2, y2 = map(int, bounds.groups())
            if x2 > x1 and y2 > y1:
                shell("input", "tap", (x1 + x2) // 2, (y1 + y2) // 2)
                return
    raise RuntimeError(f"No tappable bounds for app label {label!r}")


def send_text(title, body):
    result = shell(
        "am", "start", "-W", "-n", ACTIVITY,
        "-a", "android.intent.action.SEND", "-t", "text/plain",
        "--es", "android.intent.extra.TEXT", f"{title}\n{body}",
    )
    if "Error:" in result:
        raise RuntimeError(result)
    wait_labels(title)


def png_dimensions(png):
    if not png.startswith(b"\x89PNG\r\n\x1a\n") or png[12:16] != b"IHDR":
        raise RuntimeError("adb screencap did not produce a PNG")
    return struct.unpack(">II", png[16:24])


def config():
    return shell("am", "get-config")


def width_dp(qualifiers):
    match = re.search(r"(?:^|-)w(\d+)dp(?:-|$)", qualifiers)
    return int(match.group(1)) if match else None


def capture(output, name, width_band, orientation, *labels):
    min_dp, max_dp = width_band

    def configuration_ready():
        qualifiers = config()
        width = width_dp(qualifiers)
        return qualifiers if width is not None and min_dp <= width < max_dp and f"-{orientation}-" in qualifiers else None

    qualifiers = poll(f"{orientation} window, {min_dp}–{max_dp - 1} dp", configuration_ready)
    poll("Enfold foreground", where_is_app)
    wait_labels(*labels)
    time.sleep(0.4)
    image = adb("exec-out", "screencap", "-p", binary=True)
    width, height = png_dimensions(image)
    if (width > height) != (orientation == "land"):
        raise RuntimeError(f"Wrong image orientation for {name}: {width}x{height}")
    (output / f"{name}.png").write_bytes(image)
    print(f"{name}: {width}x{height}; {qualifiers.splitlines()[0]}", flush=True)
    return {
        "file": f"{name}.png",
        "pixels": [width, height],
        "width_dp": width_dp(qualifiers),
        "configuration": qualifiers.splitlines()[0],
        "app_locale": shell("cmd", "locale", "get-app-locales", PACKAGE, "--user", "0"),
        "font_scale": shell("settings", "get", "system", "font_scale"),
        "observed_app_labels": labels,
    }


def review(apk, output):
    compact = (0, 600)
    medium = (600, 840)
    expanded = (840, 5000)
    adb("wait-for-device")
    if not adb("get-serialno").startswith("emulator-") or "1" not in {
        shell("getprop", "ro.kernel.qemu"), shell("getprop", "ro.boot.qemu")
    }:
        raise RuntimeError("Refusing to reset or reconfigure a non-emulator Android device")
    poll("Android boot completion", lambda: shell("getprop", "sys.boot_completed") == "1")
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    adb("install", "-r", apk, timeout=180)
    shell("pm", "clear", PACKAGE)
    shell("settings", "put", "system", "accelerometer_rotation", "0")
    shell("settings", "put", "system", "font_scale", "1.0")
    shell("cmd", "locale", "set-app-locales", PACKAGE, "--user", "0", "--locales", "en-US")

    display(1080, 1920, 420)
    send_text(CJK_FIXTURE, "大雨過後，山裡的風帶來草木氣息。 Field notes 🌿")
    send_text(FIXTURE, "Morning light through the trees — 臺灣山林，雨停了。 🌿")
    captures = [capture(output, "01-phone-portrait-inbox", compact, "port", FIXTURE, CJK_FIXTURE)]
    tap_label(FIXTURE)
    captures.append(capture(output, "02-phone-portrait-detail", compact, "port", "Original content"))

    # Keep the selected item while rotating and widening the live app window.
    display(1080, 1920, 420, rotation=1)
    captures.append(capture(output, "03-phone-landscape-detail", medium, "land", "Original content"))
    tap_label("Back")
    display(1440, 1920, 320)
    captures.append(capture(output, "04-medium-grid", medium, "port", FIXTURE, CJK_FIXTURE))
    display(1920, 1280, 240)
    captures.append(capture(output, "05-tablet-width", expanded, "land", FIXTURE))
    if not has_labels(snapshot(), "Original content"):
        tap_label(FIXTURE)
    captures.append(capture(output, "06-tablet-detail", expanded, "land", "Original content"))
    tap_label("Back")
    tap_label("Settings")
    captures.append(capture(output, "07-tablet-settings", expanded, "land", "Export ZIP"))
    tap_label("Trash")
    captures.append(capture(output, "08-tablet-trash", expanded, "land", "Trash is empty."))

    display(1080, 1920, 420)
    shell("cmd", "locale", "set-app-locales", PACKAGE, "--user", "0", "--locales", "zh-TW")
    locale = shell("cmd", "locale", "get-app-locales", PACKAGE, "--user", "0")
    if not re.search(r"zh-(?:Hant-)?TW", locale, re.IGNORECASE):
        raise RuntimeError(f"App locale was not set to Traditional Chinese (Taiwan): {locale}")
    tap_label("收件匣")
    captures.append(capture(output, "09-zh-tw-inbox", compact, "port", CJK_FIXTURE))

    shell("settings", "put", "system", "font_scale", "2.0")
    poll("font scale 200%", lambda: float(shell("settings", "get", "system", "font_scale")) == 2.0)
    captures.append(capture(output, "10-zh-tw-200-percent-inbox", compact, "port", CJK_FIXTURE))
    tap_label(CJK_FIXTURE)
    captures.append(capture(output, "11-zh-tw-200-percent-detail", compact, "port", "原始內容"))
    tap_label("設定")
    captures.append(capture(output, "12-zh-tw-200-percent-settings", compact, "port", "匯出 ZIP"))

    (output / "capture-metadata.json").write_text(
        json.dumps(
            {
                "sdk": shell("getprop", "ro.build.version.sdk"),
                "review_matrix": captures,
                "scope": "Android emulator display overrides; no physical fold, hardware, or API 26 runtime claim.",
            },
            ensure_ascii=False, indent=2,
        ) + "\n",
        encoding="utf-8",
    )


def main():
    if len(sys.argv) != 3:
        raise SystemExit("Usage: capture-emulator-screenshots.py APK OUTPUT_DIRECTORY")
    apk = Path(sys.argv[1]).resolve(strict=True)
    output = Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    try:
        review(str(apk), output)
    except Exception as error:
        (output / "failure.txt").write_text(f"{error!r}\n", encoding="utf-8")
        for filename, action in (
            ("failure-screen.png", lambda: adb("exec-out", "screencap", "-p", binary=True)),
            ("failure-logcat.txt", lambda: adb("logcat", "-d", "-t", "300").encode()),
            ("failure-window.txt", lambda: shell("dumpsys", "activity", "activities").encode()),
        ):
            try:
                (output / filename).write_bytes(action())
            except (subprocess.SubprocessError, OSError):
                pass
        raise


if __name__ == "__main__":
    main()
