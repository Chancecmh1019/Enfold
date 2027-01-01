"""Compare the dock's rendered pixels before and after swipes at each edge."""
import importlib.util
import os
from pathlib import Path
import re
import subprocess
import time

spec = importlib.util.spec_from_file_location("review", "scripts/capture-emulator-screenshots.py")
review = importlib.util.module_from_spec(spec)
spec.loader.exec_module(review)
output = Path("build/dock-review")
output.mkdir(parents=True, exist_ok=True)


def setup():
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
    os.environ["FINAL_ZIP_REVIEW"] = "true"
    review.select_review_archive()
    review.tap_reachable("還原")
    review.tap_label("返回")
    review.tap_label("收件匣")
    tree = review.wait_labels(review.IMAGE_TITLE, "收進 Enfold")
    nodes = review.matching(tree, ("收進 Enfold",), review.PACKAGE, exact=False)
    for node in nodes:
        bounds = tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))
        if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
            return bounds
    raise RuntimeError("Could not locate the Add control")


def capture(label, bounds):
    time.sleep(1.0)
    screen = output / (label + ".png")
    screen.write_bytes(review.adb("exec-out", "screencap", "-p", binary=True))
    l, t, r, b = bounds
    return subprocess.check_output([
        "ffmpeg", "-v", "error", "-threads", "1", "-i", str(screen),
        "-vf", f"crop={r-l}:{b-t}:{l}:{t}", "-threads", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-",
    ], timeout=20)


def diff(a, b):
    if not a or len(a) != len(b):
        raise RuntimeError("Mismatched dock pixels")
    return sum(abs(x - y) for x, y in zip(a, b)) / len(a)


try:
    bounds = setup()
    start = capture("top-before", bounds)
    review.swipe_fraction(0.44, 0.38, 0.44, 0.74, duration=155)
    top_after = capture("top-after", bounds)
    top_diff = diff(start, top_after)
    assert top_diff <= 0.30, f"Dock changed at the top: {top_diff:.3f}"
    for _ in range(6):
        review.swipe_fraction(0.44, 0.77, 0.44, 0.30, duration=115)
        time.sleep(0.45)
    review.wait_labels("山行紀錄")
    bottom = capture("bottom-before", bounds)
    movement = diff(start, bottom)
    assert movement > 0.30, f"No visible dock change while scrolling: {movement:.3f}"
    review.swipe_fraction(0.44, 0.72, 0.44, 0.34, duration=150)
    bottom_after = capture("bottom-after", bounds)
    bottom_diff = diff(bottom, bottom_after)
    assert bottom_diff <= 0.30, f"Dock changed at the bottom: {bottom_diff:.3f}"
    result = f"Mean absolute dock pixel change: top {top_diff:.3f}, while scrolling {movement:.3f}, bottom {bottom_diff:.3f}"
    print(result, flush=True)
    (output / "result.txt").write_text(result + "\n")
except Exception as failure:
    (output / "failure.txt").write_text(repr(failure) + "\n")
    try:
        (output / "failure.png").write_bytes(review.adb("exec-out", "screencap", "-p", binary=True))
    except Exception:
        pass
    raise
