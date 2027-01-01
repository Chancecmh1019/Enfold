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
output = Path("build/filter-rail-review")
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
        tree = review.wait_labels("全部", "圖片", "搜尋", review.IMAGE_TITLE)
        assert not review.matching(tree, ("目前沒有需要確認的事項。",), review.PACKAGE)
        screenshot(mode + "-inbox")
        review.tap_label("圖片")
        review.wait_labels("圖片", review.IMAGE_TITLE)
        review.tap_label("全部")
        review.tap_label("搜尋")
        review.wait_labels("返回", "搜尋")
        review.tap_label("返回")
        tree = review.wait_labels("全部", review.IMAGE_TITLE)
        x0, y0, x1, y1 = map(int, re.findall(r"\d+", review.matching(
            tree, (review.IMAGE_TITLE,), review.PACKAGE, exact=False,
        )[0].get("bounds", "")))
        x, y = (x0 + x1) // 2, (y0 + y1) // 2
        review.shell("input", "swipe", x, y, x, y, 850)
        review.wait_labels("已選取 1 筆", "全選", "取消")
        screenshot(mode + "-selected")
        review.tap_label("取消")
        review.wait_labels("全部", "搜尋")
        print(f"{mode}: filter, search and long press exercised.", flush=True)

    def model_tile_top(tree):
        nodes = review.matching(tree, ("離線模型",), review.PACKAGE, exact=False)
        return min((int(re.findall(r"\d+", node.get("bounds", ""))[1]) for node in nodes), default=None)

    review.theme(True)
    review.set_font_scale("2.0")
    review.tap_label("設定")
    tree = review.wait_labels("離線模型")
    first_y = model_tile_top(tree)
    assert first_y is not None
    screenshot("settings-before-scroll-200")
    review.swipe_fraction(0.48, 0.70, 0.48, 0.26, duration=600)
    tree = review.snapshot()
    assert model_tile_top(tree) != first_y, "Settings did not scroll before re-entry"
    review.tap_label("收藏集")
    review.wait_labels("收藏集")
    review.tap_label("設定")
    tree = review.wait_labels("離線模型")
    assert model_tile_top(tree) == first_y, "Settings overview did not return to the top"
    screenshot("settings-after-tab-return-200")

    review.tap_reachable("備份")
    review.wait_labels("匯入備份")
    review.tap_label("收藏集")
    review.tap_label("設定")
    tree = review.wait_labels("離線模型")
    assert model_tile_top(tree) == first_y
    assert not review.has_labels(tree, "匯入備份")
    print("Settings: both scrolled overview and backup subpage reopen the overview at the top.", flush=True)

    review.set_font_scale("1.0")
    review.shell("settings", "put", "global", "animator_duration_scale", "1.0")
    for label in ("離線模型", "收藏庫與捷徑", "備份", "垃圾桶", "辨識與背景作業",
                  "個人詞庫", "記憶與個人化", "隱私與連接", "診斷"):
        review.tap_reachable(label)
        review.wait_labels("返回", label)
        review.tap_label("返回")
        review.wait_labels("關於")
        print(f"Opened and returned: {label}", flush=True)
    review.shell("settings", "put", "global", "animator_duration_scale", "0.0")
    review.tap_reachable("備份", direction="up")
    review.wait_labels("返回", "匯入備份")
    review.tap_label("返回")
    review.wait_labels("關於")
    review.shell("settings", "put", "global", "animator_duration_scale", "1.0")
    try:
        review.tap_label("收件匣")
        review.tap_label("設定")
        remote = "/sdcard/enfold-settings-motion.mp4"
        with subprocess.Popen(["adb", "shell", "screenrecord", "--size", "540x1200", "--time-limit", "14", remote],
                              stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL) as video:
            time.sleep(1.0)
            review.tap_reachable("離線模型")
            review.tap_label("返回")
            review.tap_reachable("備份")
            review.tap_label("返回")
            video.wait(timeout=20)
        review.adb("pull", remote, str(output / "settings-motion.mp4"))
    except (OSError, RuntimeError, subprocess.SubprocessError) as exc:
        print(f"Optional motion recording unavailable: {exc}", flush=True)
except Exception as failure:
    (output / "failure.txt").write_text(repr(failure) + "\n", encoding="utf-8")
    try:
        screenshot("failure")
    except Exception:
        pass
    raise
