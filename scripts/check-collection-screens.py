"""Exercise collection navigation and save screenshots at two font scales."""
from pathlib import Path
import importlib.util
import os

module = importlib.util.spec_from_file_location("review", "scripts/capture-emulator-screenshots.py")
review = importlib.util.module_from_spec(module)
module.loader.exec_module(review)
output = Path("build/collection-screens")
output.mkdir(parents=True, exist_ok=True)
apk = "androidApp/build/outputs/apk/debug/androidApp-debug.apk"

try:
    review.adb("wait-for-device")
    if not review.adb("get-serialno").startswith("emulator-"):
        raise RuntimeError("This check requires an emulator")
    review.ensure_boot_ready()
    review.adb("install", "-r", apk, timeout=180)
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
    review.tap_label("收藏集")
    review.wait_labels(review.COLLECTION_TITLE, "新增收藏集")
    for scale in ("1.0", "2.0"):
        review.set_font_scale(scale)
        review.poll("app configured to large text", review.where_is_app)
        review.wait_labels(review.COLLECTION_TITLE, "新增收藏集")
        review.capture(output, "overview-" + scale, (0, 600), "port", review.COLLECTION_TITLE)
        review.tap_label(review.COLLECTION_TITLE, exact=False)
        review.wait_labels(review.COLLECTION_TITLE, "返回", "加入收藏集")
        review.capture(output, "collection-" + scale, (0, 600), "port", review.COLLECTION_TITLE, "返回", "加入收藏集")
        review.tap_label("返回")
        review.wait_labels(review.COLLECTION_TITLE, "新增收藏集")
        review.tap_label(review.COLLECTION_TITLE, exact=False)
        review.wait_labels("返回", "加入收藏集")
        review.shell("input", "keyevent", "KEYCODE_BACK")
        review.wait_labels(review.COLLECTION_TITLE, "新增收藏集")
finally:
    for name, get in (
        ("last.png", lambda: review.adb("exec-out", "screencap", "-p", binary=True)),
        ("crash.txt", lambda: review.adb("logcat", "-b", "crash", "-d").encode()),
    ):
        try:
            (output / name).write_bytes(get())
        except Exception as error:
            print(f"Could not capture {name}: {error}")
