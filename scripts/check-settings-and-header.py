"""Exercise the pinned home header over scrolled cards, in light and dark."""
import importlib.util
import os
from pathlib import Path
import re
import time

spec = importlib.util.spec_from_file_location("review", "scripts/capture-emulator-screenshots.py")
review = importlib.util.module_from_spec(spec)
spec.loader.exec_module(review)
output = Path("build/settings-review")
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
    review.theme(True)
    review.start_app()
    review.tap_label("略過")
    review.wait_labels("收件匣", "設定")
    review.prepare_review_fixture()
    review.tap_label("設定")
    tree = review.wait_labels("離線模型", "備份")
    assert not review.matching(tree, ("隱私政策", "第三方授權"), review.PACKAGE)
    screenshot("settings-dark")
    review.tap_reachable("個人詞庫")
    tree = review.wait_labels("個人詞庫", "個人詞庫，以逗號分隔")
    assert not review.matching(tree, ("儲存詞庫",), review.PACKAGE)
    edit = review.matching(tree, ("個人詞庫，以逗號分隔",), review.PACKAGE, exact=False)
    assert any(review.click_node(node) for node in edit), "Personal terms field not tappable"
    review.shell("input", "text", "Laboratory")
    review.wait_labels("Laboratory", "儲存詞庫")
    review.shell("input", "keyevent", "KEYCODE_BACK")
    review.tap_reachable("儲存詞庫")
    tree = review.wait_labels("Laboratory", "個人詞庫")
    assert not review.matching(tree, ("儲存詞庫",), review.PACKAGE)
    screenshot("personal-terms")
    review.tap_label("返回")
    review.tap_reachable("個人詞庫")
    review.wait_labels("個人詞庫", "Laboratory")
    review.tap_label("返回")
    review.tap_label("關於")
    review.wait_labels("隱私政策", "第三方授權")
    screenshot("about-legal")
    review.shell("input", "keyevent", "KEYCODE_BACK")
    review.wait_labels("離線模型")
    review.tap_reachable("隱私與連接")
    tree = review.wait_labels("隱私與連接")
    assert not review.matching(tree, ("隱私政策", "第三方授權"), review.PACKAGE)
    review.tap_label("返回")
    print("Settings: moved terms saved and reloaded; legal links present in About.", flush=True)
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
