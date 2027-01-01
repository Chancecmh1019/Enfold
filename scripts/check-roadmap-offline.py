"""Exercise the text recognition queue control and evidence export on AOSP."""
import csv
import importlib.util
import io
import os
import time
from pathlib import Path

spec = importlib.util.spec_from_file_location("review", "scripts/capture-emulator-screenshots.py")
review = importlib.util.module_from_spec(spec)
spec.loader.exec_module(review)
output = Path("build/roadmap-offline-review")
output.mkdir(parents=True, exist_ok=True)
pause = "暫停文字辨識佇列"
resume = "繼續文字辨識佇列"


def screenshot(name):
    time.sleep(0.5)
    (output / (name + ".png")).write_bytes(review.adb("exec-out", "screencap", "-p", binary=True))


def open_processing():
    review.tap_label("設定")
    review.tap_reachable("辨識與背景作業")
    review.wait_labels("辨識佇列")


try:
    review.adb("wait-for-device")
    if not review.adb("get-serialno").startswith("emulator-"):
        raise RuntimeError("An isolated emulator is required.")
    review.poll("boot complete", lambda: review.shell("getprop", "sys.boot_completed") == "1", seconds=150)
    review.poll("user unlocked", lambda: "RUNNING_UNLOCKED" in review.shell("am", "get-started-user-state", "0"), seconds=90)
    review.shell("input", "keyevent", "KEYCODE_WAKEUP")
    review.shell("wm", "dismiss-keyguard")
    review.shell("cmd", "power", "set-mode", "1")
    review.adb("install", "-r", "androidApp/build/outputs/apk/debug/androidApp-debug.apk", timeout=180)
    review.zh_tw()
    review.set_orientation("port")
    review.set_font_scale("1.0")
    review.theme(False)
    review.start_app()
    review.tap_label("略過")
    open_processing()
    review.tap_reachable(pause)
    review.wait_labels(resume, "佇列已暫停")
    screenshot("ocr-paused")
    review.shell("am", "force-stop", review.PACKAGE)
    review.start_app()
    tree = review.snapshot()
    if not review.has_labels(tree, "辨識佇列"):
        open_processing()
    review.tap_reachable(resume)
    review.wait_labels(pause)
    screenshot("ocr-resumed")
    print("OCR pause remained set after force-stop and relaunch.", flush=True)

    review.tap_label("返回")
    review.prepare_review_fixture()
    os.environ["FINAL_ZIP_REVIEW"] = "true"
    review.select_review_archive()
    review.tap_reachable("還原")
    review.tap_label("返回")
    review.tap_reachable("收藏庫與捷徑")
    review.tap_reachable("來源證據 CSV")
    tree = review.poll("Android document creator",
                       lambda: review.matching(review.snapshot(), ("SAVE", "Save", "儲存", "保存"), exact=True))
    assert any(review.click_node(node) for node in tree), "Cannot save to the emulator destination"
    review.poll("Return from document creator", review.where_is_app)
    def read_evidence():
        for folder in ("Download", "Documents"):
            path = f"/storage/emulated/0/{folder}/Enfold-Evidence.csv"
            data = review.shell("sh", "-c", f"if [ -s {path} ]; then cat {path}; fi")
            parsed = list(csv.DictReader(io.StringIO(data)))
            if parsed:
                return parsed
        return None

    rows = review.poll("Created evidence CSV with source rows", read_evidence, seconds=45)
    assert len(rows) > 0
    assert {"Capture ID", "Evidence Lane", "Start UTF16", "End UTF16 Exclusive"} <= rows[0].keys()
    assert any(row["Evidence Lane"] == "original" for row in rows)
    assert all(len(row["Evidence SHA256"]) == 64 for row in rows)
    screenshot("evidence-export")
    (output / "evidence.txt").write_text(f"Exported {len(rows)} synthetic evidence rows.\n", encoding="utf-8")
    print(f"SAF created {len(rows)} source-linked rows from the synthetic collection.", flush=True)
except Exception as failure:
    (output / "failure.txt").write_text(repr(failure) + "\n", encoding="utf-8")
    try:
        screenshot("failure")
    except Exception:
        pass
    raise
