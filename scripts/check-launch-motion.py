#!/usr/bin/env python3
"""Record the real launcher handoff and verify the capture entry remains direct."""
import importlib.util
import json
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
    with subprocess.Popen(
        ["adb", "shell", "screenrecord", "--size", "540x1200", "--bit-rate", "3000000",
         "--time-limit", "7", remote],
        stdout=subprocess.DEVNULL, stderr=subprocess.PIPE,
    ) as proc:
        time.sleep(0.75)
        try:
            trigger()
        finally:
            _, error = proc.communicate(timeout=15)
        if proc.returncode:
            raise RuntimeError(f"screenrecord {name}: {error.decode(errors='replace')}")
    ui.adb("pull", remote, str(output / f"{name}.mp4"))
    ui.shell("rm", "-f", remote)
    if (output / f"{name}.mp4").stat().st_size < 10_000:
        raise RuntimeError(f"Empty launch recording: {name}")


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
    (output / "launch-review.json").write_text(json.dumps({
        "api": 35,
        "locale": "zh-TW",
        "verified": ["first-run language selection", "next cold launch enters inbox",
                     "capture intent opens capture sheet", "zero animation scale enters inbox",
                     "zero animation scale first-run artwork continues to language",
                     "dark 200 percent first-run artwork continues to language",
                     "share before first launcher visit keeps the capture and first use runs only once"],
        "visual_evidence": "See attached real emulator recordings.",
    }, indent=2) + "\n")


if __name__ == "__main__":
    main()
