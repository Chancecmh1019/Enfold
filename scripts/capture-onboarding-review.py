#!/usr/bin/env python3
"""Exercise first run on disposable AOSP emulators and retain screenshots."""

import argparse
import importlib.util
import json
from pathlib import Path
import re
import traceback

spec = importlib.util.spec_from_file_location(
    "emulator_review", Path(__file__).with_name("capture-emulator-screenshots.py"))
ui = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ui)

NEXT = "下一步"
SKIP = "略過"
MIC = "允許使用麥克風"
PERMISSIONS = "權限與存取"


def require_isolated_device():
    devices = [line.split() for line in ui.adb("devices").splitlines()[1:] if line.strip()]
    if (len(devices) != 1 or len(devices[0]) != 2 or devices[0][1] != "device"
            or not re.fullmatch(r"emulator-\d+", devices[0][0])
            or ui.shell("getprop", "ro.kernel.qemu") != "1"):
        raise RuntimeError("An isolated emulator is required; no app data was changed.")


def prepare_android():
    # Onboarding uses am start -n. HOME has no role in this test, unlike
    # the launcher, widget and shortcut reviews.
    ui.ensure_boot_ready(require_home=False)
    if ui.shell("pm", "list", "packages", "-3"):
        raise RuntimeError("The emulator is not empty; no app data was changed.")


def set_up_device(apk, orientation):
    ui.adb("install", apk, timeout=180)
    ui.shell("settings", "put", "system", "accelerometer_rotation", "0")
    ui.set_orientation(orientation)


def capture_failure(output, *, include_ui):
    """Retain bounded diagnostics without hiding the original test failure."""
    errors = []

    def save(name, read):
        try:
            contents = read()
            path = output / name
            if isinstance(contents, bytes):
                path.write_bytes(contents)
            else:
                path.write_text(contents + "\n", encoding="utf-8")
        except Exception as failure:
            errors.append(f"{name}: {failure}")

    save("failure.txt", traceback.format_exc)
    save("boot-state.txt", lambda: "\n".join(
        f"{name}: {ui.adb('shell', 'getprop', name, timeout=6)}"
        for name in ("sys.boot_completed", "init.svc.bootanim", "ro.build.version.sdk")))
    if include_ui:
        save("failed-state.png", lambda: ui.adb("exec-out", "screencap", "-p", binary=True, timeout=8))
        save("failed-activities.txt", lambda: ui.adb("shell", "dumpsys", "activity", "activities", timeout=8))

        def accessibility():
            remote = "/sdcard/enfold-onboarding-failure.xml"
            ui.adb("shell", "rm", "-f", remote, timeout=5)
            ui.adb("shell", "uiautomator", "dump", remote, timeout=12)
            return ui.adb("shell", "cat", remote, timeout=6)

        save("failed-ui.xml", accessibility)
    for error in errors:
        print(f"Could not retain failure diagnostic: {error}", flush=True)


def grant_microphone():
    ui.tap_reachable(MIC)
    def grant():
        for node in ui.snapshot().iter("node"):
            if node.get("resource-id", "").endswith(":id/permission_allow_foreground_only_button"):
                return ui.click_node(node)
        return False
    ui.poll("Android microphone permission dialog", grant, seconds=25)
    ui.wait_labels(PERMISSIONS, NEXT)


def visit(apk, output, device):
    include_ui = False
    isolated = False
    try:
        require_isolated_device()
        isolated = True
        prepare_android()
        include_ui = True
        visit_stages(apk, output, device)
    except Exception:
        if isolated:
            capture_failure(output, include_ui=include_ui)
        else:
            (output / "failure.txt").write_text(traceback.format_exc(), encoding="utf-8")
        raise


def visit_stages(apk, output, device):
    width, orientation = ((0, 600), "port") if device == "phone" else ((840, 5000), "land")
    set_up_device(apk, orientation)
    captures = []
    for dark, scale, grant in [(False, "1.0", True), (True, "1.0", False), (True, "2.0", False)]:
        ui.theme(dark)
        ui.set_font_scale(scale)
        ui.shell("pm", "clear", ui.PACKAGE)
        ui.zh_tw()
        ui.start_app()
        prefix = f"{device}-{'dark' if dark else 'light'}-font{scale.replace('.', '')}0"

        def save(name, *labels):
            captures.append(ui.capture(output, f"{prefix}-{name}", width, orientation, *labels))
            (output / "onboarding-review.json").write_text(
                json.dumps(captures, ensure_ascii=False, indent=2) + "\n", encoding="utf-8",
            )

        save("language", "選擇語言", NEXT)
        ui.tap_label(NEXT)
        save("welcome", "收好筆記與檔案", NEXT)
        ui.tap_label(NEXT)
        save("capture", "擷取與收納", NEXT)
        ui.tap_label(NEXT)
        save("permissions", PERMISSIONS, SKIP)
        if ui.has_labels(ui.snapshot(), NEXT):
            raise RuntimeError("Next is shown before the microphone choice.")
        if grant:
            grant_microphone()
            save("permissions-granted", PERMISSIONS, "已允許使用麥克風。", NEXT)
            if ui.has_labels(ui.snapshot(), SKIP):
                raise RuntimeError("Skip is still shown after the microphone was granted.")
            ui.tap_label(NEXT)
        else:
            ui.tap_label(SKIP)
        save("appearance", "外觀", NEXT)
        ui.tap_label(NEXT)
        save("models", "智慧模型", NEXT)
        ui.tap_label(NEXT)
        save("restore", "從備份還原", "匯入備份", NEXT)
        if grant:
            ui.tap_reachable("匯入備份")
            ui.poll("Android document picker", lambda: not ui.where_is_app(), seconds=25)
            ui.shell("input", "keyevent", "KEYCODE_BACK")
            ui.wait_labels("從備份還原", NEXT)
        ui.tap_label(NEXT)
        save("ready", "收件匣準備好了", "進入收件匣")
        ui.tap_label("返回")
        ui.wait_labels("從備份還原", NEXT)
        ui.tap_label(NEXT)
        ui.tap_label("進入收件匣")
        ui.wait_labels("收件匣", "設定")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk")
    parser.add_argument("output", type=Path)
    parser.add_argument("device", choices=["phone", "tablet"])
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    visit(args.apk, args.output, args.device)
