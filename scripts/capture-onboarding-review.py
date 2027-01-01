#!/usr/bin/env python3
"""Exercise first run on disposable AOSP emulators and retain screenshots."""

import argparse
import importlib.util
import json
from pathlib import Path
import re

spec = importlib.util.spec_from_file_location(
    "emulator_review", Path(__file__).with_name("capture-emulator-screenshots.py"))
ui = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ui)

NEXT = "下一步"
SKIP = "略過"
MIC = "允許使用麥克風"
PERMISSIONS = "權限與存取"


def set_up_device(apk, orientation):
    devices = [line.split() for line in ui.adb("devices").splitlines()[1:] if line.strip()]
    if (len(devices) != 1 or len(devices[0]) != 2 or devices[0][1] != "device"
            or not re.fullmatch(r"emulator-\d+", devices[0][0])
            or ui.shell("getprop", "ro.kernel.qemu") != "1"):
        raise RuntimeError("An isolated emulator is required; no app data was changed.")
    ui.ensure_boot_ready()
    if ui.shell("pm", "list", "packages", "-3"):
        raise RuntimeError("The emulator is not empty; no app data was changed.")
    ui.adb("install", apk, timeout=180)
    ui.shell("settings", "put", "system", "accelerometer_rotation", "0")
    ui.set_orientation(orientation)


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
