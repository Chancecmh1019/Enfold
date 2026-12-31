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
COLLECTION_TITLE = "週末踏查"
COLLECTION_ID = str(uuid.uuid5(uuid.NAMESPACE_URL, "https://example.com/enfold/visual-review/collection"))
ARCHIVE_NAME = "enfold-visual-review-fixture.zip"
REMOTE_ARCHIVE = f"/sdcard/Download/{ARCHIVE_NAME}"
REMOTE_XML = "/sdcard/enfold-review-window.xml"
LAUNCHER = ""
SYSTEM_ANR_CLOSABLE = {"com.android.launcher3", "com.google.android.apps.nexuslauncher", "com.android.systemui"}
SYSTEM_ANR_REPAIRS = 0
MAX_SYSTEM_ANR_REPAIRS = 2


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


def resumed(package):
    result = shell("dumpsys", "activity", "activities")
    return any(
        f"{package}/" in line
        for line in result.splitlines()
        if "resumedactivity" in line.lower()
    )


def where_is_app():
    return resumed(PACKAGE)


def raw_snapshot():
    shell("rm", "-f", REMOTE_XML)
    shell("uiautomator", "dump", REMOTE_XML)
    return ET.fromstring(shell("cat", REMOTE_XML))


def close_system_anr():
    """Close only a known emulator system dialog; never suppress an Enfold ANR."""
    global SYSTEM_ANR_REPAIRS
    focus = shell("dumpsys", "window", "windows")
    match = re.search(r"mCurrentFocus=.*Application Not Responding: ([\w.]+)", focus)
    if not match:
        return False
    package = match.group(1)
    if package not in SYSTEM_ANR_CLOSABLE:
        raise RuntimeError(f"Foreground ANR left visible for diagnosis: {package}")
    if SYSTEM_ANR_REPAIRS >= MAX_SYSTEM_ANR_REPAIRS:
        raise RuntimeError(f"System ANR repeated after bounded recovery: {package}")
    tree = raw_snapshot()
    for node in tree.iter("node"):
        resource = node.get("resource-id", "")
        if node.get("package") == "android" and (
            resource == "android:id/aerr_close"
            or node.get("text", "") in {"Close app", "關閉應用程式"}
        ):
            if click_node(node):
                SYSTEM_ANR_REPAIRS += 1
                print(f"Closed system ANR for {package}", flush=True)
                time.sleep(1)
                return True
    raise RuntimeError(f"System ANR has no recognized Android Close app control: {package}")


def snapshot():
    close_system_anr()
    return raw_snapshot()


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


def click_node(node):
    bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    if bounds and node.get("enabled") != "false":
        x1, y1, x2, y2 = map(int, bounds.groups())
        if x2 > x1 and y2 > y1:
            shell("input", "tap", (x1 + x2) // 2, (y1 + y2) // 2)
            return True
    return False


def labels_of(node):
    return (node.get("text", ""), node.get("content-desc", ""))


def tap_label(label, package=PACKAGE, seconds=40, exact=True):
    def matching_nodes():
        return matching(snapshot(), (label,), package, exact)

    nodes = poll(f"tappable {label!r} in {package or 'system'}", matching_nodes, seconds)
    for node in sorted(nodes, key=lambda item: item.get("clickable") != "true"):
        if click_node(node):
            return
    raise RuntimeError(f"No tappable bounds for label {label!r}")


def matching(tree, labels, package=None, exact=True):
    return [
        node for node in find_nodes(tree, package)
        if any(label == value if exact else label in value for value in labels for value in labels_of(node))
    ]


def swipe_fraction(start_x, start_y, end_x, end_y, duration=430):
    w, h = png_dimensions(adb("exec-out", "screencap", "-p", binary=True))
    shell("input", "swipe", int(w * start_x), int(h * start_y), int(w * end_x), int(h * end_y), duration)


def tap_reachable(label, *, direction="down", position=0.5):
    for _ in range(5):
        nodes = matching(snapshot(), (label,), PACKAGE)
        for node in sorted(nodes, key=lambda item: item.get("clickable") != "true"):
            if click_node(node):
                return
        if direction == "down":
            swipe_fraction(position, 0.76, position, 0.42)
        else:
            swipe_fraction(position, 0.38, position, 0.75)
        time.sleep(0.4)
    raise RuntimeError(f"No reachable label {label!r} after scrolling")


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
        backup.writestr("manifest.json", json.dumps({"schemaVersion": 3, "recordCount": len(records)}))
        backup.writestr("collections.jsonl", json.dumps({"id": COLLECTION_ID, "name": COLLECTION_TITLE}, ensure_ascii=False) + "\n")
        backup.writestr("collection-items.jsonl", "".join(
            json.dumps({"collectionId": COLLECTION_ID, "captureId": row["id"]}) + "\n"
            for row in records if row["title"] in {IMAGE_TITLE, LINK_TITLE}
        ))
        backup.writestr("records.jsonl", "".join(json.dumps(row, ensure_ascii=False) + "\n" for row in records))
        for name, payload in assets.items():
            backup.writestr(f"assets/{name}", payload)


def prepare_review_fixture():
    with tempfile.TemporaryDirectory(prefix="enfold-review-") as directory:
        archive = Path(directory) / ARCHIVE_NAME
        write_review_backup(archive)
        shell("mkdir", "-p", "/sdcard/Download")
        adb("push", str(archive), REMOTE_ARCHIVE)
    # Give DocumentsUI a consistent origin and let the owner's provider discover the file.
    shell("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
          "-d", f"file://{REMOTE_ARCHIVE}")


RESTORE_LABELS = (
    "還原預覽", "備份內的項目", "備份內的收藏集", "將略過的既有項目",
    "將略過的既有收藏集", "解壓縮後的資料大小", "原始附件", "還原",
)


def select_review_archive():
    tap_reachable("匯入備份", direction="up")

    def choose_archive():
        tree = snapshot()
        nodes = matching(tree, (ARCHIVE_NAME,), exact=False)
        if nodes:
            return any(click_node(node) for node in nodes)
        roots = matching(tree, ("Show roots", "Open navigation drawer", "顯示根目錄", "開啟導覽匣"), exact=False)
        if any(click_node(node) for node in roots):
            downloads = poll("Downloads root", lambda: matching(snapshot(), ("Downloads", "下載"), exact=True))
            if not any(click_node(node) for node in downloads):
                raise RuntimeError("Downloads is visible but cannot be opened")
            tap_label(ARCHIVE_NAME, package=None, seconds=25, exact=False)
            return True
        return False

    poll("Android document picker and fixture", choose_archive, seconds=50)
    poll("Enfold foreground after choosing fixture", where_is_app)
    wait_labels(*RESTORE_LABELS)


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


def capture(output, name, width_band, orientation, *labels, launcher=False):
    min_dp, max_dp = width_band

    def configuration_ready():
        qualifiers = config()
        width = width_dp(qualifiers)
        return qualifiers if width is not None and min_dp <= width < max_dp and f"-{orientation}-" in qualifiers else None

    qualifiers = poll(f"{orientation} window, {min_dp}–{max_dp - 1} dp", configuration_ready)
    def ready():
        if close_system_anr():
            return False
        if launcher:
            return resumed(LAUNCHER) and widget_visible()
        return where_is_app() and has_labels(raw_snapshot(), *labels)

    poll(f"unblocked and ready screen for {name}: {labels!r}", ready)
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


def ensure_boot_ready():
    global LAUNCHER
    poll("Android boot completion", lambda: shell("getprop", "sys.boot_completed") == "1", seconds=200)
    poll("boot animation stopped", lambda: shell("getprop", "init.svc.bootanim") in {"", "stopped"}, seconds=70)
    poll("active system services", lambda: all(
        "found" in shell("service", "check", name) for name in ("activity", "package", "appwidget")
    ), seconds=75)
    poll("system user unlocked", lambda: "RUNNING_UNLOCKED" in shell("am", "get-started-user-state", "0"), seconds=90)
    launcher = shell("cmd", "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN",
                     "-c", "android.intent.category.HOME").splitlines()[-1]
    if "/" not in launcher:
        raise RuntimeError(f"No resolved HOME activity: {launcher}")
    LAUNCHER = launcher.split("/", 1)[0]
    if LAUNCHER in {"android", "com.android.intentresolver"}:
        raise RuntimeError(f"HOME requires a launcher choice: {launcher}")
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    go_home()
    print(f"AOSP emulator ready; API {shell('getprop', 'ro.build.version.sdk')}; HOME {LAUNCHER}", flush=True)


def go_home():
    def ready():
        if close_system_anr():
            shell("input", "keyevent", "KEYCODE_HOME")
            return False
        return resumed(LAUNCHER)

    shell("input", "keyevent", "KEYCODE_HOME")
    poll("unblocked system launcher", ready, seconds=90)


def start_app():
    shell("am", "start", "-W", "-n", ACTIVITY)
    poll("Enfold activity", where_is_app)


def zh_tw():
    shell("cmd", "locale", "set-app-locales", PACKAGE, "--user", "0", "--locales", "zh-TW")
    locale = shell("cmd", "locale", "get-app-locales", PACKAGE, "--user", "0")
    if not re.search(r"zh-(?:Hant-)?TW", locale, re.IGNORECASE):
        raise RuntimeError(f"Traditional Chinese app locale could not be set: {locale}")


WIDGET_LABELS = ("Enfold", "新增文字", "拍照")


def widget_visible():
    # Resource IDs and displayed labels come from the live launcher hierarchy, not a preview image.
    tree = snapshot()
    nodes = [node for node in tree.iter("node") if node.get("package") in {LAUNCHER, PACKAGE}]
    if all(any(part in value for node in nodes for value in labels_of(node)) for part in WIDGET_LABELS):
        return tree
    return None


def pin_widget():
    tap_label("設定")
    # A portrait Settings list may require scrolling past Storage.
    tap_reachable("新增擷取小工具")
    accepted = (
        "Add to Home screen", "Add automatically", "Add", "新增至主畫面", "自動新增", "新增",
    )

    def system_confirmation():
        tree = snapshot()
        # Never tap any app control or a generic button outside the system launcher.
        choices = {label.casefold() for label in accepted}
        for node in find_nodes(tree, LAUNCHER):
            if node.get("clickable") == "true" and any(value.casefold() in choices for value in labels_of(node)):
                if click_node(node):
                    return True
        return False

    poll("system launcher pin confirmation", system_confirmation, seconds=45)
    go_home()
    poll("real Enfold AppWidget on the launcher", widget_visible, seconds=40)
    widget_dump = shell("dumpsys", "appwidget")
    if not re.search(r"provider=.*com\.enfold\.studio/[^}\n]*CaptureWidget", widget_dump) or LAUNCHER not in widget_dump:
        raise RuntimeError("AppWidget service did not show the Enfold provider and launcher host")


def capture_intake(save):
    # Resolve via an actual Android VIEW intent limited to Enfold, never the web or a mock.
    url = "https://example.org/enfold"
    shell("am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", url, "-p", PACKAGE)
    save("save-link-confirmation", "儲存連結？", url, "取消")
    tap_label("取消")


def review(apk, output):
    adb("wait-for-device")
    if not adb("get-serialno").startswith("emulator-") or "1" not in {
        shell("getprop", "ro.kernel.qemu"), shell("getprop", "ro.boot.qemu")
    }:
        raise RuntimeError("Refusing to reset or reconfigure a non-emulator Android device")
    ensure_boot_ready()
    adb("install", "-r", apk, timeout=180)
    shell("settings", "put", "system", "accelerometer_rotation", "0")
    shell("settings", "put", "system", "font_scale", "1.0")
    prepare_review_fixture()

    layouts = (
        ("phone-light", (900, 1600, 360), (0, 600), "port", False),
        ("phone-dark", (900, 1600, 360), (0, 600), "port", True),
        ("tablet-light", (1440, 1000, 200), (840, 5000), "land", False),
        ("tablet-dark", (1440, 1000, 200), (840, 5000), "land", True),
    )
    captures = []

    def metadata():
        (output / "capture-metadata.json").write_text(
            json.dumps({
                "sdk": shell("getprop", "ro.build.version.sdk"),
                "launcher": LAUNCHER,
                "scope": "AOSP Android emulator visual review in Traditional Chinese (Taiwan). "
                         "Phone and tablet are viewport simulations, not physical devices.",
                "fixtures": "Procedural art, original one-page PDF, example.com link, long text, and "
                            "one collection loaded through the public schema 3 backup format.",
                "system_anr_recoveries": SYSTEM_ANR_REPAIRS,
                "review_matrix": captures,
            }, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )

    def save(name, *labels, launcher=False):
        captures.append(capture(output, f"{prefix}-{name}", band, orientation, *labels, launcher=launcher))
        metadata()

    # Reset only the test app on the isolated emulator to verify first-run visuals in every layout.
    # Install the real widget after the last reset so the same home-screen object survives resize.
    for prefix, geometry, band, orientation, dark in layouts:
        print(f"Capturing {prefix}", flush=True)
        shell("pm", "clear", PACKAGE)
        zh_tw()
        display(*geometry)
        theme(dark)
        start_app()
        save("intro", "歡迎使用 Enfold", "略過", "開始使用")
        tap_label("略過")
        wait_labels("收件匣", "設定")

        tap_label("設定")
        select_review_archive()
        save("restore-preview", *RESTORE_LABELS)
        tap_label("還原")
        tap_label("收件匣")
        save("inbox", IMAGE_TITLE, "全部")
        tap_label("收進 Enfold")
        save("capture-sheet", "文字或連結", "相片", "拍照", "匯入備份")
        shell("input", "keyevent", "KEYCODE_BACK")

        tap_label("選取匯出")
        tap_label(IMAGE_TITLE)
        save("select-items-to-export", IMAGE_TITLE, "匯出所選項目（1）")
        tap_label("匯出所選項目（1）")
        save("selected-export-options", "匯出所選內容", "只包含所選擷取項目", "匯出 ZIP", "匯出加密備份")
        tap_label("取消")
        tap_label("取消")

        tap_label("時間軸")
        save("timeline", IMAGE_TITLE, "時間軸", "月")
        tap_label("卡片")

        tap_label("收藏集")
        save("collections", COLLECTION_TITLE, "新增收藏集")
        tap_label(COLLECTION_TITLE)
        save("collection-detail", COLLECTION_TITLE, IMAGE_TITLE, "加入項目", "匯出收藏集")
        tap_label("匯出收藏集")
        save("collection-export-options", "匯出所選內容", "包含這個收藏集", "匯出 ZIP", "匯出加密備份")
        tap_label("取消")
        tap_label("加入項目")
        save("collection-picker", IMAGE_TITLE, "完成")
        tap_label("完成")

        tap_label("設定")
        save("settings", "設定", "備份", "匯出 ZIP")
        # Check the loaded breakdown, not just the Settings header or a loading frame.
        storage_labels = ("儲存空間", "原始附件", "資料庫與搜尋索引", "暫存檔")
        for _ in range(4):
            if has_labels(snapshot(), *storage_labels):
                break
            swipe_fraction(0.5, 0.73, 0.5, 0.49)
            time.sleep(0.35)
        save("settings-storage", *storage_labels)
        tap_reachable("匯出加密備份", direction="up")
        save("backup-password", "備份密碼", "確認密碼")
        shell("input", "keyevent", "KEYCODE_BACK")

        select_review_archive()
        save("restore-preview-duplicates", *RESTORE_LABELS)
        tap_label("取消")
        tap_label("收件匣")
        capture_intake(save)

    # Place the actual widget through Android's launcher confirmation. Keep the installed app
    # populated: widget shots must contain actions only, not any of the fixture titles.
    first_widget = True
    for prefix, geometry, band, orientation, dark in reversed(layouts):
        display(*geometry)
        theme(dark)
        go_home()
        if first_widget or not widget_visible():
            # Launcher profiles can have separate workspaces after a large resize.
            # Pin through the real Android confirmation on that workspace when necessary.
            start_app()
            pin_widget()
            first_widget = False
        tree = poll("widget after layout and theme update", widget_visible)
        for title in (IMAGE_TITLE, PDF_TITLE, LINK_TITLE, TEXT_TITLE, COLLECTION_TITLE):
            if matching(tree, (title,), exact=False):
                raise RuntimeError(f"Fixture content appeared in launcher widget: {title}")
        save("widget", *WIDGET_LABELS, launcher=True)

    metadata()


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
            ("failure-window.txt", lambda: shell("dumpsys", "window", "windows").encode()),
            ("failure-activity.txt", lambda: shell("dumpsys", "activity", "activities").encode()),
            ("failure-widgets.txt", lambda: shell("dumpsys", "appwidget").encode()),
        ):
            try:
                (output / filename).write_bytes(action())
            except (subprocess.SubprocessError, OSError):
                pass
        raise


if __name__ == "__main__":
    main()
