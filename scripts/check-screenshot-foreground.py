#!/usr/bin/env python3
"""Capture the Android Display settings through the real Enfold Quick Settings tile."""

import importlib.util
from io import BytesIO
import json
from pathlib import Path
import re
import sys
import time

from PIL import Image


spec = importlib.util.spec_from_file_location(
    "settings_review", Path(__file__).with_name("capture-settings-release.py"))
settings = importlib.util.module_from_spec(spec)
spec.loader.exec_module(settings)
ui = settings.ui
SYSTEM_UI = "com.android.systemui"
EXTERNAL = "com.android.settings"
TILE = f"{ui.PACKAGE}/.ScreenCaptureTile"


def screenshot():
    return ui.adb("exec-out", "screencap", "-p", binary=True)


def fixture_is_visible():
    return ui.resumed(EXTERNAL) and not ui.resumed(ui.PACKAGE) and bool(
        ui.matching(ui.snapshot(), ("Display",), EXTERNAL))


def system_controls(tree, labels):
    expected = {label.casefold() for label in labels}
    return [node for node in ui.find_nodes(tree, None)
            if node.get("package") in (SYSTEM_UI, "android")
            and any(value.strip().casefold() in expected for value in ui.labels_of(node))]


def launch_tile():
    ui.shell("cmd", "statusbar", "expand-settings")
    def candidates():
        return ui.matching(ui.snapshot(), ("Enfold screen capture",), SYSTEM_UI, exact=False)

    for _ in range(4):
        try:
            matches = ui.poll("visible Enfold screenshot tile", candidates, seconds=7)
        except RuntimeError:
            ui.swipe_fraction(.82, .47, .22, .47)
            continue
        if any(ui.click_node(node) for node in matches):
            break
    else:
        raise RuntimeError("Could not tap the Enfold Quick Settings tile.")

    def consent_action():
        tree = ui.snapshot()
        titles = [value.casefold() for node in ui.find_nodes(tree, None)
                  if node.get("package") in (SYSTEM_UI, "android") for value in ui.labels_of(node)]
        if any("enfold" in title and ("record" in title or "sharing" in title) for title in titles):
            return system_controls(tree, ("Start", "Start now", "Start recording", "Share screen"))
        return []

    buttons = ui.poll("Android screen capture consent", consent_action, seconds=40)
    if not any(ui.click_node(node) for node in buttons):
        raise RuntimeError("Could not grant Android consent on the disposable device.")


def captured_frame():
    names = ui.shell("run-as", ui.PACKAGE, "ls", "cache/screen-preview").splitlines()
    frames = [name for name in names if re.fullmatch(r"[0-9a-f-]{36}\.png", name)]
    if len(frames) != 1:
        raise RuntimeError(f"Expected one temporary PNG from the reviewed request, got {len(frames)}.")
    return ui.adb("exec-out", "run-as", ui.PACKAGE, "cat", f"cache/screen-preview/{frames[0]}", binary=True)


def compare_content(external, enfold, captured):
    def pixels(data):
        with Image.open(BytesIO(data)) as image:
            # Compare the app content, excluding status/navigation bars and projection indicator.
            w, h = image.size
            return list(image.convert("RGB").crop((0, int(h * .09), w, int(h * .90)))
                        .resize((150, 320), Image.Resampling.BILINEAR).getdata())

    def distance(first, second):
        return sum(abs(a - b) for a, b in zip(first, second)) / 3

    expected, wrong, actual = map(pixels, (external, enfold, captured))
    discriminating = [i for i, (a, b) in enumerate(zip(expected, wrong)) if distance(a, b) >= 24]
    error = sum(distance(a, b) for a, b in zip(expected, actual)) / len(expected)
    agreeing = sum(distance(expected[i], actual[i]) + 8 < distance(wrong[i], actual[i])
                   for i in discriminating)
    fraction = agreeing / len(discriminating) if discriminating else 0
    evidence = {"display_body_mean_channel_error": round(error, 3),
                "discriminating_sample_pixels": len(discriminating),
                "display_wins_fraction": round(fraction, 3)}
    if error > 10 or len(discriminating) < 200 or fraction < .8:
        raise AssertionError(f"The projected frame did not match the external app: {evidence}")
    return evidence


def test_case(name, closed, enfold, output):
    if closed:
        ui.shell("am", "force-stop", ui.PACKAGE)
    ui.shell("am", "start", "-W", "-a", "android.settings.DISPLAY_SETTINGS")
    ui.poll("Android Display Settings", fixture_is_visible, seconds=55)
    time.sleep(.7)
    expected = screenshot()
    (output / f"{name}-display.png").write_bytes(expected)
    ui.shell("cmd", "statusbar", "add-tile", TILE)
    try:
        launch_tile()
        ui.wait_labels("Screenshot preview", "Save capture")
        actual = captured_frame()
        (output / f"{name}-projected.png").write_bytes(actual)
        evidence = compare_content(expected, enfold, actual)
        if closed:
            ui.tap_label("Save capture")
        else:
            ui.shell("input", "keyevent", "KEYCODE_BACK")
        ui.poll("return to the same Android Display Settings after review", fixture_is_visible, seconds=55)
        def temporary_frame_removed():
            remaining = ui.shell("run-as", ui.PACKAGE, "ls", "cache/screen-preview")
            return not any(re.fullmatch(r"[0-9a-f-]{36}\.png", entry) for entry in remaining.splitlines())

        ui.poll("temporary frame removal after closing review", temporary_frame_removed, seconds=15)
        return dict(evidence, reopened_external_app=True, after="save" if closed else "system_back")
    finally:
        ui.shell("cmd", "statusbar", "remove-tile", TILE)


def main():
    if len(sys.argv) != 3:
        raise SystemExit("Usage: check-screenshot-foreground.py DEBUG_APK OUTPUT_DIRECTORY")
    apk = Path(sys.argv[1]).resolve(strict=True)
    output = Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    settings.device_guard()
    try:
        ui.adb("install", str(apk), timeout=180)
        ui.theme(False)
        ui.set_font_scale("1.0")
        ui.start_app()
        ui.poll("Enfold launcher activity rendered",
                lambda: ui.snapshot().find(".//node[@package='com.enfold.studio']") is not None)
        time.sleep(.7)
        enfold = screenshot()
        (output / "enfold-comparison.png").write_bytes(enfold)
        outcomes = {}
        for name, closed in (("enfold-warm", False), ("enfold-closed", True)):
            print(f"Starting {name} real Quick Settings capture.", flush=True)
            outcomes[name] = test_case(name, closed, enfold, output)
            print(f"{name}: {outcomes[name]}", flush=True)
            (output / "foreground-capture.json").write_text(
                json.dumps(outcomes, indent=2) + "\n", encoding="utf-8")
    except Exception:
        (output / "failed-state.png").write_bytes(screenshot())
        (output / "focused-windows.txt").write_text(
            ui.shell("dumpsys", "activity", "activities") + "\n", encoding="utf-8")
        try:
            ui.ET.ElementTree(ui.raw_snapshot()).write(output / "failed-ui.xml", encoding="utf-8")
        except Exception as diagnostic_error:
            print(f"Could not collect failure accessibility nodes: {diagnostic_error}", flush=True)
        raise


if __name__ == "__main__":
    main()
