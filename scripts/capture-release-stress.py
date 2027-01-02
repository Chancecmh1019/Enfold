#!/usr/bin/env python3
"""Drive offline share bursts, process restart and user-facing backup into an isolated AVD."""

from collections import Counter
import importlib.util
import io
import json
from pathlib import Path
import sys
import time
import zipfile

spec = importlib.util.spec_from_file_location(
    "settings_review", Path(__file__).with_name("capture-settings-release.py")
)
review = importlib.util.module_from_spec(spec)
spec.loader.exec_module(review)
ui = review.ui


def enter_inbox():
    ui.start_app()

    def ready():
        tree = ui.snapshot()
        for node in ui.matching(tree, ("略過",), ui.PACKAGE):
            if ui.click_node(node):
                return None
        tab_labels = {"收件匣", "收藏集", "設定"}
        return tree if tab_labels <= review.labels(tree) and ui.where_is_app() else None

    ui.poll("Inbox after cold launch", ready, seconds=90)


def deliver_text(text):
    result = ui.shell("am", "start", "-W", "-n", ui.ACTIVITY, "-a",
                      "android.intent.action.SEND", "-t", "text/plain",
                      "--es", "android.intent.extra.TEXT", text)
    if "Error" in result or "Exception" in result:
        raise RuntimeError(f"Android rejected a synthetic share: {result}")


def wait_for_tail(text):
    # The scrolling Inbox can retain its visible anchor as new rows arrive
    # above it. Expose the newest rows before asserting the final share.
    _, height = ui.png_dimensions(ui.adb("exec-out", "screencap", "-p", binary=True))
    for _ in range(8):
        tree = ui.snapshot()
        if text in review.labels(tree):
            return
        band = review.inbox_hit_band(tree, height)
        if band:
            top, bottom = band
            ui.swipe_fraction(0.52, (top + 0.18 * (bottom - top)) / height,
                              0.52, (top + 0.87 * (bottom - top)) / height, duration=270)
    ui.wait_labels(text)


def restart():
    ui.shell("am", "force-stop", ui.PACKAGE)
    if ui.shell("sh", "-c", f"pidof {ui.PACKAGE} || true"):
        raise RuntimeError("The process was not stopped before reopening.")
    enter_inbox()


def export_backup():
    ui.tap_label("設定")
    ui.tap_reachable("備份與匯出")
    ui.tap_reachable("匯出未加密的 ZIP")

    def save_picker():
        tree = ui.snapshot()
        for node in ui.find_nodes(tree, None):
            package = node.get("package", "")
            resource = node.get("resource-id", "")
            labels = {label.casefold() for label in ui.labels_of(node)}
            if package.endswith(".documentsui") and node.get("enabled") == "true" and (
                resource.endswith((":id/button1", ":id/save_button", ":id/action_menu_save"))
                or labels.intersection(("save", "儲存"))
            ):
                return (node,)
        return None

    ui.poll("Android Save dialog", save_picker, seconds=50)
    tree = ui.snapshot()
    roots = ui.matching(tree, ("Show roots", "Open navigation drawer", "顯示根目錄", "開啟導覽匣"), exact=False)
    already_downloads = any(node.get("resource-id", "").endswith(":id/breadcrumb_text")
                            for node in ui.matching(tree, ("Downloads", "下載")))
    if not already_downloads and any(ui.click_node(node) for node in roots):
        downloads = ui.poll("Downloads root", lambda: ui.matching(ui.snapshot(), ("Downloads", "下載")), seconds=30)
        if not any(ui.click_node(node) for node in downloads):
            raise RuntimeError("The Downloads root could not be selected.")
    if not ui.click_node(ui.poll("enabled system Save button", save_picker, seconds=30)[0]):
        raise RuntimeError("The system Save button was not tappable.")
    ui.poll("return from the Android picker", ui.where_is_app)
    ui.wait_labels("已匯出備份。")
    paths = ui.shell("find", "/sdcard/Download", "-maxdepth", "1", "-name", "Enfold-backup*.zip").splitlines()
    if len(paths) != 1:
        raise RuntimeError(f"Expected one backup in Downloads, got {len(paths)}")
    return ui.adb("exec-out", "cat", paths[0], binary=True)


def run(apk, output):
    review.device_guard()
    ui.adb("install", str(apk), timeout=180)
    ui.zh_tw()
    ui.set_orientation("port")
    ui.shell("cmd", "connectivity", "airplane-mode", "enable")
    ui.shell("svc", "wifi", "disable")
    ui.shell("svc", "data", "disable")
    if ui.shell("settings", "get", "global", "airplane_mode_on") != "1":
        raise RuntimeError("Unable to isolate the AVD from the network.")

    enter_inbox()
    start = time.monotonic()
    original = []
    for batch in range(3):
        values = [f"Release stress batch {batch:02d} entry {slot:02d}。文字原樣保留。" for slot in range(12)]
        for value in values:
            deliver_text(value)
        original.extend(values)
        wait_for_tail(values[-1])
        print(f"Delivered burst {batch + 1}; last note is visible.", flush=True)
        if batch != 2:
            restart()
            wait_for_tail(values[-1])

    restart()
    wait_for_tail(original[-1])
    package_bytes = export_backup()
    with zipfile.ZipFile(io.BytesIO(package_bytes)) as backup:
        manifest = json.loads(backup.read("manifest.json"))
        rows = [json.loads(line) for line in backup.read("records.jsonl").splitlines()]
    captures = Counter(row["text"] for row in rows if row["kind"] == "text")
    if Counter(original) != captures or len(rows) != len(original) or manifest["recordCount"] != len(original):
        raise RuntimeError(f"Backup did not preserve exactly the {len(original)} accepted shares "
                           f"(records={len(rows)}, unique text={len(captures)}).")
    if len({row["id"] for row in rows}) != len(original) or any(row["source"] != "share" for row in rows):
        raise RuntimeError("The backup contains duplicate identifiers or altered source metadata.")

    result = dict(status="pass", api=35, offline=True, shares=len(original), bursts=3,
                  forceStops=3, uniqueBackupRecords=len(rows), originalTextMatches=len(original),
                  elapsedSeconds=round(time.monotonic() - start, 1))
    output.mkdir(parents=True, exist_ok=True)
    (output / "release-stress.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, sort_keys=True), flush=True)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("usage: capture-release-stress.py RELEASE_APK OUTPUT_DIRECTORY")
    try:
        run(Path(sys.argv[1]), Path(sys.argv[2]))
    except Exception:
        try:
            print("Final window:", [line.strip() for line in ui.shell("dumpsys", "window").splitlines()
                                    if "mCurrentFocus=" in line], flush=True)
            for node in ui.find_nodes(ui.snapshot(), None):
                if any(ui.labels_of(node)):
                    print("Final UI:", node.get("package"), node.get("resource-id"),
                          ui.labels_of(node), node.get("enabled"), flush=True)
        except Exception as diagnostic:
            print(f"Window diagnostics unavailable: {diagnostic!r}", flush=True)
        raise
