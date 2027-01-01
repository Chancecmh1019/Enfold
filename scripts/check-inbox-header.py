"""Exercise the pinned home header over scrolled cards, in light and dark."""
import importlib.util
import os
from pathlib import Path
import re
import time

spec = importlib.util.spec_from_file_location("review", "scripts/capture-emulator-screenshots.py")
review = importlib.util.module_from_spec(spec)
spec.loader.exec_module(review)
output = Path("build/header-review")
output.mkdir(parents=True, exist_ok=True)
subtitle = "目前沒有需要確認的事項。"


def bounds(node):
    return tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))


def screenshot(name):
    (output / (name + ".png")).write_bytes(review.adb("exec-out", "screencap", "-p", binary=True))


try:
    review.adb("wait-for-device")
    if not review.adb("get-serialno").startswith("emulator-"):
        raise RuntimeError("This check requires an emulator")
    review.ensure_boot_ready()
    review.adb("install", "-r", "androidApp/build/outputs/apk/debug/androidApp-debug.apk", timeout=180)
    review.zh_tw()
    review.set_orientation("port")
    review.set_font_scale("1.0")
    review.start_app()
    review.tap_label("略過")
    review.wait_labels("收件匣", "設定")
    review.prepare_review_fixture()
    review.tap_label("設定")
    os.environ["FINAL_ZIP_REVIEW"] = "true"
    review.select_review_archive()
    review.tap_reachable("還原")
    review.tap_label("返回")
    review.tap_label("收件匣")
    for dark in (True, False):
        review.theme(dark)
        review.wait_labels(subtitle, "全部", "圖片")
        if dark:
            review.swipe_fraction(0.44, 0.50, 0.44, 0.37, duration=600)
        # Use the non-interactive status line directly above the grid as the tap target.
        tree = review.wait_labels(subtitle, "全部", "圖片")
        label = review.matching(tree, (subtitle,), review.PACKAGE, exact=False)[0]
        l, t, r, b = bounds(label)
        x, y = (l + r) // 2, (t + b) // 2
        mode = "dark" if dark else "light"
        screenshot(mode + "-scrolled")
        review.shell("input", "tap", x, y)
        time.sleep(0.4)
        after = review.snapshot()
        if review.has_labels(after, "關閉", "更多") or not review.has_labels(after, subtitle, "圖片"):
            raise RuntimeError(f"Header status tap opened a surface in {mode}")
        review.tap_label("圖片")
        review.wait_labels("圖片", subtitle)
        review.tap_label("全部")
        review.tap_label("搜尋")
        review.wait_labels("返回", "搜尋")
        review.tap_label("返回")
        review.wait_labels(subtitle, "全部")
        print(f"{mode}: header status tap stays on Inbox; filter and search receive touches.", flush=True)
except Exception as failure:
    (output / "failure.txt").write_text(repr(failure) + "\n")
    try:
        screenshot("failure")
    except Exception:
        pass
    raise
