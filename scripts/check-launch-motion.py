#!/usr/bin/env python3
"""Record the real launcher handoff and verify the capture entry remains direct."""
import importlib.util
import json
import re
import shlex
import struct
from pathlib import Path
import subprocess
import sys
import time
from xml.etree import ElementTree as ET
import zlib

SPEC = importlib.util.spec_from_file_location(
    "emulator_review", Path(__file__).with_name("capture-emulator-screenshots.py"))
ui = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(ui)


def exact_labels(tree, package=ui.PACKAGE):
    return {node.get(key, "") for node in ui.find_nodes(tree, package)
            for key in ("text", "content-desc")}


def wait_exact(*labels):
    def ready():
        ui.adb("shell", "rm", "-f", ui.REMOTE_XML, timeout=5)
        ui.adb("shell", "uiautomator", "dump", ui.REMOTE_XML, timeout=10)
        tree = ET.fromstring(ui.adb("shell", "cat", ui.REMOTE_XML, timeout=5))
        if ui.close_system_anr(tree):
            return None
        return tree if set(labels) <= exact_labels(tree) and ui.where_is_app() else None
    return ui.poll(f"exact visible labels {labels!r}", ready, seconds=48)


def launcher():
    print("Dispatching explicit MAIN/CATEGORY_LAUNCHER", flush=True)
    started = ui.adb("shell", "am", "start", "-W", "-a", "android.intent.action.MAIN",
                     "-c", "android.intent.category.LAUNCHER", "-n", ui.ACTIVITY, timeout=30)
    print(started, flush=True)
    ui.poll("Enfold resumed after explicit launcher intent", ui.where_is_app, seconds=18)


def tap_launcher_icon():
    ui.go_home()
    ui.swipe_fraction(0.48, 0.89, 0.48, 0.28)
    ui.tap_label("Enfold", package=ui.LAUNCHER, seconds=15)
    print("Tapped the actual launcher icon", flush=True)
    ui.poll("Enfold resumed after launcher icon tap", ui.where_is_app, seconds=18)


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


def raw_frame_dimensions(raw):
    # AOSP screencap writes uint32 width, height, pixel format, and data space,
    # followed by tightly packed rows. RGB888, RGBX8888 and RGBA8888 start RGB.
    if len(raw) < 16:
        raise RuntimeError("Missing AOSP screencap header")
    width, height, pixel_format, _ = struct.unpack_from("<IIII", raw)
    bpp = {1: 4, 2: 4, 3: 3}.get(pixel_format)
    if not bpp or width < 240 or height < 360 or len(raw) != 16 + width * height * bpp:
        raise RuntimeError(f"Unexpected AOSP frame geometry: {width}×{height}, format {pixel_format}")
    return width, height, bpp


def sample_colors(raw, x_range, y_range):
    width, height, bpp = raw_frame_dimensions(raw)
    sample = bytearray()
    for row in range(18):
        y = int(height * (y_range[0] + (y_range[1] - y_range[0]) * (row + 0.5) / 18))
        for column in range(48):
            x = int(width * (x_range[0] + (x_range[1] - x_range[0]) * (column + 0.5) / 48))
            start = 16 + (y * width + x) * bpp
            sample.extend(raw[start:start + 3])
    return sample


def mean_rgb_change(first, second):
    if len(first) != 48 * 18 * 3 or len(second) != len(first):
        raise RuntimeError("Could not compare sampled AOSP frames")
    return sum(abs(left - right) for left, right in zip(first, second)) / len(first)


def capture_palette(output, name):
    png = ui.adb("exec-out", "screencap", "-p", binary=True)
    (output / f"{name}.png").write_bytes(png)
    return sample_colors(ui.adb("exec-out", "screencap", binary=True), (0.10, 0.90), (0.80, 0.95))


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


ENTER_LABEL = "開始"
INTRO_PHRASE = "留存重要資訊。"
LANGUAGE_LABEL = "選擇語言"


def find_start_button(tree, material, require_focus=False):
    tag = f"enfold-launch-start-{material}"
    return next((node for node in ui.find_nodes(tree, ui.PACKAGE)
                 if node.get("resource-id", "").endswith(tag)
                 and node.get("clickable") == "true"
                 and (not require_focus or node.get("focused") == "true")), None)


def assert_start_material(material, require_focus=False, include_target=False):
    node = ui.poll(f"{material} start capsule (keyboard focus: {require_focus})",
                   lambda: find_start_button(ui.snapshot(), material, require_focus), seconds=20)
    bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    if not bounds:
        raise RuntimeError(f"Missing Start button bounds: {node.attrib!r}")
    left, top, right, bottom = map(int, bounds.groups())
    # The review provisions 280 dpi; this asserts real target dimensions, not
    # the text glyph bounds. Leave one px of rounding for density conversion.
    if right - left < 310 or bottom - top < 111 or not (0 <= left < right <= 720 and 0 <= top < bottom <= 1600):
        raise RuntimeError(f"Start button is undersized or clipped: {bounds.group()}")
    dimensions = [right - left, bottom - top]
    if include_target:
        return dimensions, ((left + right) // 2, (top + bottom) // 2)
    return dimensions


def sample_start():
    return sample_colors(ui.adb("exec-out", "screencap", binary=True), (0.27, 0.73), (0.877, 0.945))


def tap_enter():
    ui.tap_label(ENTER_LABEL)
    wait_exact(LANGUAGE_LABEL)


def see_first_run_and_language():
    wait_exact(ENTER_LABEL)
    # Preserve the complete natural-speed rise, phrases and settle on video.
    time.sleep(3.3)
    tap_enter()


def preserve_raw_png(raw, target):
    width, height, bpp = raw_frame_dimensions(raw)
    pixels = bytearray(raw[16:])
    if bpp == 4:
        pixels[3::4] = b"\xff" * (width * height)
    stride = width * bpp
    rows = b"".join(b"\0" + pixels[y:y + stride] for y in range(0, len(pixels), stride))

    def chunk(kind, data):
        return (struct.pack(">I", len(data)) + kind + data
                + struct.pack(">I", zlib.crc32(kind + data)))

    color_type = 6 if bpp == 4 else 2
    header = struct.pack(">IIBBBBB", width, height, 8, color_type, 0, 0, 0)
    target.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
                       + chunk(b"IDAT", zlib.compress(rows, level=3)) + chunk(b"IEND", b""))


def paper_appearance(raw):
    # Excludes the wordmark and center seal: this area changes as paper rises.
    return sample_colors(raw, (0.18, 0.82), (0.18, 0.40))


def horizon_appearance(raw):
    return sample_colors(raw, (0.10, 0.90), (0.80, 0.95))


def tap_during_illustration(output, settled_paper, settled_horizon, start_target):
    # UI Automator waits for accessibility idle and can miss a rendered phase
    # entirely. Start from the resumed app and sample the guest display first.
    previous = None
    largest = 0.0

    def observe_paper():
        nonlocal previous, largest
        raw = ui.adb("exec-out", "screencap", binary=True, timeout=5)
        horizon = horizon_appearance(raw)
        if mean_rgb_change(settled_horizon, horizon) > 32.0:
            previous = None
            return None  # No app horizon yet: ignore Launcher3 and platform splash.
        current = paper_appearance(raw)
        if previous is None:
            previous = current
            return None
        movement = mean_rgb_change(previous, current)
        previous = current
        largest = max(largest, movement)
        distance_from_rest = mean_rgb_change(settled_paper, current)
        if movement >= 0.14 and distance_from_rest >= 0.35:
            return raw, movement, distance_from_rest
        return None

    try:
        raw, movement, distance_from_rest = ui.poll(
            "visibly moving paper before the settled frame", observe_paper, seconds=31
        )
    except RuntimeError as failure:
        raise RuntimeError(f"No visible unsettled paper motion; largest frame delta {largest:.3f}") from failure
    # The unchanged capsule center was already verified by resource id and
    # clickable bounds on this device. Tap it before waiting for accessibility.
    ui.shell("input", "tap", *map(str, start_target))
    preserve_raw_png(raw, output / "first-run-active-illustration.png")
    print(f"Early Start tap: paper delta {movement:.3f}; from settled {distance_from_rest:.3f}", flush=True)
    wait_exact(LANGUAGE_LABEL)
    return movement, distance_from_rest


def main():
    apk, output = Path(sys.argv[1]), Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    ui.ensure_boot_ready(require_home=False)
    # Preserve the Pixel phone's dp layout but draw fewer host/guest pixels.
    ui.shell("wm", "size", "720x1600")
    ui.shell("wm", "density", "280")
    ui.adb("install", str(apk.resolve()), timeout=180)
    ui.zh_tw()
    ui.theme(False)
    ui.set_font_scale("1.0")
    ui.ensure_boot_ready(require_home=False)
    (output / "emulator-display.txt").write_text(
        ui.shell("wm", "size") + "\n" + ui.shell("wm", "density") + "\n"
    )
    scales = ("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
    for scale in scales:
        ui.shell("settings", "put", "global", scale, "1")
    cold()
    launcher()
    wait_exact(ENTER_LABEL)
    time.sleep(3.3)
    light_start_size, light_start_target = assert_start_material("glass", include_target=True)
    wallpaper_palette = capture_palette(output, "first-run-system-colors")
    settled_paper = paper_appearance(ui.adb("exec-out", "screencap", binary=True))
    cta_glass = sample_start()
    ui.shell("dumpsys", "battery", "unplug")
    try:
        ui.poll("simulated battery undocked", lambda: "mIsPowered=false" in ui.shell("dumpsys", "power"))
        ui.shell("cmd", "power", "set-mode", "1")
        assert_start_material("flat")
        finished_frame(output, "first-run-start-power-saver")
        glass_delta = mean_rgb_change(cta_glass, sample_start())
        if glass_delta < 1.0:
            raise RuntimeError(f"Glass and solid CTA are visually indistinguishable: delta {glass_delta:.3f}")
    finally:
        ui.shell("cmd", "power", "set-mode", "0")
        ui.shell("dumpsys", "battery", "reset")
    assert_start_material("glass")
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
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    ui.shell("settings", "put", "global", "animator_duration_scale", "5")
    cold()
    launcher()
    paper_movement, paper_from_rest = tap_during_illustration(
        output, settled_paper, wallpaper_palette, light_start_target
    )
    for scale in scales:
        ui.shell("settings", "put", "global", scale, "0")
    cold()
    launcher()
    wait_exact(LANGUAGE_LABEL)
    ui.tap_label("略過")
    wait_exact("收好筆記與檔案")
    ui.tap_label("略過")
    wait_exact("收件匣", "收藏集", "設定")
    cold()
    launcher()
    wait_exact("收件匣", "收藏集", "設定")
    ui.shell("pm", "clear", ui.PACKAGE)
    ui.zh_tw()
    cold()
    launcher()
    tree = wait_exact(ENTER_LABEL)
    if INTRO_PHRASE in exact_labels(tree):
        raise RuntimeError("Reduced motion must present the static opening")
    assert_start_material("flat")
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
    wait_exact(ENTER_LABEL)
    time.sleep(3.3)
    dark_start_size = assert_start_material("glass")
    finished_frame(output, "first-run-dark-font200")
    ui.shell("input", "keyevent", "KEYCODE_TAB")
    assert_start_material("glass", require_focus=True)
    finished_frame(output, "first-run-dark-font200-keyboard-focus")
    ui.shell("input", "keyevent", "KEYCODE_ENTER")
    wait_exact(LANGUAGE_LABEL)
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
    wait_exact(ENTER_LABEL)
    ui.shell("input", "keyevent", "KEYCODE_BACK")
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
    wait_exact(ENTER_LABEL)
    time.sleep(3.3)
    brand_palette = capture_palette(output, "first-run-brand-colors")
    palette_delta = mean_rgb_change(wallpaper_palette, brand_palette)
    if palette_delta < 1.0:
        raise RuntimeError(f"The stock AOSP wallpaper and brand launch render match: delta {palette_delta:.3f}")
    (output / "launch-review.json").write_text(json.dumps({
        "api": 35,
        "locale": "zh-TW",
        "settledHorizonMeanRgbAbsoluteDifference": round(palette_delta, 3),
        "movingPaperMeanRgbAbsoluteDifferenceBeforeEarlyTap": round(paper_movement, 3),
        "paperMeanRgbAbsoluteDifferenceFromSettledAtEarlyTap": round(paper_from_rest, 3),
        "startCapsulePixelsLight": light_start_size,
        "startCapsulePixelsDarkFont200": dark_start_size,
        "startGlassVsPowerSaverMeanRgbAbsoluteDifference": round(glass_delta, 3),
        "verified": ["single CTA opens language while the illustration is active",
                     "single CTA opens language after the illustration settles",
                     "next cold launch enters inbox",
                     "capture intent opens capture sheet", "zero animation scale enters inbox",
                     "zero animation scale first-run artwork continues to language",
                     "dark 200 percent Start gains keyboard focus and Enter opens language",
                     "light Start uses dock glass, falls back in battery saver, and recovers",
                     "zero animation scale uses the same solid fallback",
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
