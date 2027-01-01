#!/usr/bin/env python3
"""Record the real launcher handoff and verify the capture entry remains direct."""
import importlib.util
import json
import shlex
import struct
from pathlib import Path
import subprocess
import sys
import time

SPEC = importlib.util.spec_from_file_location(
    "emulator_review", Path(__file__).with_name("capture-emulator-screenshots.py"))
ui = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(ui)


def exact_labels(tree, package=ui.PACKAGE):
    return {node.get(key, "") for node in ui.find_nodes(tree, package)
            for key in ("text", "content-desc")}


def wait_exact(*labels):
    def ready():
        tree = ui.snapshot()
        return tree if set(labels) <= exact_labels(tree) and ui.where_is_app() else None
    return ui.poll(f"exact visible labels {labels!r}", ready, seconds=35)


def launcher():
    ui.shell("am", "start", "-W", "-a", "android.intent.action.MAIN",
             "-c", "android.intent.category.LAUNCHER", "-n", ui.ACTIVITY)


def tap_launcher_icon():
    ui.go_home()
    ui.swipe_fraction(0.48, 0.89, 0.48, 0.28)
    ui.tap_label("Enfold", package=ui.LAUNCHER, seconds=15)


def record(output, name, trigger):
    remote = f"/sdcard/Enfold-{name}.mp4"
    ui.shell("rm", "-f", remote)
    # Debug cold starts on CI can spend several seconds in the native window;
    # keep the recording open long enough to include the final interactive frame.
    duration = "19" if name == "first-launch-after-share" else "16"
    with subprocess.Popen(
        ["adb", "shell", "screenrecord", "--size", "540x1200", "--bit-rate", "3000000",
         "--time-limit", duration, remote],
        stdout=subprocess.DEVNULL, stderr=subprocess.PIPE,
    ) as proc:
        time.sleep(0.75)
        try:
            trigger()
        finally:
            _, error = proc.communicate(timeout=26)
        if proc.returncode:
            raise RuntimeError(f"screenrecord {name}: {error.decode(errors='replace')}")
    ui.adb("pull", remote, str(output / f"{name}.mp4"))
    ui.shell("rm", "-f", remote)
    if (output / f"{name}.mp4").stat().st_size < 10_000:
        raise RuntimeError(f"Empty launch recording: {name}")


def horizon_sample(raw):
    # AOSP screencap writes uint32 width, height, pixel format, and data space,
    # followed by tightly packed rows. RGB888, RGBX8888 and RGBA8888 start RGB.
    if len(raw) < 16:
        raise RuntimeError("Missing AOSP screencap header")
    width, height, pixel_format, _ = struct.unpack_from("<IIII", raw)
    bpp = {1: 4, 2: 4, 3: 3}.get(pixel_format)
    if not bpp or width < 240 or height < 360 or len(raw) != 16 + width * height * bpp:
        raise RuntimeError(f"Unexpected AOSP frame geometry: {width}×{height}, format {pixel_format}")
    sample = bytearray()
    for row in range(18):
        y = int(height * (0.80 + 0.15 * (row + 0.5) / 18))
        for column in range(48):
            x = int(width * (0.10 + 0.80 * (column + 0.5) / 48))
            start = 16 + (y * width + x) * bpp
            sample.extend(raw[start:start + 3])
    return sample


def capture_palette(output, name):
    png = ui.adb("exec-out", "screencap", "-p", binary=True)
    (output / f"{name}.png").write_bytes(png)
    return horizon_sample(ui.adb("exec-out", "screencap", binary=True))


def install_brand_color_fixture():
    # This is the production preference layout, seeded only in the disposable
    # debug APK so both branches are checked on the same wallpaper/configuration.
    command = shlex.join(["run-as", ui.PACKAGE, "sh", "-c",
                          "mkdir -p shared_prefs && cat > shared_prefs/appearance.xml"])
    xml = b'<map><boolean name="dynamic_color" value="false" /></map>'
    subprocess.run(["adb", "shell", command], input=xml, check=True, timeout=10)


def cold():
    ui.shell("am", "force-stop", ui.PACKAGE)
    ui.shell("input", "keyevent", "KEYCODE_HOME")


def main():
    apk, output = Path(sys.argv[1]), Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    ui.adb("install", str(apk.resolve()), timeout=180)
    ui.zh_tw()
    ui.theme(False)
    ui.set_font_scale("1.0")
    ui.ensure_boot_ready()
    scales = ("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
    for scale in scales:
        ui.shell("settings", "put", "global", scale, "1")
    cold()
    record(output, "first-run", launcher)
    wait_exact("留存重要資訊", "繼續設定")
    wallpaper_palette = capture_palette(output, "first-run-system-colors")
    ui.tap_label("繼續設定")
    wait_exact("選擇語言")
    ui.tap_label("略過")
    wait_exact("收好筆記與檔案")
    ui.tap_label("略過")
    wait_exact("收件匣", "收藏集", "設定")
    cold()
    record(output, "return-launch", launcher)
    wait_exact("收件匣", "收藏集", "設定")
    # An explicit capture intent must expose the native capture UI without replaying first run.
    cold()
    record(output, "direct-capture", lambda: ui.shell(
        "am", "start", "-W", "-a", "com.enfold.studio.action.CAPTURE_MENU", "-n", ui.ACTIVITY))
    wait_exact("文字、連結與語音")
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    wait_exact("收件匣", "收藏集", "設定")
    for scale in scales:
        ui.shell("settings", "put", "global", scale, "0")
    cold()
    record(output, "reduced-motion", launcher)
    wait_exact("收件匣", "收藏集", "設定")
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    cold()
    record(output, "first-run-reduced-motion", launcher)
    wait_exact("留存重要資訊", "繼續設定")
    ui.tap_label("繼續設定")
    wait_exact("選擇語言")
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    ui.theme(True)
    ui.set_font_scale("2.0")
    for scale in scales:
        ui.shell("settings", "put", "global", scale, "1")
    cold()
    record(output, "first-run-dark-font200", launcher)
    wait_exact("留存重要資訊", "繼續設定")
    ui.tap_label("繼續設定")
    wait_exact("選擇語言")
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    ui.theme(False)
    ui.set_font_scale("1.0")
    sample = "Shared note before the first launcher visit"
    ui.shell("am", "start", "-W", "-a", "android.intent.action.SEND", "-t", "text/plain",
             "--es", "android.intent.extra.TEXT", sample, "-n", ui.ACTIVITY)
    ui.wait_labels(sample)
    # Do not force-stop here: tap AOSP Launcher while the original share task is alive.
    record(output, "first-launch-after-share", tap_launcher_icon)
    wait_exact("留存重要資訊", "繼續設定")
    ui.tap_label("繼續設定")
    wait_exact("選擇語言")
    ui.tap_label("略過")
    wait_exact("收好筆記與檔案")
    ui.tap_label("略過")
    wait_exact("收件匣", "收藏集", "設定")
    ui.wait_labels(sample)
    tap_launcher_icon()
    wait_exact("收件匣", "收藏集", "設定")
    ui.wait_labels(sample)
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    cold()
    install_brand_color_fixture()
    launcher()
    wait_exact("留存重要資訊", "繼續設定")
    time.sleep(1.6)
    brand_palette = capture_palette(output, "first-run-brand-colors")
    if len(wallpaper_palette) != 48 * 18 * 3 or len(brand_palette) != len(wallpaper_palette):
        raise RuntimeError("Could not decode settled launch palette evidence")
    palette_delta = sum(abs(left - right) for left, right in zip(wallpaper_palette, brand_palette)) / len(brand_palette)
    if palette_delta < 1.0:
        raise RuntimeError(f"The stock AOSP wallpaper and brand launch render match: delta {palette_delta:.3f}")
    (output / "launch-review.json").write_text(json.dumps({
        "api": 35,
        "locale": "zh-TW",
        "settledHorizonMeanRgbAbsoluteDifference": round(palette_delta, 3),
        "verified": ["first-run language selection", "next cold launch enters inbox",
                     "capture intent opens capture sheet", "zero animation scale enters inbox",
                     "zero animation scale first-run artwork continues to language",
                     "dark 200 percent first-run artwork continues to language",
                     "share before first launcher visit keeps the capture and first use runs only once",
                     "stock wallpaper and brand-colored launch render differently"],
        "visual_evidence": "See attached real emulator recordings.",
    }, indent=2) + "\n")


if __name__ == "__main__":
    main()
