#!/usr/bin/env python3
"""Exercise real adaptive navigation on a Pixel C and live-resized AOSP viewports."""
import importlib.util
import json
from pathlib import Path
import re
import sys

spec = importlib.util.spec_from_file_location("ui", Path(__file__).with_name("capture-emulator-screenshots.py"))
ui = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ui)

NOTE = "Adaptive Field Notes"
BODY = "Source text stays across window changes."
DESTINATIONS = {"收件匣", "收藏集", "設定"}

def labels(tree):
    return {v for n in ui.find_nodes(tree, ui.PACKAGE) for v in ui.labels_of(n) if v}

def dismiss_intro():
    tree = ui.snapshot()
    shown = labels(tree)
    if DESTINATIONS <= shown:
        return True
    for text in ("略過", "下一步", "進入收件匣"):
        if text in shown:
            ui.tap_label(text)
            break
    return False

def wait_width(start, end):
    def ready():
        observed = ui.width_dp(ui.config())
        return observed if observed and start <= observed < end and ui.where_is_app() else None
    return ui.poll(f"app viewport width {start}..{end - 1} dp", ready, seconds=40)

def review(apk, out, check):
    device = ui.adb("get-serialno")
    if not re.fullmatch(r"emulator-\d+", device) or ui.shell("getprop", "ro.kernel.qemu") != "1":
        raise RuntimeError("Only a disposable AOSP emulator is allowed.")
    ui.ensure_boot_ready()
    if ui.shell("pm", "list", "packages", "-3"):
        raise RuntimeError("Refusing to change a non-disposable device.")
    ui.adb("install", apk, timeout=180)
    ui.set_orientation("land")
    ui.zh_tw()
    ui.start_app()
    ui.poll("main navigation after optional onboarding", dismiss_intro, seconds=90)

    metrics = {"sdk": ui.shell("getprop", "ro.build.version.sdk"), "device": "Pixel C AOSP emulator",
               "method": "native tablet and live AOSP display viewport override; not native ChromeOS",
               "check": check, "screenshots": []}

    def shot(name, *expected):
        tree = ui.wait_labels(*expected)
        config = ui.config()
        report = {"name": name, "qualifiers": config, "widthDp": ui.width_dp(config)}
        img = ui.adb("exec-out", "screencap", "-p", binary=True)
        report["pixels"] = ui.png_dimensions(img)
        report["uiLabels"] = sorted(labels(tree))
        (out / f"{name}.png").write_bytes(img)
        metrics["screenshots"].append(report)
        (out / "adaptive-review.json").write_text(json.dumps(metrics, ensure_ascii=False, indent=2) + "\n")
        return tree

    def resize(width_dp, height_dp, density):
        # This exercises configuration changes on the same running task, not a screenshot crop.
        scale = density / 160
        change = f"{round(width_dp * scale)}x{round(height_dp * scale)}"
        ui.shell("wm", "size", change)

    wait_width(840, 5000)
    # Seed the normal capture path through ACTION_SEND, without direct database writes.
    ui.shell("am", "start", "-W", "-n", ui.ACTIVITY, "-a", "android.intent.action.SEND",
             "-t", "text/plain", "--es", "android.intent.extra.TEXT", NOTE + "\\n" + BODY)
    ui.wait_labels(NOTE)
    shot("tablet-inbox", "收件匣", NOTE)
    ui.tap_label(NOTE, exact=False)
    tree = shot("tablet-list-detail", "收件匣", NOTE, "關閉")
    native = ui.shell("wm", "density")
    density = int(re.findall(r"\d+", native)[-1])
    try:
        resize(770, 660, density)
        wait_width(600, 840)
        shot("medium-retains-selection", NOTE, "關閉")
        resize(1040, 410, density)
        wait_width(840, 5000)
        short = shot("short-retains-selection", NOTE, "關閉")
        if check and not any("sheet" in str(n.get("resource-id", "")) for n in ui.find_nodes(short, ui.PACKAGE)):
            # Compose ModalBottomSheet is a distinct window; all remaining app labels are its controls.
            if "設定" in labels(short):
                raise RuntimeError("Short window is still using an inline two-pane view.")
        ui.shell("input", "keyevent", "KEYCODE_BACK")
        ui.wait_labels("收件匣", "設定")
        resize(1320, 880, density)
        wait_width(840, 5000)
        ui.tap_label("設定")
        shot("wide-settings-index", "設定", "備份與匯出", "隱私與權限")
        ui.tap_reachable("外觀")
        shot("wide-appearance", "外觀", "主題")
        ui.theme(True)
        ui.set_font_scale("2.0")
        shot("wide-appearance-dark-font200", "外觀", "主題")
        ui.tap_reachable("한국어", tap=False)
        shot("wide-appearance-controls-dark-font200", "外觀", "한국어")
        ui.tap_label("返回")
        ui.wait_labels("設定", "備份與匯出")
        # Keyboard events go to the running app, not to a screenshot offset.
        ui.shell("input", "keyevent", "KEYCODE_TAB")
        ui.shell("input", "keyevent", "KEYCODE_TAB")
        shot("wide-keyboard-focus-dark-font200", "設定")
    finally:
        ui.shell("wm", "size", "reset")

if __name__ == "__main__":
    apk = str(Path(sys.argv[1]).resolve(strict=True))
    out = Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    try:
        review(apk, out, "--check" in sys.argv[3:])
    except Exception as err:
        (out / "failure.txt").write_text(f"{err!r}\n")
        try:
            (out / "failure-screen.png").write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))
            (out / "failure-labels.txt").write_text("\n".join(sorted(labels(ui.raw_snapshot()))) + "\n")
        except Exception as extra:
            print(f"Failure snapshot unavailable: {extra!r}")
        raise
