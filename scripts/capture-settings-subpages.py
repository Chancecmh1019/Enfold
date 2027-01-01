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


def rect(node):
    result = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    return tuple(map(int, result.groups())) if result else None


def dock_top(tree):
    nodes = ui.find_nodes(tree, ui.PACKAGE)
    anchors = [rect(node) for node in nodes if "enfold-chrome-" in node.get("resource-id", "")]
    if not any(anchors):
        anchors = [rect(node) for node in ui.matching(tree, ("設定",), ui.PACKAGE)]
    return max(b[1] for b in anchors if b is not None)


def reach_above_dock(label, *, tap=False):
    for _ in range(10):
        tree = ui.snapshot()
        top = dock_top(tree)
        nodes = ui.matching(tree, (label,), ui.PACKAGE, exact=False)
        for node in sorted(nodes, key=lambda n: n.get("clickable") != "true"):
            bounds = rect(node)
            if bounds and bounds[1] < bounds[3] < top and bounds[1] > 0:
                if not tap or ui.click_node(node):
                    return {"label": label, "rowBounds": bounds, "dockTop": top}
        ui.swipe_fraction(0.50, 0.70, 0.50, 0.31)
        time.sleep(0.4)
    raise RuntimeError(f"Settings action {label!r} could not scroll clear of the dock.")


def index_flows_beneath_dock(output, prefix):
    titles = {title for _, title, _ in ROUTES}
    for _ in range(14):
        tree = ui.snapshot()
        nodes = ui.find_nodes(tree, ui.PACKAGE)
        glass = [rect(node) for node in nodes if "enfold-chrome-glass" in node.get("resource-id", "")]
        dock = next((bounds for bounds in glass if bounds), None)
        if dock:
            # Include the left edge of the same pill rather than only the active Settings segment.
            left_tabs = ui.matching(tree, ("收件匣", "收藏集"), ui.PACKAGE)
            left = min([dock[0], *(bounds[0] for node in left_tabs if (bounds := rect(node)))])
            for node in nodes:
                matched = titles.intersection(ui.labels_of(node))
                bounds = rect(node)
                if matched and bounds and max(left, bounds[0]) < min(dock[2], bounds[2]) and (
                    max(dock[1], bounds[1]) < min(dock[3], bounds[3])
                ):
                    record = {"coveredLabel": sorted(matched)[0], "labelBounds": bounds,
                              "dockHitBounds": (left, *dock[1:])}
                    image = screens.screenshot_overlay(output, f"{prefix}-settings-index-under-glass.png", ("設定",))
                    return image, record
        ui.swipe_fraction(0.42, 0.65, 0.42, 0.56)
        time.sleep(0.4)
    raise RuntimeError("No Settings index label visibly intersects the glass dock while scrolling.")


def appearance_interactions(output, prefix, dark, scale):
    def switch_state(label):
        def find():
            tree = ui.snapshot()
            labeled = [rect(node) for node in ui.matching(tree, (label,), ui.PACKAGE)]
            for node in ui.find_nodes(tree, ui.PACKAGE):
                if node.get("checkable") != "true" and node.get("class") != "android.widget.Switch":
                    continue
                bounds = rect(node)
                if bounds and (label in ui.labels_of(node) or any(
                    b and bounds[1] <= (b[1] + b[3]) / 2 <= bounds[3] for b in labeled
                )):
                    return node
            return None
        return ui.poll(f"accessible switch {label!r}", find, seconds=20)

    initial = screens.labels(ui.wait_labels("外觀", "主題", "玻璃效果", "應用程式語言"))
    if initial.intersection({"日本語", "한국어", "淺色", "深色"}):
        raise RuntimeError("Appearance still offers unrequested alternatives inline.")
    results = {}
    if not dark and scale == 1.0:
        for setting in ("使用裝置色彩", "玻璃效果"):
            node = switch_state(setting)
            original = node.get("checked")
            if original not in ("true", "false") or not ui.click_node(node):
                raise RuntimeError(f"Cannot read or change {setting!r}.")
            ui.poll(f"{setting} toggle updates", lambda: switch_state(setting).get("checked") != original, seconds=20)
            if not ui.click_node(switch_state(setting)):
                raise RuntimeError(f"Cannot restore {setting!r}.")
            ui.poll(f"{setting} restored", lambda: switch_state(setting).get("checked") == original, seconds=20)
            results[setting] = "changed and restored via accessible switch"
    ui.tap_reachable("主題")
    shots = [screens.screenshot_overlay(output, f"{prefix}-theme-dialog.png", ("跟隨系統", "淺色", "深色"))]
    if not dark and scale == 1.0:
        ui.tap_reachable("深色")
        ui.wait_labels("外觀", "深色")
        ui.tap_reachable("主題")
        ui.tap_reachable("跟隨系統")
        ui.wait_labels("外觀", "跟隨系統")
        results["theme"] = "explicit Dark selected, then restored to system"
    else:
        ui.shell("input", "keyevent", "KEYCODE_BACK")
        screens.page("外觀")

    language_bounds = reach_above_dock("應用程式語言", tap=True)
    results[f"{prefix}-language-bounds"] = language_bounds
    shots.append(screens.screenshot_overlay(output, f"{prefix}-language-dialog.png", ("繁體中文", "日本語", "한국어")))
    if not dark and scale == 1.0:
        ui.tap_reachable("日本語")
        ui.wait_labels("外観", "アプリの言語")
        ui.tap_reachable("アプリの言語")
        ui.tap_reachable("繁體中文")
        screens.page("外觀")
        results["language"] = "selected Japanese and returned to Traditional Chinese in app"
    else:
        ui.shell("input", "keyevent", "KEYCODE_BACK")
        screens.page("外觀")
    return shots, results


def review(apk, output, compact_only=False):
    screens.device_guard()
    ui.adb("install", str(apk), timeout=180)
    ui.zh_tw()
    ui.set_orientation("port")
    width = ui.width_dp(ui.config())
    if width is None or not 320 <= width < 600:
        raise RuntimeError(f"Expected a compact-width phone emulator, got {width} dp.")
    _, screen_height = ui.png_dimensions(ui.adb("exec-out", "screencap", "-p", binary=True))
    report = {"build": "unsigned offline release, signed with a disposable key for the AVD",
              "locale": "zh-TW", "api": 35, "deviceWidthDp": width, "screenshots": [], "interactionChecks": {}}
    for dark, scale in ((False, 1.0), (True, 1.0), (False, 2.0), (True, 2.0)):
        ui.shell("am", "force-stop", ui.PACKAGE)
        ui.theme(dark)
        ui.set_font_scale(str(scale))
        ui.start_app()
        ui.poll("app started past optional intro", dismiss_intro, seconds=90)
        prefix = f"{'dark' if dark else 'light'}-{int(scale * 100)}"
        if compact_only and dark and scale == 2.0:
            ui.tap_label("收件匣")
            ui.tap_label("收藏集")
        ui.tap_label("設定")
        ui.wait_labels("設定", "備份與匯出")
        if compact_only and dark and scale == 2.0:
            shot, record = index_flows_beneath_dock(output, prefix)
            report["screenshots"].append(shot)
            report["interactionChecks"]["settings-index-under-dock"] = record
            report["interactionChecks"]["settings-index-last-row-cleared"] = reach_above_dock("智慧模型", tap=True)
            screens.page("智慧模型")
            ui.tap_label("返回")
            ui.poll("Settings index after last row", at_index, seconds=30)
            # Return to the top for the rest of the independent Settings route pass.
            for _ in range(4):
                ui.swipe_fraction(0.52, 0.28, 0.52, 0.72, duration=230)
        routes = tuple(row for row in ROUTES if row[0] in {"appearance", "permissions", "models"}) if compact_only else ROUTES
        for index, (key, title, marker) in enumerate(routes):
            open_route(title, screen_height)
            screens.page(title)
            ui.tap_reachable(marker, tap=False)
            report["screenshots"].append(screens.capture(output, f"{prefix}-{key}.png", title, dark, scale))
            if key == "appearance" and compact_only:
                additions, results = appearance_interactions(output, prefix, dark, scale)
                report["screenshots"].extend(additions)
                report["interactionChecks"].update(results)
            if key == "permissions" and compact_only and scale == 2.0:
                bounds = reach_above_dock("保護畫面內容")
                report["interactionChecks"][f"{prefix}-privacy-switch-bounds"] = bounds
                report["screenshots"].append(screens.capture(
                    output, f"{prefix}-permissions-scrolled-glass.png", title, dark, scale,
                ))
            if key == "models" and compact_only and dark:
                # Save the viewport with cards flowing behind the dock, then scroll the final
                # card's title into a safe, fully visible position. Do not request a model.
                bounds = reach_above_dock("ReAligned Qwen3.5-0.8B")
                report["interactionChecks"][f"{prefix}-last-model-bounds"] = bounds
                report["screenshots"].append(screens.capture(
                    output, f"{prefix}-models-last-card-clear-of-dock.png", title, dark, scale,
                ))
            (output / "settings-subpages.json").write_text(
                json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8",
            )
            if index % 2:
                ui.tap_label("返回")
            else:
                ui.shell("input", "keyevent", "KEYCODE_BACK")
            ui.poll("return to Settings index", at_index, seconds=30)


if __name__ == "__main__":
    if len(sys.argv) not in (3, 4):
        raise SystemExit("Usage: capture-settings-subpages.py EMULATOR_APK OUTPUT_DIRECTORY [--compact-controls]")
    output = Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    try:
        review(Path(sys.argv[1]), output, "--compact-controls" in sys.argv[3:])
    except Exception as error:
        (output / "failure.txt").write_text(f"{error!r}\n", encoding="utf-8")
        try:
            (output / "failure-screen.png").write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))
            tree = ui.raw_snapshot()
            (output / "failure-labels.txt").write_text(
                "\n".join(sorted(screens.labels(tree))) + "\n", encoding="utf-8"
            )
            keys = ("text", "content-desc", "resource-id", "class", "clickable", "checkable", "checked", "bounds")
            (output / "failure-accessibility.json").write_text(json.dumps(
                [{key: node.get(key) for key in keys} for node in ui.find_nodes(tree, ui.PACKAGE)],
                ensure_ascii=False, indent=2,
            ) + "\n", encoding="utf-8")
        except Exception as capture_error:
            print(f"Failed to record emulator evidence: {capture_error!r}", flush=True)
        raise
