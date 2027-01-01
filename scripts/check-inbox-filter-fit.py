"""Capture and exercise the Inbox filter rail and Settings re-entry on an AOSP phone."""
import importlib.util
import os
import re
import subprocess
import time
from pathlib import Path

spec = importlib.util.spec_from_file_location("review", "scripts/capture-emulator-screenshots.py")
review = importlib.util.module_from_spec(spec)
spec.loader.exec_module(review)
output = Path("build/filter-fit-review")
output.mkdir(parents=True, exist_ok=True)

def screenshot(name):
    time.sleep(0.7)
    (output / (name + ".png")).write_bytes(review.adb("exec-out", "screencap", "-p", binary=True))

try:
    review.adb("wait-for-device")
    if not review.adb("get-serialno").startswith("emulator-"):
        raise RuntimeError("An emulator is required.")
    review.poll("boot complete", lambda: review.shell("getprop", "sys.boot_completed") == "1", seconds=150)
    review.poll("user unlocked", lambda: "RUNNING_UNLOCKED" in review.shell("am", "get-started-user-state", "0"), seconds=90)
    review.shell("input", "keyevent", "KEYCODE_WAKEUP")
    review.shell("wm", "dismiss-keyguard")
    review.shell("cmd", "power", "set-mode", "0")
    review.adb("install", "-r", "androidApp/build/outputs/apk/debug/androidApp-debug.apk", timeout=180)
    review.zh_tw()
    review.set_orientation("port")
    review.set_font_scale("1.0")
    review.theme(True)
    review.start_app()
    review.tap_label("略過")
    review.wait_labels("全部", "圖片", "搜尋")
    screenshot("dark-empty")
    review.prepare_review_fixture()
    review.tap_label("設定")
    os.environ["FINAL_ZIP_REVIEW"] = "true"
    review.select_review_archive()
    review.tap_reachable("還原")
    review.tap_label("返回")
    review.tap_label("收件匣")
    for dark in (True, False):
        review.theme(dark)
        mode = "dark" if dark else "light"
        tree = review.wait_labels("全部", "圖片", "語音筆記", "筆記", "搜尋", review.IMAGE_TITLE)
        for label in ("全部", "圖片", "語音筆記", "筆記", "搜尋"):
            assert review.matching(tree, (label,), review.PACKAGE), f"Missing {label} at default width"
        screenshot(mode + "-compact-filters")
    review.set_font_scale("2.0")
    review.wait_labels("全部", "搜尋")
    screenshot("large-font-filters")
    review.tap_label("搜尋")
    review.wait_labels("返回", "搜尋")
    print("Four labels reached at default width; search remains available at 200 percent.", flush=True)
except Exception as failure:
    (output / "failure.txt").write_text(repr(failure) + "\n", encoding="utf-8")
    try:
        screenshot("failure")
    except Exception:
        pass
    raise
