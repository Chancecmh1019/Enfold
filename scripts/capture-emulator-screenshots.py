#!/usr/bin/env python3
"""Collect review screenshots from a fresh, isolated Android emulator."""

import hashlib
import json
from pathlib import Path
import re
import shlex
import struct
import subprocess
import sys
import tempfile
import time
import uuid
import xml.etree.ElementTree as ET
import zipfile
import zlib


PACKAGE = "com.enfold.studio"
ACTIVITY = f"{PACKAGE}/.MainActivity"
IMAGE_TITLE = "臺灣山徑"
PDF_TITLE = "Field notes.pdf"
LINK_TITLE = "Field guide"
TEXT_TITLE = "Trail journal"
COLLECTION_TITLE = "Weekend field notes"
ARCHIVE_NAME = "enfold-visual-review-fixture.zip"
REMOTE_ARCHIVE = f"/sdcard/Download/{ARCHIVE_NAME}"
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


def find_nodes(tree, package):
    return [node for node in tree.iter("node") if not package or node.get("package") == package]


def tap_label(label, package=PACKAGE, seconds=55):
    def matching_nodes():
        nodes = find_nodes(snapshot(), package)
        return nodes if any(label in node.get("text", "") or label in node.get("content-desc", "") for node in nodes) else None

    android_nodes = poll(f"tappable {label!r} in {package or 'system picker'}", matching_nodes, seconds)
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


def image_payload(palette, width, height, words):
    """Draw original monochrome editorial artwork with no external assets."""
    # Tiny geometric lettering used as part of the illustrative source image.
    glyphs = {
        "A": ("01110", "10001", "11111", "10001", "10001"),
        "E": ("11111", "10000", "11110", "10000", "11111"),
        "F": ("11111", "10000", "11110", "10000", "10000"),
        "G": ("01111", "10000", "10111", "10001", "01111"),
        "H": ("10001", "10001", "11111", "10001", "10001"),
        "I": ("11111", "00100", "00100", "00100", "11111"),
        "L": ("10000", "10000", "10000", "10000", "11111"),
        "N": ("10001", "11001", "10101", "10011", "10001"),
        "O": ("01110", "10001", "10001", "10001", "01110"),
        "R": ("11110", "10001", "11110", "10010", "10001"),
        "S": ("01111", "10000", "01110", "00001", "11110"),
        "T": ("11111", "00100", "00100", "00100", "00100"),
    }
    mask = set()
    scale = max(3, width // 128)
    for i, glyph in enumerate(words):
        for y, row in enumerate(glyphs.get(glyph, ())):
            for x, bit in enumerate(row):
                if bit == "1":
                    mask.add((i * 6 + x, y))

    sky, ridge, hill, ink = palette
    pixels = bytearray()
    for y in range(height):
        pixels.append(0)
        for x in range(width):
            front = height * 0.79 + abs((x + width * 0.15) % (width * 0.97) - width * 0.46) * 0.14
            back = height * 0.31 + abs(x - width * 0.65) * 0.42
            color = hill if y > front else ridge if y > back else sky
            label_x, label_y = x - (width - len(words) * 6 * scale) // 2, y - height // 6
            if label_x >= 0 and label_y >= 0 and (label_x // scale, label_y // scale) in mask:
                color = ink
            # An understated, deterministic paper grain is dimension-independent.
            grain = ((x * 11 ^ y * 17) % 7) - 3
            pixels.extend(max(0, min(255, component + grain)) for component in color)

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)

    return b"\x89PNG\r\n\x1a\n" + (
        chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(pixels))
        + chunk(b"IEND", b"")
    )


def pdf_payload():
    """Build a one-page PDF with an original field checklist and a valid xref."""
    content = b"""0.94 0.92 0.85 rg 0 0 420 540 re f
0.13 0.23 0.17 rg 45 458 330 2 re f
BT /F 28 Tf 45 484 Td (FIELD NOTES) Tj ET
BT /F 14 Tf 45 422 Td 25 TL (Leave only footprints.) Tj T*
(Bring water, a rain shell, and a small map.) Tj T*
(Meet at the north gate.) Tj ET
0.36 0.53 0.42 rg 45 236 330 36 re f
0.64 0.71 0.54 rg 45 190 248 28 re f
"""
    objects = (
        b"<< /Type /Catalog /Pages 2 0 R >>",
        b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 420 540] /Resources << /Font << /F 4 0 R >> >> /Contents 5 0 R >>",
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        f"<< /Length {len(content)} >>\nstream\n".encode() + content + b"endstream",
    )
    pdf = bytearray(b"%PDF-1.4\n%\xf8\xe6\xd9\xc2\n")
    offsets = []
    for i, obj in enumerate(objects, 1):
        offsets.append(len(pdf))
        pdf.extend(f"{i} 0 obj\n".encode() + obj + b"\nendobj\n")
    xref = len(pdf)
    pdf.extend(f"xref\n0 {len(offsets) + 1}\n0000000000 65535 f \n".encode())
    for offset in offsets:
        pdf.extend(f"{offset:010d} 00000 n \n".encode())
    pdf.extend(f"trailer\n<< /Size {len(offsets) + 1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode())
    return bytes(pdf)


def write_review_backup(path):
    """Use the public backup fixture format; never seed private app storage."""
    now = time.time_ns() // 1_000_000
    assets = {}
    records = []

    def add(kind, title, *, payload=None, name=None, mime=None, value=None, ocr=None, note=""):
        asset = hashlib.sha256(payload).hexdigest() if payload is not None else None
        if asset:
            assets[asset] = payload
        records.append(dict(
            id=str(uuid.uuid5(uuid.NAMESPACE_URL, f"https://example.com/enfold/visual-review/{title}")),
            kind=kind, title=title, source="share", note=note, text=value, name=name, mime=mime, asset=asset,
            created=now - len(records) * 86_400_000, trashed=False, ocrText=ocr, ocrCorrection=None, ocrPartial=False,
        ))

    add("image", IMAGE_TITLE,
        payload=image_payload(((216, 225, 209), (159, 184, 160), (106, 145, 129), (31, 73, 58)), 640, 425, "FOREST TRAIL"),
        name="forest-trail.png", mime="image/png", ocr="FOREST TRAIL",
        note="大雨過後，沿著步道慢慢走。 Follow the ridge after the rain.")
    add("image", "Trail gathering",
        payload=image_payload(((244, 226, 189), (219, 187, 131), (166, 130, 92), (91, 60, 43)), 640, 330, "NORTH GATE"),
        name="north-gate.png", mime="image/png", ocr="NORTH GATE")
    add("url", LINK_TITLE, value="https://example.com/field-guide")
    add("pdf", PDF_TITLE, payload=pdf_payload(), name="field-notes.pdf", mime="application/pdf",
        ocr="FIELD NOTES\nLeave only footprints.\nBring water, a rain shell, and a small map.\nMeet at the north gate.")
    paragraph = ("After the rain, the trail smells of wet leaves and cedar. "
                 "Pack a small map, enough water and a field notebook. 雨後山路帶著泥土與草木的氣息。\n")
    add("file", TEXT_TITLE, payload=(f"{TEXT_TITLE}\n" + paragraph * 340).encode(),
        name="captured-text.txt", mime="text/plain")
    add("image", "Ridge lookout",
        payload=image_payload(((225, 229, 220), (140, 161, 146), (64, 102, 88), (31, 73, 58)), 640, 355, ""),
        name="ridge.png", mime="image/png")

    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as backup:
        backup.writestr("manifest.json", json.dumps({"schemaVersion": 2, "recordCount": len(records)}))
        backup.writestr("records.jsonl", "".join(json.dumps(row, ensure_ascii=False) + "\n" for row in records))
        for name, payload in assets.items():
            backup.writestr(f"assets/{name}", payload)


def seed_library():
    with tempfile.TemporaryDirectory(prefix="enfold-review-") as directory:
        archive = Path(directory) / ARCHIVE_NAME
        write_review_backup(archive)
        shell("mkdir", "-p", "/sdcard/Download")
        adb("push", str(archive), REMOTE_ARCHIVE)

    shell("am", "start", "-W", "-n", ACTIVITY)
    poll("Enfold foreground", where_is_app)
    tap_label("Settings")
    tap_label("Import backup")
    # DocumentsUI can start in Recents, or restore Downloads from an earlier session.
    def choose_archive():
        tree = snapshot()
        if any(ARCHIVE_NAME in n.get("text", "") for n in tree.iter("node")):
            tap_label(ARCHIVE_NAME, package=None, seconds=5)
            return True
        for label in ("Show roots", "Open navigation drawer"):
            if any(label in n.get("content-desc", "") for n in tree.iter("node")):
                tap_label(label, package=None, seconds=5)
                tap_label("Downloads", package=None, seconds=12)
                tap_label(ARCHIVE_NAME, package=None, seconds=15)
                return True
        return False

    poll("Android document picker and fixture", choose_archive, seconds=50)
    poll("Enfold foreground after import", where_is_app)
    # The Settings navigation stays available while the import records are committed.
    tap_label("Inbox")
    wait_labels(IMAGE_TITLE)


def theme(dark):
    shell("cmd", "uimode", "night", "yes" if dark else "no")
    label = "-night-" if dark else "-notnight-"
    poll(f"{'dark' if dark else 'light'} Android theme indicator", lambda: label in config())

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
        "theme": "dark" if "-night-" in qualifiers else "light",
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
    theme(dark=False)
    shell("am", "start", "-W", "-n", ACTIVITY)
    captures = [capture(output, "00-phone-first-run", compact, "port", "Welcome to Enfold", "Skip", "Get started")]
    tap_label("Skip")
    captures.append(capture(output, "01-phone-light-empty", compact, "port", "Inbox", "Settings"))
    seed_library()

    # Exercise public library controls with the imported review fixture.
    tap_label("Timeline")
    captures.append(capture(output, "20-phone-light-timeline", compact, "port", IMAGE_TITLE, "Timeline"))
    tap_label("Cards")
    tap_label("Collections")
    captures.append(capture(output, "21-phone-light-collections-empty", compact, "port", "New collection"))
    tap_label("New collection")
    captures.append(capture(output, "22-phone-light-new-collection", compact, "port", "Collection name", "Create"))
    tap_label("Collection name")
    shell("input", "text", COLLECTION_TITLE.replace(" ", "%s"))
    tap_label("Create")
    tap_label(COLLECTION_TITLE)
    tap_label("Add captures")
    captures.append(capture(output, "23-phone-light-collection-picker", compact, "port", IMAGE_TITLE, "Done"))
    tap_label(IMAGE_TITLE)
    tap_label("Done")
    captures.append(capture(output, "24-phone-light-populated-collection", compact, "port", COLLECTION_TITLE, IMAGE_TITLE))
    tap_label(IMAGE_TITLE)
    tap_label("More options")
    captures.append(capture(output, "27-phone-light-collection-capture-actions", compact, "port", "Remove from collection"))
    shell("input", "keyevent", "KEYCODE_BACK")
    tap_label("Back")
    tap_label("Settings")
    tap_label("Export encrypted backup")
    captures.append(capture(output, "25-phone-light-encrypted-backup-dialog", compact, "port", "Backup password", "Confirm password"))
    shell("input", "keyevent", "KEYCODE_BACK")
    tap_label("Inbox")

    # Use the same local language as the approved design reference.
    shell("cmd", "locale", "set-app-locales", PACKAGE, "--user", "0", "--locales", "zh-TW")
    locale = shell("cmd", "locale", "get-app-locales", PACKAGE, "--user", "0")
    if not re.search(r"zh-(?:Hant-)?TW", locale, re.IGNORECASE):
        raise RuntimeError(f"App locale was not set to Traditional Chinese (Taiwan): {locale}")
    wait_labels("收件匣")
    captures.append(capture(output, "02-phone-light-wall", compact, "port", IMAGE_TITLE, "全部"))
    tap_label("收進 Enfold")
    captures.append(capture(output, "03-phone-light-add-sheet", compact, "port", "相片", "拍照", "匯入備份"))
    shell("input", "keyevent", "KEYCODE_BACK")
    tap_label(IMAGE_TITLE)
    captures.append(capture(output, "04-phone-light-image-detail", compact, "port", "返回", "更多", IMAGE_TITLE))
    tap_label("更多")
    captures.append(capture(output, "26-phone-light-capture-actions", compact, "port", "分享項目"))
    shell("input", "keyevent", "KEYCODE_BACK")

    # Preserve the same selection while rotating a phone-shaped window.
    display(1080, 1920, 420, rotation=1)
    captures.append(capture(output, "05-phone-landscape-image-detail", medium, "land", "返回", "更多"))
    tap_label("返回")
    display(1080, 1920, 420)
    theme(dark=True)
    captures.append(capture(output, "06-phone-dark-wall", compact, "port", IMAGE_TITLE, "全部"))
    tap_label("PDF")
    captures.append(capture(output, "07-phone-dark-pdf-filter", compact, "port", PDF_TITLE))
    tap_label(PDF_TITLE)
    captures.append(capture(output, "08-phone-dark-pdf-detail", compact, "port", "返回", "更多"))
    tap_label("返回")
    tap_label("文字")
    tap_label(TEXT_TITLE)
    captures.append(capture(output, "09-phone-dark-long-text-detail", compact, "port", "返回", TEXT_TITLE))
    tap_label("返回")
    tap_label("連結")
    captures.append(capture(output, "10-phone-dark-link-filter", compact, "port", LINK_TITLE, "example.com"))
    tap_label("全部")

    display(1440, 1920, 320)
    captures.append(capture(output, "11-medium-dark-grid", medium, "port", IMAGE_TITLE))
    display(1920, 1280, 240)
    captures.append(capture(output, "12-tablet-dark-wall", expanded, "land", IMAGE_TITLE, LINK_TITLE))
    tap_label(IMAGE_TITLE)
    captures.append(capture(output, "13-tablet-dark-image-detail", expanded, "land", "更多", IMAGE_TITLE))
    theme(dark=False)
    captures.append(capture(output, "14-tablet-light-image-detail", expanded, "land", "更多", IMAGE_TITLE))
    tap_label("設定")
    captures.append(capture(output, "15-tablet-light-settings", expanded, "land", "匯出 ZIP"))
    tap_label("垃圾桶")
    captures.append(capture(output, "16-tablet-light-trash", expanded, "land", "垃圾桶"))

    display(1080, 1920, 420)
    tap_label("收件匣")
    shell("settings", "put", "system", "font_scale", "2.0")
    poll("font scale 200%", lambda: float(shell("settings", "get", "system", "font_scale")) == 2.0)
    # The Inbox intentionally restores the previous selection. Close it before proving a wall screenshot.
    if has_labels(snapshot(), "返回", "更多"):
        tap_label("返回")
    captures.append(capture(output, "17-phone-light-200-percent-wall", compact, "port", "全部", IMAGE_TITLE))
    tap_label(IMAGE_TITLE)
    captures.append(capture(output, "18-phone-light-200-percent-image-detail", compact, "port", "返回", "更多"))
    sw, sh = captures[-1]["pixels"]
    shell("input", "swipe", sw // 2, sh * 7 // 8, sw // 2, sh // 3, 450)
    captures.append(capture(output, "19-phone-light-200-percent-ocr-and-note", compact, "port", "修正辨識文字", "筆記"))

    (output / "capture-metadata.json").write_text(
        json.dumps(
            {
                "sdk": shell("getprop", "ro.build.version.sdk"),
                "review_matrix": captures,
                "scope": "Android emulator visuals; no physical fold, system camera, launcher shortcut, share target, or API 26 runtime claim.",
                "fixtures": "Original procedural images, one-page PDF, reserved example.com link, and long-text attachment imported through the public ZIP flow; collection created using the app.",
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
