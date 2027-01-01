#!/usr/bin/env python3
"""Verify document filtering, a PDF's real OCR, and its search index on isolated AOSP."""

import hashlib
import importlib.util
import json
from pathlib import Path
import re
import sys
import tempfile
import time

spec = importlib.util.spec_from_file_location(
    "enfold_settings_review", Path(__file__).with_name("capture-settings-release.py")
)
settings = importlib.util.module_from_spec(spec)
spec.loader.exec_module(settings)
ui = settings.ui

PDF = "Enfold-document-fixture.pdf"
APK = "Enfold-installer-fixture.apk"
MARKER = "footprints"
DOWNLOADS = "/sdcard/Download"
NAV = ("收件匣", "收藏集", "設定")
APP_ACTION = ("收錄", "擷取")
DOCUMENT_PICKER_ACTION = "PDF 與文字檔"
REVIEW_SAVE = "儲存擷取項目"
OCR_MATCH = "符合欄位 · 辨識文字"


def app_home():
    tree = ui.snapshot()
    exact = settings.labels(tree)
    if set(NAV) <= exact and ui.where_is_app():
        return tree
    if ui.where_is_app():
        for button in ui.matching(tree, ("略過", "跳過"), ui.PACKAGE):
            if ui.click_node(button):
                break
    return None


def picker_nodes(tree, labels, exact=True):
    return [
        node for node in ui.matching(tree, labels, exact=exact)
        if "documentsui" in node.get("package", "").casefold()
    ]


def usable(nodes):
    for node in nodes:
        bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
        if bounds and node.get("enabled") != "false":
            left, top, right, bottom = map(int, bounds.groups())
            if left < right and top < bottom:
                return True
    return False


def stage_documents(apk):
    data = ui.pdf_payload()
    if MARKER.encode() not in data or any(MARKER in n.casefold() for n in (PDF, APK)):
        raise RuntimeError("Fixture marker must appear in the PDF body, never a filename.")
    with tempfile.TemporaryDirectory() as temp:
        pdf = Path(temp) / PDF
        pdf.write_bytes(data)
        for local, name in ((pdf, PDF), (apk, APK)):
            remote = f"{DOWNLOADS}/{name}"
            ui.adb("push", str(local), remote, timeout=180)
            ui.shell("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
                     "-d", f"file://{remote}")
            ui.shell("test", "-s", remote)


def select_pdf(output):
    def open_capture_menu():
        return ui.matching(ui.snapshot(), APP_ACTION, ui.PACKAGE)

    for node in sorted(ui.poll("capture action", open_capture_menu, seconds=25),
                       key=lambda n: n.get("clickable") != "true"):
        if ui.click_node(node):
            break
    else:
        raise RuntimeError("No actionable capture button in the Inbox.")
    ui.tap_reachable(DOCUMENT_PICKER_ACTION)
    ui.poll("Android document picker", lambda: any(
        "documentsui" in node.get("package", "").casefold() for node in ui.snapshot().iter("node")), seconds=35)

    # Select Downloads explicitly, rather than relying on the relative order in Recents.
    root_actions = ("Show roots", "Open navigation drawer", "顯示根目錄", "開啟導覽匣")
    def picker_location():
        tree = ui.snapshot()
        return (tree,) if (picker_nodes(tree, root_actions, exact=False) or
                           picker_nodes(tree, (PDF,), exact=False)) else None

    (tree,) = ui.poll("picker roots or the PDF in the current view", picker_location, seconds=35)
    roots = picker_nodes(tree, root_actions, exact=False)
    if any(ui.click_node(node) for node in roots):
        downloads = ui.poll("Downloads in picker navigation", lambda: picker_nodes(
            ui.snapshot(), ("Downloads", "下載")), seconds=35)
        if not any(ui.click_node(node) for node in downloads):
            raise RuntimeError("The Downloads root could not be opened.")

    def fixture_listing():
        tree = ui.snapshot()
        # DocumentsUI also exposes a separate "Preview the file ..." affordance.
        # Match the exact file title so the tap returns the URI to the app.
        matches = picker_nodes(tree, (PDF,))
        if not usable(matches):
            return None
        installers = picker_nodes(tree, (APK,))
        if usable(installers):
            raise RuntimeError("The real APK was enabled in the PDF and text picker.")
        return matches, "disabled" if installers else "filtered-out"

    candidates, filtered = ui.poll("enabled PDF and unavailable APK in DocumentsUI", fixture_listing, seconds=55)
    (output / "document-picker.png").write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))
    if not any(ui.click_node(node) for node in candidates):
        raise RuntimeError("The PDF picker item could not be clicked.")
    return filtered


def save_and_assert_recognition(output):
    ui.wait_labels("輸入文字", REVIEW_SAVE)
    ui.tap_label(REVIEW_SAVE)
    ui.poll("Inbox after sending the PDF", app_home, seconds=60)
    ui.tap_label("搜尋")
    ui.wait_labels("搜尋標題、內文、圖片裡的字")
    ui.tap_label("搜尋標題、內文、圖片裡的字")
    ui.shell("input", "text", MARKER)

    def recognized():
        tree = ui.snapshot()
        nodes = ui.matching(tree, (OCR_MATCH,), ui.PACKAGE)
        return nodes if nodes else None

    ui.poll("the PDF body marker indexed as recognized text", recognized, seconds=150)
    # Hide the IME only; confirm the OCR result is still there after it closes.
    if "mInputShown=true" in ui.shell("dumpsys", "input_method"):
        ui.shell("input", "keyevent", "KEYCODE_BACK")
        ui.poll("OCR result with keyboard hidden", recognized, seconds=25)
    time.sleep(0.4)
    (output / "pdf-ocr-search.png").write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))


def review(apk, output):
    settings.device_guard()
    # "pm path" exits with an error when a package is absent, which is expected here.
    installed = ui.shell("pm", "list", "packages", "com.google.android.gms").splitlines()
    if "package:com.google.android.gms" in installed:
        raise RuntimeError("This offline check requires an AOSP image without Google Play Services.")
    ui.shell("cmd", "connectivity", "airplane-mode", "enable")
    ui.shell("svc", "wifi", "disable")
    ui.poll("airplane mode with Wi-Fi off", lambda:
            ui.shell("settings", "get", "global", "airplane_mode_on") == "1" and
            ui.shell("settings", "get", "global", "wifi_on") == "0", seconds=25)
    ui.adb("install", str(apk), timeout=180)
    ui.zh_tw()
    ui.set_orientation("port")
    ui.theme(False)
    stage_documents(apk)
    ui.start_app()
    ui.poll("main navigation past first-run setup", app_home, seconds=80)
    filtered = select_pdf(output)
    save_and_assert_recognition(output)
    with apk.open("rb") as binary:
        apk_hash = hashlib.file_digest(binary, "sha256").hexdigest()
    (output / "document-review.json").write_text(json.dumps({
        "api": 35, "appLocale": "zh-TW", "airplaneMode": True, "wifiEnabled": False,
        "googlePlayServices": False, "apkSha256": apk_hash, "unsupportedApk": filtered,
        "savedPdf": PDF, "foundInOcrIndex": MARKER,
        "scope": "Filtered file picker, attachment review, bundled ML Kit PDF OCR, and search.",
    }, indent=2) + "\n", encoding="utf-8")
    print(f"PDF was saved; its OCR indexed {MARKER!r}; the APK was {filtered}.", flush=True)


def main():
    if len(sys.argv) != 3:
        raise SystemExit("Usage: capture-readable-document.py EMULATOR_APK OUTPUT_DIRECTORY")
    apk = Path(sys.argv[1]).resolve(strict=True)
    output = Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    try:
        review(apk, output)
    except Exception as error:
        (output / "failure.txt").write_text(f"{error!r}\n", encoding="utf-8")
        try:
            (output / "failure.png").write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))
            labels = [(node.get("package"), ui.labels_of(node), node.get("enabled"))
                      for node in ui.raw_snapshot().iter("node") if any(ui.labels_of(node))]
            snapshot = repr(labels)
            (output / "failure-ui.txt").write_text(snapshot + "\n", encoding="utf-8")
            print(snapshot, flush=True)
        except Exception as evidence_error:
            print(f"Cannot record disposable emulator evidence: {evidence_error!r}", flush=True)
        raise


if __name__ == "__main__":
    main()
