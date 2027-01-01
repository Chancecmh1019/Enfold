#!/usr/bin/env python3
"""Collect review screenshots from a fresh, isolated Android emulator."""

import hashlib
import os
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
IMAGE_TITLE = "花蓮車票"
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


def set_orientation(orientation):
    # Use the AVD's physical profile. Never override display size or density.
    shell("cmd", "window", "user-rotation", "lock", "0")
    try:
        poll("requested native orientation", lambda: f"-{orientation}-" in config(), seconds=8)
    except RuntimeError:
        shell("cmd", "window", "user-rotation", "lock", "1")
        poll("requested orientation after rotating the AVD", lambda: f"-{orientation}-" in config())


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
        if any(label == value if exact else label in value for label in labels for value in labels_of(node))
    ]


def swipe_fraction(start_x, start_y, end_x, end_y, duration=430):
    w, h = png_dimensions(adb("exec-out", "screencap", "-p", binary=True))
    shell("input", "swipe", int(w * start_x), int(h * start_y), int(w * end_x), int(h * end_y), duration)


def tap_reachable(label, *, direction="down", position=0.5, exact=True, tap=True):
    for _ in range(5):
        nodes = poll("scrollable app window", snapshot, seconds=15)
        nodes = matching(nodes, (label,), PACKAGE, exact)
        if nodes and not tap:
            return
        for node in sorted(nodes, key=lambda item: item.get("clickable") != "true"):
            if click_node(node):
                return
        if direction == "down":
            swipe_fraction(position, 0.76, position, 0.42)
        else:
            swipe_fraction(position, 0.38, position, 0.75)
        time.sleep(0.4)
    raise RuntimeError(f"No reachable label {label!r} after scrolling")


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
            created=now - (len(records) // 4) * 86_400_000 - len(records) * 60000, trashed=False, ocrText=ocr, ocrCorrection=None, ocrPartial=False,
        ))

    def synthetic(file, title, ocr):
        add("image", title, payload=(Path(__file__).parent / "fixtures" / (file + ".png")).read_bytes(),
            name=file+".png", mime="image/png", ocr=ocr)
    if os.getenv("LIVE_WORKFLOW_REVIEW") == "true":
        add("text", "器材採購測試", value="商家：山線文具\n總計：NT$ 850\n數量：2 件")
    synthetic("ticket", IMAGE_TITLE, "台北到花蓮 2027/02/06 08:35 第 3 車 18 A")
    synthetic("poster", "河岸放映", "週末短片節 02.06 17:30 自由入場")
    add("text", "週六的行李", value="相機、充電線、兩卷底片。出門前先去市場買早餐。")
    synthetic("chat", "北門集合", "車票訂好了嗎？ 訂好了，週六早上出發。")
    synthetic("notice", "社區大廳整修期間出入口與無障礙通行動線調整通知", "週五上午九點起，請改走西側出入口。")
    add("url", LINK_TITLE, value="https://example.com/field-guide")
    add("pdf", PDF_TITLE, payload=pdf_payload(), name="field-notes.pdf", mime="application/pdf",
        ocr="FIELD NOTES\nLeave only footprints.\nBring water, a rain shell, and a small map.\nMeet at the north gate.")
    paragraph = ("After the rain, the trail smells of wet leaves and cedar. "
                 "Pack a small map, enough water and a field notebook. 雨後山路帶著泥土與草木的氣息。\n")
    add("file", TEXT_TITLE, payload=(f"{TEXT_TITLE}\n" + paragraph * 340).encode(),
        name="captured-text.txt", mime="text/plain")
    add("text", "", value="記得在出發前把備用鑰匙交給阿晴。")
    add("url", "住宿確認", value="https://example.org/booking/123")
    add("text", "相機保固", value="民國116年10月12日到期")
    add("text", "讀書會", value="明天 19:30，二樓的小客廳。")
    add("text", "週末行程", value="2027-02-06 10:00 車站寄放行李。")
    add("text", "山行紀錄", value=paragraph * 40)
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as backup:
        backup.writestr("manifest.json", json.dumps({"schemaVersion": 3, "recordCount": len(records)}))
        collections = [{"id": COLLECTION_ID, "name": COLLECTION_TITLE}]
        if os.getenv("PRIMARY_HEADER_REVIEW") == "true":
            for n in range(1, 19):
                name = f"踏查筆記 {n:02d}"
                collections.append({"id": str(uuid.uuid5(uuid.NAMESPACE_URL, name)), "name": name})
        backup.writestr("collections.jsonl", "".join(json.dumps(row, ensure_ascii=False) + "\n" for row in collections))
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
    tap_reachable("備份", direction="up")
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
    if any(os.getenv(mode) == "true" for mode in ("FINAL_ZIP_REVIEW", "INTERACTION_REVIEW", "PRIMARY_HEADER_REVIEW", "LIVE_WORKFLOW_REVIEW")):
        wait_labels("還原預覽")
    else:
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


def capture(output, name, width_band, orientation, *labels):
    min_dp, max_dp = width_band

    def configuration_ready():
        qualifiers = config()
        width = width_dp(qualifiers)
        return qualifiers if width is not None and min_dp <= width < max_dp and f"-{orientation}-" in qualifiers else None

    qualifiers = poll(f"{orientation} window, {min_dp}–{max_dp - 1} dp", configuration_ready)
    def ready():
        if close_system_anr():
            return False
        return where_is_app() and has_labels(raw_snapshot(), *labels)

    poll(f"unblocked and ready screen for {name}: {labels!r}", ready)
    # Accessibility can arrive before the transition or decoded preview settles.
    time.sleep(0.8)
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
        "avd": adb("emu", "avd", "name").splitlines()[0],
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


def set_font_scale(scale):
    shell("settings", "put", "system", "font_scale", scale)
    poll(f"system font scale {scale}", lambda: shell("settings", "get", "system", "font_scale") == scale)


def record_motion(output):
    """Optionally record the live hero-to-detail transition in a real Android window."""
    tree = wait_labels(IMAGE_TITLE, "收件匣")
    candidates = matching(tree, (IMAGE_TITLE,), PACKAGE, exact=False)
    if not candidates:
        raise RuntimeError("The hero was not available for motion capture")
    target = next((node for node in candidates if node.get("clickable") == "true"), candidates[0])
    target_file = output / "phone-light-motion.mp4"
    remote = "/sdcard/enfold-m4a-motion.mp4"
    with subprocess.Popen(
        ["adb", "shell", "screenrecord", "--size", "540x1200", "--time-limit", "10", remote],
        stdout=subprocess.PIPE, stderr=subprocess.PIPE,
    ) as recording:
        try:
            time.sleep(1.0)
            if not click_node(target):
                raise RuntimeError("The hero had no tappable bounds during motion capture")
            time.sleep(2.0)
            shell("input", "keyevent", "KEYCODE_BACK")
            time.sleep(1.8)
            if not click_node(target):
                raise RuntimeError("The hero could not be reopened during motion capture")
            _, stderr = recording.communicate(timeout=15)
            if recording.returncode != 0:
                raise RuntimeError(f"Android screenrecord exited {recording.returncode}: {stderr!r}")
            adb("pull", remote, str(target_file))
            if target_file.stat().st_size < 1024:
                raise RuntimeError("Android screenrecord did not return a usable file")
            shell("input", "keyevent", "KEYCODE_BACK")
            wait_labels(IMAGE_TITLE, "收件匣")
        finally:
            if recording.poll() is None:
                recording.kill()
                recording.communicate()
            shell("rm", "-f", remote)
    start_app()


def review(apk, output, device):
    adb("wait-for-device")
    if not adb("get-serialno").startswith("emulator-") or "1" not in {
        shell("getprop", "ro.kernel.qemu"), shell("getprop", "ro.boot.qemu")
    }:
        raise RuntimeError("Refusing to reset or reconfigure a non-emulator Android device")
    ensure_boot_ready()
    adb("install", "-r", apk, timeout=180)
    shell("settings", "put", "system", "accelerometer_rotation", "0")
    set_font_scale("1.0")
    band, orientation = {
        "phone": ((0, 600), "port"),
        "tablet": ((840, 5000), "land"),
    }[device]
    set_orientation(orientation)
    density = shell("wm", "density")
    size = shell("wm", "size")
    if "Override" in size or "Override" in density:
        raise RuntimeError(f"The reviewer requires a clean device profile, not an override: {size}; {density}")
    prepare_review_fixture()
    editorial_only = os.getenv("EDITORIAL_ONLY") == "true"
    interaction_review = os.getenv("INTERACTION_REVIEW") == "true"
    final_review = os.getenv("FINAL_ZIP_REVIEW") == "true" or interaction_review

    def initialize_library():
        shell("pm", "clear", PACKAGE)
        zh_tw()
        start_app()
        if (os.getenv("INBOX_ONLY") != "true" and not editorial_only) or os.getenv("GLASS_REVIEW") == "true":
            save("intro-welcome", "開始設定")
            tap_label("開始設定")
            save("intro-permissions", "權限與存取", "允許使用麥克風")
            tap_label("下一步")
            save("intro-restore", "從備份還原", "匯入備份")
            tap_label("下一步")
            save("intro-ready", "進入收件匣")
            tap_label("進入收件匣")
        else:
            tap_label("略過")
        wait_labels("收件匣", "設定")
        tap_label("設定")
        if os.getenv("INBOX_ONLY") != "true" and not editorial_only:
            save("settings", "備份", "裝置端處理")
        select_review_archive()
        if final_review:
            tap_reachable("還原")
        else:
            tap_label("還原")
        tap_label("返回")
        tap_label("收件匣")
        wait_labels(IMAGE_TITLE, "收進 Enfold")

    captures = []
    record_status = "not requested on the tablet AVD" if device == "tablet" else "not recorded"

    def metadata():
        (output / "capture-metadata.json").write_text(
            json.dumps({
                "sdk": shell("getprop", "ro.build.version.sdk"),
                "launcher": LAUNCHER,
                "profile": device,
                "native_display_size": size,
                "native_density": density,
                "scope": "Home, Detail, Capture and library destinations, in Traditional Chinese (Taiwan). "
                         "Each device boots on its own native AOSP emulator profile.",
                "fixtures": "Original procedural art, PDF, URL and long text imported using the public backup format.",
                "system_anr_recoveries": SYSTEM_ANR_REPAIRS,
                "motion": record_status,
                "review_matrix": captures,
            }, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )

    def save(name, *labels):
        captures.append(capture(output, f"{prefix}-{name}", band, orientation, *labels))
        metadata()

    prefix = f"{device}-light-font100"
    theme(False)
    if os.getenv("PRIMARY_HEADER_REVIEW") == "true":
        shell("pm", "clear", PACKAGE)
        zh_tw()
        start_app()
        tap_label("略過")
        tap_label("設定")
        select_review_archive()
        tap_reachable("還原")
        tap_label("返回")
        for scheme in ("light", "dark"):
            theme(scheme == "dark")
            for scale in (("1.0", "2.0") if scheme == "dark" else ("1.0",)):
                set_font_scale(scale)
                prefix = f"{device}-{scheme}-font{int(float(scale)*100)}"
                for key, title in (("inbox", "收件匣"), ("collections", "收藏集"), ("settings", "設定")):
                    tap_label(title)
                    for _ in range(6):
                        swipe_fraction(.53, .36, .53, .81, 320)
                    save(f"{key}-expanded", title)
                    if scale == "1.0":
                        swipe_fraction(.53, .78, .53, .35, 410)
                        save(f"{key}-after-scroll", title)
        return
    if os.getenv("LIVE_WORKFLOW_REVIEW") == "true":
        shell("pm", "clear", PACKAGE)
        zh_tw()
        start_app()
        tap_label("略過")
        tap_label("設定")
        select_review_archive()
        tap_reachable("還原")
        select_review_archive()
        tap_reachable("擷取紀錄相符", tap=False)
        save("restore-collision-preview", "擷取紀錄相符", "原始內容不同")
        shell("input", "keyevent", "KEYCODE_BACK")
        tap_label("返回")
        tap_reachable("審閱收藏集規則")
        tap_reachable("週六的行李")
        tap_reachable("選擇收藏集")
        tap_label(COLLECTION_TITLE)
        tap_reachable("僅預覽，不套用")
        tap_reachable("這是預覽，不會套用變更。", tap=False)
        if matching(snapshot(), ("確認並加入",), PACKAGE):
            raise RuntimeError("A non-applying preview exposed an apply control")
        save("rule-test-only", "這是預覽，不會套用變更。")
        tap_reachable("返回選擇項目")
        tap_reachable("查看建議")
        tap_reachable("確認並加入")
        tap_reachable("已加入收藏集。", tap=False)
        save("rule-confirmed", "已加入收藏集。")
        tap_label("收藏集")
        tap_label(COLLECTION_TITLE)
        wait_labels("週六的行李")
        save("rule-member", "週六的行李")
        tap_label("收件匣")
        tap_reachable("器材採購測試", direction="up")
        tap_reachable("審閱表格")
        tap_reachable("開啟審閱")
        tap_reachable("查看來源")
        tap_reachable("原文引句，UTF-16 範圍 [", exact=False, tap=False)
        for _ in range(3):
            tap_reachable("確認原文")
        tap_reachable("儲存")
        tap_reachable("表格已儲存在這部裝置。", tap=False)
        save("reviewed-table-saved", "表格已儲存在這部裝置。")
        tap_reachable("確認匯出 CSV")
        poll("DocumentsUI for table export", lambda: matching(snapshot(), ("Enfold-reviewed-table",), exact=False))
        def save_control():
            return [node for node in snapshot().iter("node")
                    if node.get("package", "").endswith("documentsui")
                    and node.get("enabled") != "false"
                    and any(value.casefold() in {"save", "儲存"} for value in labels_of(node))]
        if not any(click_node(node) for node in poll("DocumentsUI Save control", save_control)):
            raise RuntimeError("The DocumentsUI Save control has no tappable bounds")
        tap_reachable("已匯出審閱表格。", tap=False)
        exported = shell("find", "/sdcard/Download", "-maxdepth", "1", "-type", "f", "-name", "Enfold-reviewed-table.csv")
        if not exported:
            raise RuntimeError("No reviewed CSV in the Downloads output selected by the test")
        contents = shell("cat", exported)
        if not all(text in contents for text in ("山線文具", "NT$ 850", "2 件", "Accepted")):
            raise RuntimeError("The reviewed CSV did not contain the approved fields")
        shell("input", "keyevent", "KEYCODE_BACK")
        tap_reachable("關閉", direction="up")
        tap_label("搜尋")
        wait_labels("搜尋標題、內文、圖片裡的字", "只搜尋來源文字")
        shell("input", "text", "02.06")
        tap_label("只搜尋來源文字")
        wait_labels("河岸放映")
        tap_label("河岸放映")
        tap_reachable("符合的來源文字", tap=False)
        tap_reachable("UTF-16 範圍：6 到 11（不含終點）", tap=False)
        save("source-search-detail", "符合的來源文字")
        return
    initialize_library()
    if os.getenv("SOURCE_SEARCH_REVIEW") == "true":
        tap_label("搜尋")
        wait_labels("搜尋標題、內文、圖片裡的字", "只搜尋來源文字")
        shell("input", "text", "02.06")
        tap_label("只搜尋來源文字")
        wait_labels("河岸放映")
        tap_label("河岸放映")
        tap_reachable("符合的來源文字", tap=False)
        tap_reachable("原始文字辨識結果", tap=False)
        tap_reachable("UTF-16 範圍：6 到 11（不含終點）", tap=False)
        digest = hashlib.sha256("週末短片節 02.06 17:30 自由入場".encode()).hexdigest()
        tap_reachable(f"來源版本：{digest}", tap=False)
        save("source-search-detail", "符合的來源文字")
        return
    if interaction_review:
        def bounds(node):
            values = tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))
            return values if len(values) == 4 and values[0] < values[2] and values[1] < values[3] else None

        def locate(label):
            def visible():
                return next((value for n in matching(snapshot(), (label,), PACKAGE)
                             if (value := bounds(n)) is not None), None)
            return poll(f"visible bounds for {label}", visible)

        def chrome(tier):
            return next((value for n in find_nodes(snapshot(), PACKAGE)
                         if n.get("resource-id") == f"enfold-chrome-{tier}"
                         and (value := bounds(n)) is not None), None)

        light_chrome = poll("glass is default on a clean profile", lambda: chrome("glass"))
        review_tree = wait_labels(IMAGE_TITLE, "河岸放映")
        ordered_labels = [
            label
            for node in find_nodes(review_tree, PACKAGE)
            for label in (IMAGE_TITLE, "河岸放映")
            if label in labels_of(node)
        ]
        if ordered_labels.index(IMAGE_TITLE) >= ordered_labels.index("河岸放映"):
            raise RuntimeError("Newest fixture was not first in accessibility traversal")
        newest, second = locate(IMAGE_TITLE), locate("河岸放映")
        save("home", IMAGE_TITLE, "收件匣")
        if os.getenv("ESSENTIAL_REVIEW") == "true":
            tap_label("收進 Enfold")
            tap_label("文字或連結")
            save("direct-note", "新增筆記", "取消")
            tap_label("取消")
            wait_labels("收件匣", IMAGE_TITLE)

        tap_label("設定")
        index = locate("備份")
        save("settings-index", "設定", "備份")
        tap_reachable("裝置端處理")
        tap_reachable("辨識佇列", tap=False)
        save("settings-processing", "辨識佇列")
        tap_label("返回")
        index_after = locate("備份")
        tap_label("設定")
        reselect_index = locate("備份")
        if reselect_index != index_after:
            raise RuntimeError("Reselecting Settings moved the current position")
        tap_label("收件匣")
        wait_labels(IMAGE_TITLE, "收進 Enfold")
        tap_label("收藏集")
        save("collections", COLLECTION_TITLE, "新增收藏集")
        if matching(snapshot(), ("收藏集名稱",), PACKAGE):
            raise RuntimeError("Collection overview shows the inline creation form")
        tap_label("新增收藏集")
        save("create-collection", "收藏集名稱")
        tap_label("取消")
        tap_label("收件匣")
        wait_labels(IMAGE_TITLE, "收進 Enfold")
        tap_label(IMAGE_TITLE, exact=False)
        save("detail", IMAGE_TITLE, "辨識文字")
        if device == "phone":
            left, top, right, bottom = locate("關閉")
            x = (left + right) // 2
            y = (top + bottom) // 2
            full_height = shell("wm size").strip().splitlines()[-1].rsplit("x", 1)[1]
            shell("input", "swipe", x, y, x, int(full_height) * 3 // 4, 320)
            wait_labels(IMAGE_TITLE, "收進 Enfold")
            tap_label(IMAGE_TITLE, exact=False)
            wait_labels("辨識文字", "關閉")
        tap_reachable("筆記", tap=False)
        if matching(snapshot(), ("行動建議", "來源摘錄", "檢視擷取片段"), PACKAGE):
            raise RuntimeError("Capture detail shows a removed automatic section")
        save("detail-note", "筆記")
        shell("input", "keyevent", "KEYCODE_BACK")
        wait_labels(IMAGE_TITLE, "收進 Enfold")
        tap_label("收進 Enfold")
        save("capture-bottom-sheet", "文字或連結", "相片")
        if matching(snapshot(), ("匯入備份",), PACKAGE):
            raise RuntimeError("Backup import appeared in the capture sheet")
        shell("input", "keyevent", "KEYCODE_BACK")

        # Change only scroll position, while probing the same navigation pixels.
        prefix = "phone-interaction-dark"
        theme(True)
        start_app()
        wait_labels(IMAGE_TITLE, "收進 Enfold")
        dark_chrome_a = poll("dark default glass", lambda: chrome("glass"))
        save("glass-a", IMAGE_TITLE, "收件匣")
        swipe_fraction(0.50, 0.74, 0.50, 0.39, duration=650)
        save("glass-b", "設定", "收進 Enfold")
        dark_chrome_b = poll("dark glass after scroll", lambda: chrome("glass"))
        if dark_chrome_a != dark_chrome_b:
            raise RuntimeError("The glass navigation moved when the inbox scrolled")
        check = next((label for label in (PDF_TITLE, LINK_TITLE, "北門集合", TEXT_TITLE, "住宿確認", "相機保固")
                      if matching(snapshot(), (label,), PACKAGE)), None)
        if not check:
            raise RuntimeError("The scroll probe is missing all known records")
        before = locate(check)
        tap_label(check)
        wait_labels(check, "返回")
        # On the compact profile, navigation is hidden while details are open.
        if matching(snapshot(), ("收件匣", "設定"), PACKAGE):
            raise RuntimeError("Opening the row did not enter compact detail")
        shell("input", "keyevent", "KEYCODE_BACK")
        after = locate(check)
        if abs(before[1] - after[1]) > 6:
            raise RuntimeError(f"The inbox anchor moved after back: {before} -> {after}")
        save("returned-to-scroll", check, "收件匣")

        shell("dumpsys", "battery", "unplug")
        try:
            poll("simulated battery undocked", lambda: "mIsPowered=false" in shell("dumpsys", "power"))
            shell("cmd", "power", "set-mode", "1")
            flat = poll("battery saver solid navigation fallback", lambda: chrome("flat"))
            save("battery-saver", "設定", "收進 Enfold")
        finally:
            shell("cmd", "power", "set-mode", "0")
            shell("dumpsys", "battery", "reset")
        poll("glass recovered after power saver", lambda: chrome("glass"))
        prefix = "phone-interaction-dark-font200"
        set_font_scale("2.0")
        start_app()
        wait_labels("收件匣", "收藏集", "設定", "收進 Enfold")
        save("inbox", "收件匣", "收藏集", "設定", "收進 Enfold")
        w, h = png_dimensions(adb("exec-out", "screencap", "-p", binary=True))
        large_tabs = [locate(label) for label in ("收件匣", "收藏集", "設定")]
        if any(not (0 <= x1 < x2 <= w and 0 <= y1 < y2 <= h) for x1, y1, x2, y2 in large_tabs):
            raise RuntimeError(f"Large navigation labels outside the viewport: {large_tabs}")
        tap_label("收進 Enfold")
        save("capture", "文字或連結")
        shell("input", "keyevent", "KEYCODE_BACK")
        (output / "interaction-evidence.json").write_text(json.dumps({
            "capture_order": [newest, second], "settings_index_before": index,
            "settings_index_after": index_after, "settings_tab_reselect": reselect_index, "inbox_anchor": check,
            "anchor_before": before, "anchor_after": after, "light_tab_bounds": light_chrome,
            "dark_tab_before": dark_chrome_a, "dark_tab_after": dark_chrome_b,
            "power_save_flat_tab_bounds": flat, "font_scale_200_tab_bounds": large_tabs,
        }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        return
    if final_review:
        save("home", IMAGE_TITLE, "收件匣")
        tap_label(IMAGE_TITLE, exact=False)
        save("detail", IMAGE_TITLE, "辨識文字")
        tap_reachable("筆記", tap=False)
        if matching(snapshot(), ("行動建議", "來源摘錄", "檢視擷取片段"), PACKAGE):
            raise RuntimeError("Capture detail shows a removed automatic section")
        save("detail-note", "筆記")
        tap_reachable(IMAGE_TITLE, direction="up", tap=False)
        shell("input", "keyevent", "KEYCODE_BACK")
        wait_labels("收件匣", IMAGE_TITLE)
        tap_label("收藏集")
        save("collections", COLLECTION_TITLE, "新增收藏集")
        if matching(snapshot(), ("收藏集名稱",), PACKAGE):
            raise RuntimeError("Collection overview shows the inline creation form")
        tap_label("新增收藏集")
        save("create-collection", "收藏集名稱")
        tap_label("取消")
        tap_label("設定")
        save("settings", "設定", "備份")
        tap_reachable("裝置端處理")
        save("settings-processing", "辨識佇列")
        tap_label("返回")
        tap_label("收件匣")
        wait_labels("收件匣", IMAGE_TITLE)
        tap_label("收進 Enfold")
        save("capture-bottom-sheet", "文字或連結", "相片")
        tree = snapshot()
        if has_labels(tree, "匯入備份") and any(
            "匯入備份" == value for n in find_nodes(tree, PACKAGE) for value in labels_of(n)
            if n.get("clickable") == "true"
        ):
            raise RuntimeError("Import backup must be in Settings, not in the capture sheet")
        return
    if os.getenv("GLASS_REVIEW") == "true" and device == "phone":
        def chrome_is(tier):
            return any(node.get("resource-id") == f"enfold-chrome-{tier}"
                       for node in find_nodes(snapshot(), PACKAGE))

        prefix = "phone-light-glass"
        poll("adaptive glass navigation without configuring preferences", lambda: chrome_is("glass"))
        save("default-glass", IMAGE_TITLE, "設定")
        swipe_fraction(0.50, 0.68, 0.50, 0.36)
        save("scrolled-glass", "設定", "收進 Enfold")
        shell("dumpsys", "battery", "unplug")
        try:
            poll("simulated battery undocked", lambda: "mIsPowered=false" in shell("dumpsys", "power"))
            shell("cmd", "power", "set-mode", "1")
            poll("battery saver really enabled",
                 lambda: "mSettingBatterySaverEnabled=true" in shell("dumpsys", "power"))
            poll("glass falls back to opaque navigation", lambda: chrome_is("flat"))
            save("battery-saver", "設定", "收進 Enfold")
        finally:
            shell("cmd", "power", "set-mode", "0")
            shell("dumpsys", "battery", "reset")
        poll("adaptive glass restored after disabling battery saver", lambda: chrome_is("glass"))
        swipe_fraction(0.50, 0.36, 0.50, 0.84)
    if os.getenv("SETTINGS_REVIEW") == "true":
        prefix = f"{device}-light-settings"
        tap_label("設定")
        tap_reachable("備份")
        save("backup", "匯出 ZIP")
        tap_label("返回")
        tap_reachable("收藏庫與捷徑")
        save("library", "儲存空間")
        tap_label("返回")
        tap_reachable("裝置端處理")
        save("processing", "辨識佇列")
        tap_label("返回")
        tap_label("收件匣")
    for dark in (False, True):
        for scale in ("1.0", "2.0"):
            font = "200" if scale == "2.0" else "100"
            prefix = f"{device}-{'dark' if dark else 'light'}-font{font}"
            print(f"Capturing {prefix}", flush=True)
            # Reset navigation, not the fixture or the emulator, between theme/font changes.
            shell("am", "force-stop", PACKAGE)
            theme(dark)
            set_font_scale(scale)
            start_app()
            wait_labels(IMAGE_TITLE, "收件匣", "收進 Enfold")
            home_labels = (IMAGE_TITLE, "收件匣", "收進 Enfold")
            save("home", *home_labels)
            if os.getenv("INBOX_ONLY") == "true":
                return
            tap_label(IMAGE_TITLE, exact=False)
            save("detail", IMAGE_TITLE, "返回")
            tap_label("返回")
            wait_labels(IMAGE_TITLE, "收進 Enfold")
            tap_label("收進 Enfold")
            save("capture-sheet", "文字或連結", "相片")
            if matching(snapshot(), ("匯入備份",), PACKAGE):
                raise RuntimeError(f"Backup import appeared in the capture sheet in {prefix}")
            shell("input", "keyevent", "KEYCODE_BACK")
            wait_labels(IMAGE_TITLE, "收進 Enfold")
            if not editorial_only and not dark and scale == "1.0":
                tap_label("收藏集")
                save("collections", COLLECTION_TITLE)
                tap_label("設定")
                tap_reachable("垃圾桶")
                save("trash", "垃圾桶")
                tap_label("收件匣")
                wait_labels(IMAGE_TITLE, "收進 Enfold")
            if device == "phone" and not dark and scale == "1.0":
                try:
                    record_motion(output)
                    record_status = "phone-light-motion.mp4 (tap, back key, tap; not a predictive gesture)"
                except (OSError, RuntimeError, subprocess.SubprocessError) as error:
                    (output / "phone-light-motion.mp4").unlink(missing_ok=True)
                    record_status = f"optional Android screen recording unavailable: {error!r}"
                    print(record_status, flush=True)
                metadata()
    metadata()


def main():
    if len(sys.argv) != 4 or sys.argv[3] not in {"phone", "tablet"}:
        raise SystemExit("Usage: capture-emulator-screenshots.py APK OUTPUT_DIRECTORY {phone|tablet}")
    apk = Path(sys.argv[1]).resolve(strict=True)
    output = Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    try:
        review(str(apk), output, sys.argv[3])
    except Exception as error:
        (output / "failure.txt").write_text(f"{error!r}\n", encoding="utf-8")
        for filename, action in (
            ("failure-ui.xml", lambda: ET.tostring(raw_snapshot(), encoding="utf-8")),
            ("failure-screen.png", lambda: adb("exec-out", "screencap", "-p", binary=True)),
            ("failure-logcat.txt", lambda: adb("logcat", "-d", "-t", "300").encode()),
            ("failure-crash.txt", lambda: adb("logcat", "-b", "crash", "-d").encode()),
            ("failure-window.txt", lambda: shell("dumpsys", "window", "windows").encode()),
            ("failure-activity.txt", lambda: shell("dumpsys", "activity", "activities").encode()),
        ):
            try:
                (output / filename).write_bytes(action())
            except (subprocess.SubprocessError, OSError):
                pass
        raise


if __name__ == "__main__":
    main()
