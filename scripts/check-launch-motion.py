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
from xml.etree import ElementTree as ET

SPEC = importlib.util.spec_from_file_location(
    "emulator_review", Path(__file__).with_name("capture-emulator-screenshots.py"))
ui = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(ui)


def exact_labels(tree, package=ui.PACKAGE):
    return {node.get(key, "") for node in ui.find_nodes(tree, package)
            for key in ("text", "content-desc")}


def wait_exact(*labels, any_of=()):
    def ready():
        ui.adb("shell", "rm", "-f", ui.REMOTE_XML, timeout=5)
        ui.adb("shell", "uiautomator", "dump", ui.REMOTE_XML, timeout=10)
        tree = ET.fromstring(ui.adb("shell", "cat", ui.REMOTE_XML, timeout=5))
        if ui.close_system_anr(tree):
            return None
        visible = exact_labels(tree)
        return tree if set(labels) <= visible and (not any_of or visible.intersection(any_of)) and ui.where_is_app() else None
    return ui.poll(f"exact visible labels {labels!r} with any of {any_of!r}", ready, seconds=48)


def launcher():
    ui.shell("am", "start", "-W", "-a", "android.intent.action.MAIN",
             "-c", "android.intent.category.LAUNCHER", "-n", ui.ACTIVITY)


def tap_launcher_icon():
    ui.go_home()
    ui.swipe_fraction(0.48, 0.89, 0.48, 0.28)
    ui.tap_label("Enfold", package=ui.LAUNCHER, seconds=15)


def finished_frame(output, name):
    image = ui.adb("exec-out", "screencap", "-p", binary=True)
    ui.png_dimensions(image)
    (output / f"{name}.png").write_bytes(image)


def record_observed_motion(output, name, trigger, visible, seconds=16):
    # This is the same guest recording configuration used by the successful
    # integrated AOSP proof. Start recording only after all functional checks.
    remote = f"/sdcard/Enfold-{name}.mp4"
    ui.shell("rm", "-f", remote)
    with subprocess.Popen(
        ["adb", "shell", "screenrecord", "--size", "540x1200", "--bit-rate", "3000000",
         "--time-limit", str(seconds), remote],
        stdout=subprocess.DEVNULL, stderr=subprocess.PIPE,
    ) as proc:
        try:
            time.sleep(0.65)
            trigger()
            visible()
        finally:
            try:
                _, error = proc.communicate(timeout=seconds + 8)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.communicate(timeout=5)
                raise
        if proc.returncode:
            raise RuntimeError(f"screenrecord {name}: {error.decode(errors='replace')}")
    target = output / f"{name}.mp4"
    ui.adb("pull", remote, str(target))
    ui.shell("rm", "-f", remote)
    with target.open("rb") as video:
        header = video.read(12)
    if target.stat().st_size < 10_000 or header[4:8] != b"ftyp":
        raise RuntimeError(f"Missing valid AOSP MP4 launch recording: {name}")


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


LIFT_LABEL = "往上滑動，或點此展開"
ENTER_LABEL = "點一下進入"
SKIP_LABEL = "略過開場"
LANGUAGE_LABEL = "選擇語言"


def reveal_by_drag(check_short_drag=False):
    wait_exact(LIFT_LABEL, SKIP_LABEL)
    if check_short_drag:
        ui.swipe_fraction(0.44, 0.81, 0.44, 0.75)
        wait_exact(LIFT_LABEL, SKIP_LABEL)
    ui.swipe_fraction(0.44, 0.81, 0.44, 0.52, duration=740)
    wait_exact(ENTER_LABEL, SKIP_LABEL)


def reveal_by_button():
    tree = wait_exact(SKIP_LABEL, any_of=(ENTER_LABEL, LIFT_LABEL))
    if ENTER_LABEL not in exact_labels(tree):
        ui.tap_label(LIFT_LABEL)
    wait_exact(ENTER_LABEL, SKIP_LABEL)


def tap_enter():
    ui.tap_label(ENTER_LABEL)
    wait_exact(LANGUAGE_LABEL)


def see_first_run_and_language():
    reveal_by_drag()
    tap_enter()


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
    launcher()
    wait_exact(LIFT_LABEL, SKIP_LABEL)
    finished_frame(output, "first-run-parked")
    reveal_by_drag(check_short_drag=True)
    wallpaper_palette = capture_palette(output, "first-run-system-colors")
    tap_enter()
    finished_frame(output, "first-run-language-after-tap")
    ui.tap_label("略過")
    wait_exact("收好筆記與檔案")
    ui.tap_label("略過")
    wait_exact("收件匣", "收藏集", "設定")
    cold()
    launcher()
    wait_exact("收件匣", "收藏集", "設定")
    finished_frame(output, "return-inbox")
    # An explicit capture intent must expose the native capture UI without replaying first run.
    cold()
    ui.shell("am", "start", "-W", "-a", "com.enfold.studio.action.CAPTURE_MENU", "-n", ui.ACTIVITY)
    wait_exact("文字、連結與語音")
    finished_frame(output, "direct-capture-ready")
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    wait_exact("收件匣", "收藏集", "設定")
    for scale in scales:
        ui.shell("settings", "put", "global", scale, "0")
    cold()
    tap_launcher_icon()
    wait_exact("收件匣", "收藏集", "設定")
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    cold()
    tap_launcher_icon()
    tree = wait_exact(ENTER_LABEL, SKIP_LABEL)
    if LIFT_LABEL in exact_labels(tree):
        raise RuntimeError("Reduced motion must not require the lens gesture")
    finished_frame(output, "first-run-reduced-motion")
    tap_enter()
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    ui.theme(True)
    ui.set_font_scale("2.0")
    for scale in scales:
        ui.shell("settings", "put", "global", scale, "1")
    cold()
    launcher()
    reveal_by_button()
    finished_frame(output, "first-run-dark-font200")
    tap_enter()
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    ui.theme(False)
    ui.set_font_scale("1.0")
    sample = "Shared note before the first launcher visit"
    ui.shell("am", "start", "-W", "-a", "android.intent.action.SEND", "-t", "text/plain",
             "--es", "android.intent.extra.TEXT", sample, "-n", ui.ACTIVITY)
    ui.wait_labels(sample)
    # Do not force-stop here: tap AOSP Launcher while the original share task is alive.
    tap_launcher_icon()
    wait_exact(LIFT_LABEL, SKIP_LABEL)
    ui.tap_label(SKIP_LABEL)
    wait_exact(LANGUAGE_LABEL)
    ui.tap_label("略過")
    wait_exact("收好筆記與檔案")
    ui.tap_label("略過")
    wait_exact("收件匣", "收藏集", "設定")
    ui.wait_labels(sample)
    finished_frame(output, "retained-share-after-setup")
    tap_launcher_icon()
    wait_exact("收件匣", "收藏集", "設定")
    ui.wait_labels(sample)
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    cold()
    install_brand_color_fixture()
    launcher()
    reveal_by_button()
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
        "verified": ["short lift returns to parked view; full lift ends at explicit Enter",
                     "tap Enter transitions to language selection",
                     "next cold launch enters inbox",
                     "capture intent opens capture sheet", "zero animation scale enters inbox",
                     "zero animation scale first-run artwork continues to language",
                     "dark 200 percent first-run artwork continues to language",
                     "share before first launcher visit keeps the capture and first use runs only once",
                     "stock wallpaper and brand-colored launch render differently"],
        "visual_evidence": "Verified stills and routes; recorded motion is supplied separately.",
    }, indent=2) + "\n")

    print("Functional launch, including actual saved capture and palette comparison, passed.", flush=True)
    # Fresh recording scene only after the functional proof is safely on disk.
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    cold()
    record_observed_motion(output, "first-run", launcher, see_first_run_and_language, seconds=24)
    ui.tap_label("略過")
    wait_exact("收好筆記與檔案")
    ui.tap_label("略過")
    wait_exact("收件匣", "收藏集", "設定")
    cold()
    record_observed_motion(output, "return-launch", launcher,
                     lambda: wait_exact("收件匣", "收藏集", "設定"))


def write_failure_evidence(output):
    probes = {
        "failure-screen.png": ("exec-out", "screencap", "-p"),
        "failure-crashes.txt": ("logcat", "-d", "-b", "crash", "-t", "150"),
        "failure-activity.txt": ("shell", "dumpsys", "activity", "activities"),
        "failure-focus.txt": ("shell", "dumpsys", "window", "windows"),
    }
    for name, command in probes.items():
        try:
            (output / name).write_bytes(ui.adb(*command, binary=True, timeout=7))
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as failure:
            (output / (name + ".err")).write_text(str(failure) + "\n")


if __name__ == "__main__":
    try:
        main()
    except Exception:
        if len(sys.argv) == 3 and Path(sys.argv[2]).is_dir():
            write_failure_evidence(Path(sys.argv[2]))
        raise
