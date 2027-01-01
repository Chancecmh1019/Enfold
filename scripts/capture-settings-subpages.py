#!/usr/bin/env python3
"""Review only the redesigned Settings subpages on a disposable AOSP phone."""
import importlib.util
import json
from pathlib import Path
import re
import sys
import time

spec = importlib.util.spec_from_file_location(
    "release_screens", Path(__file__).with_name("capture-settings-release.py")
)
screens = importlib.util.module_from_spec(spec)
spec.loader.exec_module(screens)
ui = screens.ui

ROUTES = (
    ("backup", "備份與匯出", "收藏備份"),
    ("storage", "儲存空間", "收藏庫用量"),
    ("trash", "垃圾桶", "垃圾桶是空的。"),
    ("rules", "審閱收藏集規則", "預覽符合條件的項目"),
    ("desktop", "桌面 MCP", "請先建立收藏集並加入項目。"),
    ("recognition", "擷取與辨識", "自動辨識新圖片"),
    ("shortcuts", "小工具與捷徑", "只提供擷取捷徑，不會顯示收藏庫內容。"),
    ("appearance", "外觀", "主題"),
    ("permissions", "隱私與權限", "Enfold 螢幕擷取"),
    ("models", "智慧模型", "預設模型"),
)


def dismiss_intro():
    tree = ui.snapshot()
    # Intro copy mentions all three destinations; only exact accessibility
    # labels can prove that the actual navigation control is present.
    shown = screens.labels(tree)
    if {"收件匣", "收藏集", "設定"}.issubset(shown):
        return True
    if "略過" in shown:
        for node in ui.matching(tree, ("略過",), ui.PACKAGE):
            if ui.click_node(node):
                break
    elif "進入收件匣" in shown:
        ui.tap_label("進入收件匣")
    elif "下一步" in shown:
        ui.tap_label("下一步")
    return False


def at_index():
    tree = ui.snapshot()
    text = screens.labels(tree)
    return tree if "設定" in text and "返回" not in text and ui.where_is_app() else None


def open_route(title, height):
    """Scroll a target clear of pinned chrome before sending the real tap."""
    for attempt in range(16):
        tree = ui.snapshot()
        for node in ui.matching(tree, (title,), ui.PACKAGE):
            bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
            if not bounds:
                continue
            _, top, _, bottom = map(int, bounds.groups())
            if 0.11 * height <= (top + bottom) / 2 <= 0.81 * height and ui.click_node(node):
                return
        if attempt < 8:
            ui.swipe_fraction(0.52, 0.73, 0.52, 0.32)
        else:
            ui.swipe_fraction(0.52, 0.32, 0.52, 0.73)
        time.sleep(0.35)
    raise RuntimeError(f"No unobstructed Settings target for {title!r}.")


def review(apk, output):
    screens.device_guard()
    ui.adb("install", str(apk), timeout=180)
    ui.zh_tw()
    ui.set_orientation("port")
    width = ui.width_dp(ui.config())
    if width is None or not 320 <= width < 600:
        raise RuntimeError(f"Expected a compact-width phone emulator, got {width} dp.")
    _, screen_height = ui.png_dimensions(ui.adb("exec-out", "screencap", "-p", binary=True))
    report = {"build": "unsigned offline release, signed with a disposable key for the AVD",
              "locale": "zh-TW", "api": 35, "deviceWidthDp": width, "screenshots": []}
    for dark, scale in ((False, 1.0), (True, 1.0), (False, 2.0), (True, 2.0)):
        ui.shell("am", "force-stop", ui.PACKAGE)
        ui.theme(dark)
        ui.set_font_scale(str(scale))
        ui.start_app()
        ui.poll("app started past optional intro", dismiss_intro, seconds=90)
        ui.tap_label("設定")
        ui.wait_labels("設定", "備份與匯出")
        prefix = f"{'dark' if dark else 'light'}-{int(scale * 100)}"
        for index, (key, title, marker) in enumerate(ROUTES):
            open_route(title, screen_height)
            screens.page(title)
            ui.tap_reachable(marker, tap=False)
            report["screenshots"].append(screens.capture(output, f"{prefix}-{key}.png", title, dark, scale))
            (output / "settings-subpages.json").write_text(
                json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8",
            )
            if index % 2:
                ui.tap_label("返回")
            else:
                ui.shell("input", "keyevent", "KEYCODE_BACK")
            ui.poll("return to Settings index", at_index, seconds=30)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: capture-settings-subpages.py EMULATOR_APK OUTPUT_DIRECTORY")
    output = Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    try:
        review(Path(sys.argv[1]), output)
    except Exception as error:
        (output / "failure.txt").write_text(f"{error!r}\n", encoding="utf-8")
        try:
            (output / "failure-screen.png").write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))
            (output / "failure-labels.txt").write_text(
                "\n".join(sorted(screens.labels(ui.raw_snapshot()))) + "\n", encoding="utf-8"
            )
        except Exception as capture_error:
            print(f"Failed to record emulator evidence: {capture_error!r}", flush=True)
        raise
