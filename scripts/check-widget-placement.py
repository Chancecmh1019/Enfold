#!/usr/bin/env python3
"""Pin real launcher widgets and verify their visible controls on a disposable AVD."""
import importlib.util
import json
from pathlib import Path
import re
import sys

helper = Path(__file__).with_name("capture-emulator-screenshots.py")
spec = importlib.util.spec_from_file_location("enfold_widget_ui", helper)
ui = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ui)

SHORTCUTS = "小工具與捷徑"
COMPACT = "加入小型小工具"
WIDE = "加入中型小工具"
IDS = ("widget_new_text", "widget_new_photo", "widget_choose_photos", "widget_choose_files")


def save(output, name):
    (output / (name + ".png")).write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))
    (output / (name + ".json")).write_text(ui.shell("dumpsys", "appwidget") + "\n", encoding="utf-8")


def installed_views(tree, key):
    return [node for node in tree.iter("node") if node.get("resource-id", "").endswith(":id/" + key)]


def app_shortcuts():
    ui.start_app()

    def ready():
        tree = ui.snapshot()
        for node in ui.matching(tree, ("略過",), ui.PACKAGE):
            if ui.click_node(node):
                return None
        return tree if ui.has_labels(tree, COMPACT) or ui.has_labels(tree, "收件匣", "設定") else None

    tree = ui.poll("Enfold onboarding or bottom navigation", ready, 70)
    if not ui.has_labels(tree, COMPACT):
        ui.tap_label("設定")
        ui.tap_reachable(SHORTCUTS)
    ui.tap_reachable(COMPACT, tap=False)


def pin(output, launcher, label, evidence, predicate):
    ui.tap_reachable(label)
    button_text = {"add to home screen", "add automatically", "新增至主畫面"}
    button = ui.poll("launcher widget confirmation", lambda: next((
        n for n in ui.find_nodes(ui.raw_snapshot(), launcher)
        if n.get("enabled") == "true" and any(t.strip().casefold() in button_text for t in ui.labels_of(n))
    ), None), 45)
    shot, xml = output / (evidence + "-pin.png"), output / (evidence + "-pin.txt")
    shot.write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))
    xml.write_text("\n".join(f"{n.get('text', '')} {n.get('content-desc', '')}"
                             for n in ui.raw_snapshot().iter("node")), encoding="utf-8")
    if not ui.click_node(button):
        raise RuntimeError("Widget Add button did not have tappable bounds.")
    home(launcher)
    tree = ui.poll(f"placed {evidence} widget controls", lambda: current(predicate), 50)
    save(output, evidence + "-placed")
    return tree


def home(launcher):
    ui.shell("input", "keyevent", "KEYCODE_HOME")
    ui.poll("AOSP launcher home activity", lambda: ui.resumed(launcher), 45)


def current(predicate):
    tree = ui.raw_snapshot()
    return tree if predicate(tree) else None


def tap_widget(key, predicate):
    tree = ui.poll(f"launcher action {key}", lambda: current(predicate), 45)
    for node in installed_views(tree, key):
        if ui.click_node(node):
            return
    raise RuntimeError(f"Placed widget action {key} has no tappable bounds.")


def check(apk, output):
    devices = [line.split() for line in ui.adb("devices").splitlines()[1:] if line.strip()]
    if len(devices) != 1 or not re.fullmatch(r"emulator-\d+", devices[0][0]):
        raise RuntimeError("Widget review requires exactly one disposable emulator.")
    if ui.shell("getprop", "ro.kernel.qemu") != "1" or ui.shell("pm", "list", "packages", "-3"):
        raise RuntimeError("Widget review requires a clean emulator without any installed user apps.")
    ui.adb("install", "-r", str(apk), timeout=180)
    ui.zh_tw()
    ui.set_font_scale("1.0")
    ui.set_orientation("port")
    component = ui.shell("cmd", "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN",
                         "-c", "android.intent.category.HOME").splitlines()[-1]
    launcher, slash, _ = component.partition("/")
    if not slash or "launcher" not in launcher.lower():
        raise RuntimeError(f"No launcher with app-widget support was found: {component!r}")
    home(launcher)
    app_shortcuts()
    two = lambda tree: all(installed_views(tree, key) for key in IDS[:2]) and not any(
        installed_views(tree, key) for key in IDS[2:])
    pin(output, launcher, COMPACT, "compact", two)
    tap_widget(IDS[0], two)
    ui.wait_labels("新增筆記", "取消")
    save(output, "compact-text-route")
    ui.tap_label("取消")

    # A fresh settings visit allows the launcher to keep both widget instances.
    app_shortcuts()
    four = lambda tree: all(installed_views(tree, key) for key in IDS)
    pin(output, launcher, WIDE, "wide", four)

    tap_widget(IDS[2], four)
    ui.poll("Android Photo Picker", lambda: re.search(
        r"resumedactivity.*(?:PhotoPicker|photopicker)", ui.shell("dumpsys", "activity", "activities"), re.I), 45)
    save(output, "wide-photo-route")
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    home(launcher)

    tap_widget(IDS[3], four)
    ui.poll("Android document picker", lambda: re.search(
        r"resumedactivity.*(?:DocumentsActivity|documentsui)", ui.shell("dumpsys", "activity", "activities"), re.I), 45)
    save(output, "wide-file-route")
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    home(launcher)

    tap_widget(IDS[1], four)
    ui.poll("Android camera capture", lambda: re.search(
        r"resumedactivity.*(?:\.camera\w*/|CameraLauncher|CaptureActivity)",
        ui.shell("dumpsys", "activity", "activities"), re.I), 45)
    save(output, "camera-route")
    (output / "verification.json").write_text(json.dumps({
        "launcher": launcher,
        "verified": ["compact placement", "wide placement", "note composer", "camera capture", "photo picker", "document picker"],
        "not_run": ["OEM launcher", "drag-to-resize"],
    }, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    apk = Path(sys.argv[1]).resolve(strict=True)
    output = Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    try:
        check(apk, output)
    except Exception:
        save(output, "failure")
        (output / "failure-ui.txt").write_text(
            "\n".join(f"{n.get('package', '')} {n.get('resource-id', '')} {ui.labels_of(n)!r}"
                      for n in ui.raw_snapshot().iter("node")), encoding="utf-8")
        raise
