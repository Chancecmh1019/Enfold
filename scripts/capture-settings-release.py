#!/usr/bin/env python3
"""Exercise the offline release Settings routes on a fresh AOSP phone only."""

import hashlib
import importlib.util
import json
from pathlib import Path
import re
import sys
import tempfile
import time
from xml.etree import ElementTree as ET

spec = importlib.util.spec_from_file_location("emulator_review", Path(__file__).with_name("capture-emulator-screenshots.py"))
ui = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ui)

SETTINGS = "設定"
BACK = "返回"
ROUTES = (
    ("backup", "備份與匯出"),
    ("storage", "儲存空間"),
    ("trash", "垃圾桶"),
    ("capture-ocr", "擷取與辨識"),
    ("shortcuts", "小工具與捷徑"),
    ("appearance", "外觀"),
    ("privacy-permissions", "隱私與權限"),
)
ABOUT_CHILDREN = (("privacy-policy", "隱私政策"), ("licenses", "第三方授權"))
PREVIEW_ONLY = ("離線模型", "診斷", "個人詞庫", "測試模型", "匯入語音模型", "下載模型",
                "推論測試", "開發工具")


def device_guard():
    devices = [line.split() for line in ui.adb("devices").splitlines()[1:] if line.strip()]
    if (len(devices) != 1 or len(devices[0]) < 2 or devices[0][1] != "device"
            or not re.fullmatch(r"emulator-\d+", devices[0][0])):
        raise RuntimeError("Requires exactly one disposable AOSP emulator; no physical device allowed.")
    if ui.shell("getprop", "ro.kernel.qemu") != "1" or ui.shell("getprop", "ro.build.version.sdk") != "35":
        raise RuntimeError("Requires the isolated API 35 AVD.")
    ui.poll("boot completed", lambda: ui.shell("getprop", "sys.boot_completed") == "1", seconds=120)
    ui.poll("system user unlocked",
            lambda: "RUNNING_UNLOCKED" in ui.shell("am", "get-started-user-state", "0"), seconds=90)
    if ui.shell("pm", "list", "packages", "-3"):
        raise RuntimeError("The AVD is not disposable and empty; no install was attempted.")
    ui.shell("input", "keyevent", "KEYCODE_WAKEUP")
    ui.shell("wm", "dismiss-keyguard")


def labels(tree):
    return {label for node in ui.find_nodes(tree, ui.PACKAGE) for label in ui.labels_of(node) if label}


REMOVED_SETTINGS = ("審閱收藏集規則", "桌面 MCP", "需要核對的項目")


def reject_preview(tree):
    removed = sorted(labels(tree).intersection(REMOVED_SETTINGS))
    if removed:
        raise RuntimeError(f"Removed Settings rows are still reachable: {removed!r}")
    found = sorted(labels(tree).intersection(PREVIEW_ONLY))
    if found:
        raise RuntimeError(f"Preview-only controls visible in the release configuration: {found!r}")


def page(title):
    def visible():
        tree = ui.snapshot()
        shown = labels(tree)
        return tree if title in shown and BACK in shown and ui.where_is_app() else None
    tree = ui.poll(f"Settings page {title!r} with accessible back", visible, seconds=30)
    reject_preview(tree)
    return tree


def find_about_dock_action(tree, about="關於"):
    # The compact design has no About row. Android may expose the dock action
    # as a caption, description, or a non-clickable child of a tappable surface.
    # Require one visible hit region and verify that tapping it opens the sheet.
    regions = {}
    for node in ui.matching(tree, (about,), ui.PACKAGE):
        bounds = node.get("bounds", "")
        if node.get("enabled") == "false":
            continue
        match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
        if not match:
            continue
        left, top, right, bottom = map(int, match.groups())
        if right > left and bottom > top:
            regions[bounds] = node
    return next(iter(regions.values())) if len(regions) == 1 else None


def open_about_from_dock(about="關於", policy="隱私政策", licenses="第三方授權"):
    def ready():
        action = find_about_dock_action(ui.snapshot(), about)
        # An Element without children is falsey even if it is a valid action.
        return (action,) if action is not None else None

    (action,) = ui.poll("Settings dock About action", ready, seconds=20)
    if not ui.click_node(action):
        raise RuntimeError("Could not open About through the compact floating dock.")
    ui.wait_labels(about, policy, licenses)


def settings_row_is_exposed(tree, node, height):
    def vertical_bounds(element):
        bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", element.get("bounds", ""))
        if bounds:
            left, top, right, bottom = map(int, bounds.groups())
            if right > left and bottom > top:
                return top, bottom
        return None

    candidate = vertical_bounds(node)
    if not candidate:
        return False
    anchors = [
        bounds[0] for control in ui.find_nodes(tree, ui.PACKAGE)
        if "enfold-chrome-" in control.get("resource-id", "")
        and (bounds := vertical_bounds(control)) and bounds[0] >= 0.75 * height
    ]
    dock_top = min(anchors, default=0.84 * height)
    center_y = sum(candidate) / 2
    return 0.11 * height <= center_y < min(0.81 * height, dock_top)


def seek(label):
    _, height = ui.png_dimensions(ui.adb("exec-out", "screencap", "-p", binary=True))
    for attempt in range(16):
        tree = ui.snapshot()
        reject_preview(tree)
        candidates = sorted(
            (node for node in ui.matching(tree, (label,), ui.PACKAGE)
             if not node.get("resource-id", "").endswith("enfold-dock-action")
             and settings_row_is_exposed(tree, node, height)),
            key=lambda node: node.get("clickable") != "true",
        )
        if any(ui.click_node(node) for node in candidates):
            return
        if attempt < 8:
            ui.swipe_fraction(0.52, 0.73, 0.52, 0.32)
        else:
            ui.swipe_fraction(0.52, 0.32, 0.52, 0.73)
        time.sleep(0.4)
    raise RuntimeError(f"No Settings row for {label!r} was reachable above the dock.")


def rewind():
    for _ in range(3):
        ui.swipe_fraction(0.52, 0.28, 0.52, 0.85, duration=190)


def inbox_hit_band(tree, height):
    """Get the unobstructed Inbox viewport between the header and dock."""
    headers, docks = [], []
    for node in ui.find_nodes(tree, ui.PACKAGE):
        region = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
        if not region:
            continue
        left, top, right, bottom = map(int, region.groups())
        if right <= left or bottom <= top:
            continue
        tag = node.get("resource-id", "").rsplit("/", 1)[-1]
        if tag == "primary-header-overlay":
            headers.append(bottom)
        if tag.startswith("enfold-chrome-") and top >= 0.75 * height:
            docks.append(top)
    if not headers or not docks:
        return None
    top, bottom = max(headers), min(docks)
    return (top, bottom) if top < bottom else None


def open_recent_inbox_capture(label, detail_label=None):
    _, height = ui.png_dimensions(ui.adb("exec-out", "screencap", "-p", binary=True))

    def ready():
        tree = ui.snapshot()
        band = inbox_hit_band(tree, height)
        return (tree, band) if band else None

    # A scrolled card can still be in the accessibility tree behind the translucent
    # header. Click only an exposed center, then confirm the sheet actually opens.
    for _ in range(6):
        tree, (top, bottom) = ui.poll("Inbox header and dock bounds", ready)
        for node in ui.matching(tree, (label,), ui.PACKAGE):
            region = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
            if region:
                _, y1, _, y2 = map(int, region.groups())
                if top < (y1 + y2) // 2 < bottom and ui.click_node(node):
                    if detail_label is None:
                        ui.wait_labels("關閉", label)
                    else:
                        ui.wait_labels("關閉")
                        ui.tap_reachable(detail_label, tap=False)
                    return
        start = (top + 0.18 * (bottom - top)) / height
        end = (top + 0.88 * (bottom - top)) / height
        ui.swipe_fraction(0.52, start, 0.52, end)
        time.sleep(0.4)
    raise RuntimeError(f"No exposed Inbox card for recent capture {label!r}.")


def settings_heading_precedes_content(tree, title, height):
    def text_bounds(label):
        for node in ui.find_nodes(tree, ui.PACKAGE):
            if node.get("text") != label:
                continue
            bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
            if bounds:
                left, top, right, bottom = map(int, bounds.groups())
                if right > left and 0 <= top < bottom <= height:
                    yield top, bottom

    first_sections = [top for top, _ in text_bounds("資料")]
    return bool(first_sections and any(
        bottom <= min(first_sections) and top <= 0.33 * height
        for top, bottom in text_bounds(title)
    ))


def capture(output, file, title, dark, scale, is_index=False):
    tree = ui.wait_labels(SETTINGS, ROUTES[0][1]) if is_index else page(title)
    reject_preview(tree)
    if is_index and BACK in labels(tree):
        raise RuntimeError("The Settings index still exposes a nested back control.")
    # Accessibility can be published just before the transition settles.
    time.sleep(0.6)
    image = ui.adb("exec-out", "screencap", "-p", binary=True)
    width, height = ui.png_dimensions(image)
    if width >= height:
        raise RuntimeError("Expected a portrait phone screenshot.")
    if is_index:
        dock = find_about_dock_action(tree)
        if dock is None:
            raise RuntimeError("Settings must expose one About action, in the dock only.")
        dock_bounds = list(map(int, re.findall(r"\d+", dock.get("bounds", ""))))
        if dock_bounds[1] < 0.70 * height:
            raise RuntimeError("The About action is not in the bottom dock.")
    if is_index and not settings_heading_precedes_content(tree, title, height):
        raise RuntimeError("The Settings heading must be visible above the first category, not only in the dock.")
    qualifiers = ui.config()
    if ("-night-" in qualifiers) != dark:
        raise RuntimeError("Requested night configuration was not active.")
    if float(ui.shell("settings", "get", "system", "font_scale")) != scale:
        raise RuntimeError("Requested font scale was not active.")
    destination = output / file
    destination.write_bytes(image)
    return dict(file=file, page=title, pixels=[width, height], theme="dark" if dark else "light",
                fontScale=scale, sha256=hashlib.sha256(image).hexdigest())


def back_to_index(on_screen):
    if on_screen:
        ui.tap_label(BACK, seconds=20)
    else:
        ui.shell("input", "keyevent", "KEYCODE_BACK")
    # The visited row may no longer be at the top at 200%; preserve its position.
    def returned():
        tree = ui.snapshot()
        shown = labels(tree)
        return tree if (SETTINGS in shown and BACK not in shown
                        and any(label in shown for _, label in ROUTES)) else None
    reject_preview(ui.poll("Settings index after returning", returned, seconds=30))


def screenshot_overlay(output, filename, expected):
    tree = ui.wait_labels(*expected)
    reject_preview(tree)
    time.sleep(0.5)
    image = ui.adb("exec-out", "screencap", "-p", binary=True)
    (output / filename).write_bytes(image)
    return dict(file=filename, page=expected[0], pixels=list(ui.png_dimensions(image)),
                sha256=hashlib.sha256(image).hexdigest())


def hold_label(label):
    tree = ui.wait_labels(label)
    nodes = ui.matching(tree, (label,), ui.PACKAGE)
    for node in nodes:
        bounds = [int(x) for x in re.findall(r"\d+", node.get("bounds", ""))]
        if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
            x, y = (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2
            ui.shell("input", "swipe", x, y, x, y, 850)
            return
    raise RuntimeError(f"No visible item could be held: {label!r}.")


def find_collection_delete_confirmation(tree):
    candidates = {}
    for node in ui.find_nodes(tree, ui.PACKAGE):
        tag = node.get("resource-id", "")
        if tag.rsplit("/", 1)[-1] != "collection-delete-confirm":
            continue
        bounds = node.get("bounds", "")
        if node.get("enabled") != "true" or node.get("clickable") != "true":
            continue
        match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
        if not match:
            continue
        left, top, right, bottom = map(int, match.groups())
        if right > left and bottom > top:
            candidates[bounds] = node
    return next(iter(candidates.values())) if len(candidates) == 1 else None


def settings_dock_identity():
    """Return the visible Settings-tab and About hit bounds from the shared dock."""
    def ready():
        tree = ui.snapshot()
        tags = {}
        for node in ui.find_nodes(tree, ui.PACKAGE):
            tag = node.get("resource-id", "").rsplit("/", 1)[-1]
            if tag in ("enfold-chrome-glass", "enfold-chrome-flat", "enfold-dock-action"):
                rect = tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))
                if len(rect) == 4 and rect[2] > rect[0] and rect[3] > rect[1]:
                    tags[tag] = rect
        about = find_about_dock_action(tree)
        tier = next((tag for tag in tags if tag.startswith("enfold-chrome-")), None)
        return (tier, tags[tier], tags["enfold-dock-action"]) if about is not None \
            and tier and "enfold-dock-action" in tags else None

    return ui.poll("Settings tab and right About action in the compact dock", ready, seconds=30)


def evaluate_collections(output, shots):
    first, second = "CollectionFlowFixture", "CollectionSecondFixture"

    def create(name):
        ui.tap_label("新增收藏集")
        ui.wait_labels("收藏集名稱")
        ui.shell("input", "text", name)
        ui.tap_label("建立")
        ui.wait_labels(name, BACK, "加入收藏集")
        ui.tap_label(BACK)
        ui.wait_labels("收藏集", name, "選取收藏集")

    def bounds(tree, label):
        return {
            node.get("bounds") for node in ui.matching(tree, (label,), ui.PACKAGE)
            if node.get("bounds")
        }

    ui.tap_label("收藏集")
    create(first)
    create(second)
    names = ("收藏集", first, second)

    def overview():
        tree = ui.wait_labels(*names, "選取收藏集", "新增收藏集")
        if {BACK, "加入收藏集"} & labels(tree):
            raise RuntimeError("Returning to Collections reopened a folder instead of the directory.")
        return tree

    def swipe_tab(direction):
        def active_dock_rect():
            for node in ui.find_nodes(ui.snapshot(), ui.PACKAGE):
                tag = node.get("resource-id", "")
                if tag.endswith(("enfold-chrome-glass", "enfold-chrome-flat")):
                    rect = tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))
                    if len(rect) == 4 and rect[2] > rect[0] and rect[3] > rect[1]:
                        return rect
            return None

        left, top, right, bottom = ui.poll("active tab swipe bounds", active_dock_rect, seconds=15)
        x, y = (left + right) // 2, (top + bottom) // 2
        target = x + direction * (right - left)
        ui.shell("input", "swipe", str(x), str(y), str(target), str(y), "330")

    ui.tap_label(first)
    ui.wait_labels(first, BACK, "加入收藏集")
    ui.tap_label("收件匣")
    ui.wait_labels("搜尋", "收件匣")
    ui.tap_label("收藏集")
    overview()

    ui.tap_label(second)
    ui.wait_labels(second, BACK, "加入收藏集")
    swipe_tab(1)
    ui.wait_labels(SETTINGS, "備份與匯出")
    swipe_tab(-1)
    before = overview()
    shots.append(screenshot_overlay(output, "collections-directory-after-tab-return.png", names))
    original_cards = [bounds(before, name) for name in (first, second)]
    if any(not position for position in original_cards):
        raise RuntimeError("The synthetic collections have no visible bounds.")
    def coordinates(region):
        return tuple(int(part) for part in re.findall(r"\d+", region))

    cards_top = min(coordinates(region)[1] for regions in original_cards for region in regions)
    def title_bounds(tree):
        return {region for region in bounds(tree, "收藏集") if coordinates(region)[3] <= cards_top}

    original_title = title_bounds(before)
    if not original_title:
        raise RuntimeError("No Collections title is visible above the cards.")
    hold_label(first)
    selected = ui.wait_labels(*names, "已選取 1 筆", "全選", "重新命名", "刪除收藏集")
    if [bounds(selected, name) for name in (first, second)] != original_cards:
        raise RuntimeError("Collection cards moved when the selection bar appeared.")
    if title_bounds(selected) != original_title:
        raise RuntimeError("The Collections title moved or disappeared in selection mode.")
    menu_nodes = ui.matching(selected, ("重新命名", "刪除收藏集"), ui.PACKAGE)
    action_bounds = [node.get("bounds", "") for node in menu_nodes]
    if not action_bounds or any(len(coordinates(b)) != 4 or coordinates(b)[3] > cards_top for b in action_bounds):
        raise RuntimeError("Selection actions appeared beneath or over the collection cards.")
    shots.append(screenshot_overlay(output, "collections-selected-one.png", names + ("已選取 1 筆",)))

    ui.tap_label("重新命名")
    ui.wait_labels("收藏集名稱", "重新命名")
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    ui.wait_labels(*names, "已選取 1 筆")
    ui.tap_label(second)
    ui.wait_labels(*names, "已選取 2 筆", "取消全選")
    shots.append(screenshot_overlay(output, "collections-selected-two.png", names + ("已選取 2 筆",)))
    ui.tap_label("取消全選")
    ui.wait_labels(*names, "已選取 0 筆", "全選")
    ui.tap_label("全選")
    ui.wait_labels(*names, "已選取 2 筆")
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    ui.wait_labels(*names, "選取收藏集")
    ui.tap_label(second)
    ui.wait_labels(second, BACK, "加入收藏集")
    ui.tap_label(BACK)
    ui.wait_labels(*names)

    exercise_collection_destinations(output, shots, first, second)
    overview()
    hold_label(first)
    ui.tap_label(second)
    ui.tap_label("刪除收藏集")
    shots.append(screenshot_overlay(output, "collections-delete-confirmation.png",
                                    ("刪除收藏集", "只會刪除收藏集", "已選取 2 筆", "取消")))
    ui.tap_label("取消")
    ui.wait_labels(*names, "已選取 2 筆")
    ui.tap_label("刪除收藏集")
    previous = None

    def settled_confirmation_button():
        nonlocal previous
        tree = ui.snapshot()
        candidate = find_collection_delete_confirmation(tree)
        if candidate is None:
            previous = None
            return None
        region = candidate.get("bounds")
        settled = region == previous
        previous = region
        if settled:
            # Keep the actual synthetic emulator accessibility tree for audit.
            (output / "collections-confirmation-ui.xml").write_text(
                ET.tostring(tree, encoding="unicode"), encoding="utf-8")
            return candidate
        return None

    confirmation = ui.poll("settled collection deletion confirmation button", settled_confirmation_button, seconds=30)
    if not ui.click_node(confirmation):
        raise RuntimeError("The visible collection deletion confirmation was not tappable.")
    ui.wait_labels("尚未建立收藏集")
    if labels(ui.snapshot()).intersection((first, second)):
        raise RuntimeError("A confirmed collection is still present.")


def exercise_collection_destinations(output, shots, first, second):
    fixture = "Collection destination fixture"
    title = "加入收藏集"
    ui.tap_label("收件匣")
    ui.shell("am", "start", "-W", "-n", ui.ACTIVITY, "-a", "android.intent.action.SEND",
             "-t", "text/plain", "--es", "android.intent.extra.TEXT", fixture)
    ui.wait_labels("收件匣", fixture)

    picked = "Grouped collection picker fixture"
    ui.shell("am", "start", "-W", "-n", ui.ACTIVITY, "-a", "android.intent.action.SEND",
             "-t", "text/plain", "--es", "android.intent.extra.TEXT", picked)
    ui.wait_labels("收件匣", picked)
    ui.tap_label("收藏集")
    ui.tap_label(first)
    ui.wait_labels(first, "加入收藏集")
    ui.tap_label("加入收藏集")
    ui.wait_labels("加入項目", picked, fixture, "儲存")
    ui.tap_label(picked)
    shots.append(screenshot_overlay(output, "collection-grouped-capture-picker.png", ("加入項目", picked, fixture)))
    ui.tap_label("儲存")
    ui.wait_labels(first, picked)
    ui.tap_label("收件匣")
    ui.wait_labels("收件匣", fixture, "搜尋")

    def rows():
        tree = ui.snapshot()
        records = []
        for node in ui.find_nodes(tree, ui.PACKAGE):
            if not node.get("resource-id", "").endswith("collection-destination"):
                continue
            named = " ".join(label for child in node.iter("node") for label in ui.labels_of(child))
            name = next((value for value in (first, second) if value in named), None)
            rect = tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))
            if name and len(rect) == 4 and rect[2] > rect[0] and rect[3] > rect[1]:
                records.append((name, node, rect))
        return sorted(records, key=lambda entry: entry[2][1]) if len(records) == 2 else None

    def read_sheet(expected_enabled):
        ui.wait_labels(title)
        def settled_rows():
            entries = rows()
            return entries if entries and {
                name: row.get("enabled") == "true" for name, row, _ in entries
            } == expected_enabled else None

        entries = ui.poll("two collection rows with the expected membership states", settled_rows, seconds=30)
        (_, _, left), (_, _, right) = entries
        if left[:1] != right[:1] or left[2] != right[2] or left[3] > right[1]:
            raise RuntimeError("Collection destinations did not use equal full-width rows.")
        width, _ = ui.png_dimensions(ui.adb("exec-out", "screencap", "-p", binary=True))
        if left[2] - left[0] < width * 0.75:
            raise RuntimeError("Collection destinations still look like narrow chips.")
        return {name: row for name, row, _ in entries}

    def confirmation(enabled):
        def ready():
            tree = ui.snapshot()
            return [node for node in ui.find_nodes(tree, ui.PACKAGE)
                    if node.get("resource-id", "").endswith("collection-destination-confirm")
                    and (node.get("enabled") == "true") == enabled]
        return ui.poll(f"Add action enabled: {enabled}", ready, seconds=15)[0]

    def toggle(name, checked):
        before = ui.poll("collection selection rows", rows, seconds=15)
        target = next(node for value, node, _ in before if value == name)
        if target.get("enabled") != "true" or not ui.click_node(target):
            raise RuntimeError(f"Available destination {name!r} could not be selected.")

        def matches():
            return any(value == name and (node.get("checked") == "true") == checked
                       for value, node, _ in (rows() or []))
        ui.poll(f"Selected state for {name}: {checked}", matches, seconds=15)

    hold_label(fixture)
    ui.wait_labels("已選取 1 筆", title)
    ui.tap_label(title)
    read_sheet({first: True, second: True})
    confirmation(False)
    toggle(first, True)
    toggle(second, True)
    toggle(first, False)
    shots.append(screenshot_overlay(output, "collection-destinations.png", (title,)))
    if not ui.click_node(confirmation(True)):
        raise RuntimeError("The staged Inbox destinations could not be confirmed.")
    ui.wait_labels("收件匣", fixture, "搜尋")
    hold_label(fixture)
    ui.wait_labels("已選取 1 筆", title)
    ui.tap_label(title)
    read_sheet({first: True, second: False})
    confirmation(False)
    toggle(first, True)
    ui.tap_label("取消")
    # A closing modal can still consume Back until its exit transition ends.
    def inbox_selection_returned():
        tree = ui.snapshot()
        shown = labels(tree)
        return "已選取 1 筆" in shown and fixture in shown and rows() is None
    ui.poll("Inbox selection after collection picker dismissal", inbox_selection_returned, seconds=30)
    ui.tap_label("取消")
    ui.wait_labels("收件匣", fixture, "搜尋")

    open_recent_inbox_capture(fixture)
    ui.tap_reachable("收藏", tap=False)
    shots.append(screenshot_overlay(output, "detail-compact-actions.png", ("複製文字", "分享", "收藏", "提醒")))
    ui.tap_label("收藏")
    read_sheet({first: True, second: False})
    confirmation(False)
    toggle(first, True)
    if not ui.click_node(confirmation(True)):
        raise RuntimeError("The staged detail destinations could not be confirmed.")
    ui.wait_labels("關閉", fixture)
    ui.tap_reachable("收藏")
    read_sheet({first: False, second: False})
    confirmation(False)
    ui.tap_label("取消")
    ui.tap_label("關閉")
    ui.wait_labels("收件匣", fixture, "搜尋")
    ui.tap_label("收藏集")


def exercise_detail_layers(output, shots):
    text = "Header stability fixture"
    ui.tap_label("收件匣")
    ui.shell("am", "start", "-W", "-n", ui.ACTIVITY, "-a", "android.intent.action.SEND",
             "-t", "text/plain", "--es", "android.intent.extra.TEXT", text)

    def position():
        tree = ui.wait_labels("收件匣", text)
        nodes = ui.matching(tree, (text,), ui.PACKAGE)
        return next((n.get("bounds") for n in nodes if n.get("bounds")), None)

    before = position()
    if not before:
        raise RuntimeError("The synthetic Inbox capture has no visible bounds.")
    shots.append(screenshot_overlay(output, "inbox-before-detail.png", ("收件匣", text)))
    ui.tap_label(text)
    shots.append(screenshot_overlay(output, "inbox-detail-layer.png", ("關閉", text)))
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    after = position()
    if before != after:
        raise RuntimeError(f"Inbox bounds changed on detail dismissal: {before} -> {after}")
    shots.append(screenshot_overlay(output, "inbox-after-detail.png", ("收件匣", text)))


    # A long press changes the card affordance, not the title or viewport bounds.
    hold_label(text)
    ui.wait_labels("已選取 1 筆", text)
    selected_bounds = position()
    if before != selected_bounds:
        raise RuntimeError(f"Inbox bounds changed on entering selection: {before} -> {selected_bounds}")
    shots.append(screenshot_overlay(output, "inbox-selecting.png", ("已選取 1 筆", "收件匣", text)))
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    ui.wait_labels("收件匣", text)
    after_selection = position()
    if before != after_selection:
        raise RuntimeError(f"Inbox bounds changed on leaving selection: {before} -> {after_selection}")
    shots.append(screenshot_overlay(output, "inbox-after-selection.png", ("收件匣", text)))

LANGUAGE_LABELS = ("系統預設", "繁體中文", "English", "日本語", "한국어")


def exercise_language_picker(output, shots, prefix):
    for option, title in (("English", "Choose a language"), ("日本語", "言語を選択"),
                          ("한국어", "언어 선택"), ("系統預設", "Choose a language"), ("繁體中文", "選擇語言")):
        ui.tap_label(option)
        # Label values must not change even as the surrounding interface restarts in another locale.
        ui.wait_labels(title, *LANGUAGE_LABELS)
        if option == "系統預設":
            selected = ui.shell("cmd", "locale", "get-app-locales", ui.PACKAGE, "--user", "0").strip()
            if not re.search(r"\[\s*\]\s*$", selected):
                raise RuntimeError(f"System default retained an explicit locale: {selected!r}")
        shots.append(screenshot_overlay(output, f"{prefix}-language-{LANGUAGE_LABELS.index(option)}.png",
                                        (title, *LANGUAGE_LABELS)))


def capture_setup_motion(output, prefix, activate, destination):
    previous_scale = ui.shell("settings", "get", "global", "animator_duration_scale").strip()
    ui.shell("settings", "put", "global", "animator_duration_scale", "4")
    try:
        activate()
        for frame in range(3):
            (output / f"{prefix}-motion-{frame + 1}.png").write_bytes(
                ui.adb("exec-out", "screencap", "-p", binary=True))
            time.sleep(0.06)
        ui.wait_labels(*destination)
    finally:
        if previous_scale in ("", "null"):
            ui.shell("settings", "delete", "global", "animator_duration_scale")
        else:
            ui.shell("settings", "put", "global", "animator_duration_scale", previous_scale)


def exercise_first_run(output, shots, *, approve=False):
    prefix = "intro-granted" if approve else "intro"
    def stage(key, title, *required):
        shots.append(screenshot_overlay(output, f"{prefix}-{key}.png", (title, *required)))

    initial = ui.snapshot()
    if ui.has_labels(initial, "選擇語言"):
        if not approve:
            exercise_language_picker(output, shots, prefix)
        stage("language", "選擇語言", "下一步")
        ui.tap_label("下一步")
    stage("welcome", "收好筆記與檔案", "下一步")
    ui.tap_label("下一步")
    stage("capture", "擷取與收納", "下一步")
    ui.tap_label("下一步")
    show = ui.wait_labels("權限與存取", "略過")
    if "下一步" in labels(show):
        raise RuntimeError("Permissions offered Next before microphone consent.")
    stage("permission-choice", "權限與存取", "略過")
    if approve:
        ui.tap_reachable("允許使用麥克風")

        def foreground_permission():
            tree = ui.snapshot()
            return [n for n in ui.find_nodes(tree, None)
                    if n.get("package", "").endswith("permissioncontroller")
                    and n.get("resource-id", "").endswith(":id/permission_allow_foreground_only_button")]

        choices = ui.poll("Android microphone permission dialog", foreground_permission, seconds=35)
        if not any(ui.click_node(n) for n in choices):
            raise RuntimeError("Could not accept microphone access in the system dialog.")
        granted = ui.wait_labels("已允許使用麥克風。", "下一步")
        if "略過" in labels(granted):
            raise RuntimeError("Permissions retained Skip after microphone consent.")
        stage("permission-granted", "已允許使用麥克風。", "下一步")
        ui.tap_label("下一步")
    else:
        ui.tap_label("略過")
    stage("appearance", "外觀", "下一步")
    ui.tap_label("下一步")
    stage("models", "智慧模型", "略過")
    ui.tap_reachable("應用程式內下載須使用提供模型套件的 Google Play 版本。這個安裝版本無法下載。", tap=False)
    if "下載" in labels(ui.snapshot()):
        raise RuntimeError("An offline APK offered a Play model download.")

    ui.tap_label("略過")
    stage("restore", "從備份還原", "下一步")
    ui.tap_label("下一步")
    stage("ready", "收件匣準備好了", "進入收件匣")
    if approve:
        ui.tap_label("寫下第一則筆記")
        ui.wait_labels("語音筆記", "取消")
        shots.append(screenshot_overlay(output, "intro-replay-first-note.png", ("語音筆記", "取消")))
        ui.tap_label("取消")
    else:
        # Sample the route transition from the final action, not an internal guide step.
        capture_setup_motion(output, "intro-inbox", lambda: ui.tap_label("進入收件匣"),
                             ("收件匣", "收藏集", SETTINGS))
    ui.wait_labels("收件匣", "收藏集", SETTINGS)


def exercise_attachment_review(output):
    def open_attachment(fixture, text):
        ui.tap_label("收錄")
        ui.tap_reachable("PDF 與文字檔")
        def choose():
            tree = ui.snapshot()
            if any(ui.click_node(node) for node in ui.matching(tree, (fixture,), exact=False)):
                return True
            roots = ui.matching(tree, ("Show roots", "Open navigation drawer", "顯示根目錄", "開啟導覽匣"),
                                exact=False)
            if any(ui.click_node(node) for node in roots):
                ui.tap_label("下載", package=None, seconds=20)
            return False
        ui.poll("single text document in the Android picker", choose, seconds=55)
        ui.wait_labels(text, "輸入文字", "儲存擷取項目")

    def push_attachment(fixture, text):
        destination = f"/sdcard/Download/{fixture}"
        with tempfile.TemporaryDirectory() as path:
            source = Path(path) / fixture
            source.write_text(text, encoding="utf-8")
            ui.adb("push", str(source), destination)
        ui.shell("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
                 "-d", f"file://{destination}")

    fixture = "enfold-review-note.txt"
    text = "Attachment review verification specimen."
    push_attachment(fixture, text)
    open_attachment(fixture, text)
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    inbox = ui.wait_labels("收件匣", "收藏集")
    if ui.has_labels(inbox, text):
        raise RuntimeError("Cancel published the attachment.")
    open_attachment(fixture, text)
    ui.tap_label("儲存擷取項目")
    ui.wait_labels("收件匣", text)

    reminder_file, reminder_text = "enfold-reminder-note.txt", "Attachment reminder verification."
    push_attachment(reminder_file, reminder_text)
    open_attachment(reminder_file, reminder_text)
    ui.tap_label("輸入文字")
    ui.shell("input", "text", "remind%sme%sin%s2%shours")
    ui.tap_reachable("儲存時排入提醒：", exact=False, tap=False)
    ui.tap_reachable("儲存擷取項目")
    # A card with a companion note uses that note as its Inbox excerpt.
    # Verify both the untouched attachment body and the note once the item opens.
    typed_note = "remind me in 2 hours"
    ui.wait_labels("收件匣", typed_note)
    open_recent_inbox_capture(typed_note, detail_label=reminder_text)
    ui.tap_reachable(typed_note, tap=False)
    ui.tap_reachable("提醒", direction="up")
    ui.wait_labels("此提醒已儲存，但尚未啟用通知。請開啟提醒後接收。", "取消提醒")
    if "輸入提醒指令" in labels(ui.snapshot()):
        raise RuntimeError("Item reminder management still has a second command input.")
    screenshot_overlay(output, "attachment-note-reminder-saved.png", ("取消提醒",))
    ui.tap_reachable("取消提醒")
    ui.wait_labels("已取消提醒。")
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    ui.tap_reachable("關閉")
    ui.wait_labels("收件匣", "收藏集")
    (output / "attachment-review.txt").write_text(
        "Single system-picker preview; empty annotation allowed; Cancel did not save; Send did.\n"
        "One explicit instruction in the existing note scheduled a reminder for its saved attachment.\n",
        encoding="utf-8",
    )


def check_screen_shortcut(output):
    # This is a disposable AOSP emulator. Stage its public Quick Settings tile
    # instead of asking shell to enable the app's own disabled launcher alias.
    tile = f"{ui.PACKAGE}/.ScreenCaptureTile"
    ui.shell("cmd", "statusbar", "add-tile", tile)
    try:
        ui.shell("cmd", "statusbar", "expand-settings")
        def find_tile():
            tree = ui.snapshot()
            return ui.matching(tree, ("Enfold 螢幕擷取", "Enfold screen capture"),
                               "com.android.systemui", exact=False)
        try:
            matches = ui.poll("Enfold tile in Quick Settings", find_tile, seconds=12)
        except RuntimeError:
            ui.swipe_fraction(.82, .47, .22, .47)
            matches = ui.poll("Enfold tile on the next Quick Settings page", find_tile, seconds=20)
        if not any(ui.click_node(node) for node in matches):
            raise RuntimeError("The Enfold Quick Settings tile was not tappable.")

        def consent_window():
            tree = ui.snapshot()
            nodes = [n for n in tree.iter("node") if n.get("package") in {"android", "com.android.systemui"}]
            texts = [" ".join(n.get("text", "").casefold().split()) for n in nodes]
            prompt = any("enfold" in label and ("recording or casting" in label or "擷取" in label or
                         "分享" in label or "投放" in label or "錄製" in label) for label in texts)
            if not prompt:
                return None
            return [n for n in nodes if (str(n.get("resource-id")).endswith(
                (":id/button_cancel", ":id/cancel_button", ":id/button2"))
                or n.get("text", "").strip().casefold() in {"cancel", "取消"})]

        cancel = ui.poll("Android MediaProjection consent UI for Enfold", consent_window, seconds=45)
        (output / "screen-shortcut-platform-consent.png").write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))
        if not any(ui.click_node(node) for node in cancel):
            raise RuntimeError("The system consent dialog could not be canceled.")
        ui.wait_labels("收件匣")
        (output / "screen-shortcut-consent.txt").write_text(
            "The Quick Settings tile reached Android consent. The test declined it.\n",
            encoding="utf-8",
        )
    finally:
        ui.shell("cmd", "statusbar", "remove-tile", tile)


def exercise_reminder(output, shots):
    fixture = "Header stability fixture"
    ui.tap_label(fixture)
    ui.tap_reachable("提醒")
    ui.tap_reachable("30 分鐘後提醒我")
    ui.wait_labels("提醒已儲存在此裝置。", "此提醒已儲存，但尚未啟用通知。請開啟提醒後接收。")
    shots.append(screenshot_overlay(output, "reminder-queued-disabled.png", ("提醒已儲存在此裝置。",)))
    ui.tap_reachable("取消提醒", direction="up")
    ui.wait_labels("已取消提醒。")
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    ui.wait_labels("關閉", "提醒")
    ui.tap_label("關閉")
    ui.wait_labels("收件匣", fixture)
    (output / "reminder-review.txt").write_text(
        "A reminder was queued while notifications were off, then canceled through the item UI. Software delivery timing was not asserted.\n",
        encoding="utf-8",
    )

def exercise_live_offline_workflows(output, shots):
    """Drive real restore, reviewed CSV and exact-source controls."""
    ui.shell("am", "force-stop", ui.PACKAGE)
    ui.theme(False)
    ui.set_font_scale("1.0")
    ui.start_app()
    ui.wait_labels("收件匣", "收藏集", SETTINGS)
    ui.prepare_review_fixture(include_live_workflows=True)
    ui.tap_label(SETTINGS)
    seek("備份與匯出")
    ui.select_review_archive(in_backup=True, wait_all_labels=False)
    ui.tap_reachable("還原")
    ui.wait_labels("備份與匯出", "匯入備份")
    ui.select_review_archive(in_backup=True, wait_all_labels=False)
    ui.tap_reachable("擷取紀錄相符", tap=False)
    shots.append(screenshot_overlay(output, "restore-collision-preview.png", ("擷取紀錄相符",)))
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    page("備份與匯出")
    back_to_index(on_screen=True)
    ui.tap_label("收件匣")
    open_recent_inbox_capture("器材採購測試")
    ui.tap_reachable("提醒")
    ui.tap_reachable("選擇日期", tap=False)
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    ui.tap_label("更多")
    ui.tap_reachable("審閱表格")
    ui.tap_reachable("開啟審閱")
    ui.tap_reachable("查看來源")
    ui.tap_reachable("原文引句，UTF-16 範圍 [", exact=False, tap=False)
    for _ in range(3):
        ui.tap_reachable("確認原文")
    ui.tap_reachable("儲存")
    ui.tap_reachable("表格已儲存在這部裝置。", tap=False)
    shots.append(screenshot_overlay(output, "reviewed-table-saved.png", ("表格已儲存在這部裝置。",)))
    ui.tap_reachable("確認匯出 CSV")

    def save_control():
        return [node for node in ui.snapshot().iter("node")
                if node.get("package", "").endswith("documentsui")
                and node.get("enabled") != "false"
                and any(value.casefold() in {"save", "儲存"} for value in ui.labels_of(node))]

    ui.poll("reviewed CSV destination", lambda: ui.matching(ui.snapshot(), ("Enfold-reviewed-table",), exact=False))
    if not any(ui.click_node(node) for node in ui.poll("DocumentsUI Save control", save_control)):
        raise RuntimeError("The DocumentsUI Save control is not actionable.")
    ui.tap_reachable("已匯出審閱表格。", tap=False)
    path = "/sdcard/Download/Enfold-reviewed-table.csv"
    contents = ui.shell("cat", path)
    if not all(text in contents for text in ("山線文具", "NT$ 850", "2 件", "Accepted")):
        raise RuntimeError("The reviewed CSV did not contain all confirmed columns.")
    (output / "reviewed-table-fixture.csv").write_text(contents, encoding="utf-8")
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    ui.tap_reachable("關閉", direction="up")
    ui.tap_label("搜尋")
    ui.wait_labels("搜尋標題、內文、圖片裡的字", "只搜尋來源文字")
    ui.shell("input", "text", "02.06")
    ui.tap_label("只搜尋來源文字")
    ui.tap_reachable("河岸放映")
    ui.tap_reachable("符合的來源文字", tap=False)
    ui.tap_reachable("UTF-16 範圍：6 到 11（不含終點）", tap=False)
    shots.append(screenshot_overlay(output, "source-search-detail.png", ("符合的來源文字", "UTF-16 範圍：6 到 11（不含終點）")))


def find_privacy_control(tree, tag):
    matching = {}
    for node in ui.find_nodes(tree, ui.PACKAGE):
        if node.get("resource-id", "").rsplit("/", 1)[-1] != tag:
            continue
        bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
        if bounds:
            left, top, right, bottom = map(int, bounds.groups())
            if right > left and bottom > top:
                matching[(left, top, right, bottom)] = node
    if len(matching) == 1:
        coordinates, control = next(iter(matching.items()))
        return control, coordinates
    return None


def assert_trailing_privacy_save(bounds, width, height):
    left, top, right, bottom = bounds
    if not (0.50 * width < left < right <= width and right > 0.80 * width
            and 0.50 * height < top < bottom <= height):
        raise RuntimeError(f"Save is not in the trailing lower action area: {bounds!r}.")


def exercise_privacy_save(output, shots, scale, fixture, zone):
    def open_editor():
        ui.tap_label(fixture)
        ui.wait_labels("關閉", "更多", fixture)
        ui.tap_label("更多")
        ui.tap_label("項目隱私")
        ui.wait_labels("項目隱私", fixture, "個人", "工作")

    def seek_control(tag):
        for turn in range(8):
            tree = ui.snapshot()
            matched = find_privacy_control(tree, tag)
            if matched:
                return matched
            if turn < 7:
                ui.swipe_fraction(0.54, 0.86, 0.54, 0.52, duration=260)
        raise RuntimeError(f"Item privacy control is unreachable: {tag!r}.")

    ui.shell("am", "start", "-W", "-n", ui.ACTIVITY, "-a", "android.intent.action.SEND",
             "-t", "text/plain", "--es", "android.intent.extra.TEXT", fixture)
    ui.wait_labels("收件匣", fixture)
    open_editor()
    action, _ = seek_control("privacy-zone-" + zone)
    if not ui.click_node(action):
        raise RuntimeError("Could not select a different privacy zone.")
    time.sleep(0.45)
    save, bounds = seek_control("privacy-save-action")
    if save.get("enabled") != "true" or save.get("clickable") != "true":
        raise RuntimeError("A changed Item privacy form did not offer an enabled Save.")
    image = ui.adb("exec-out", "screencap", "-p", binary=True)
    width, height = ui.png_dimensions(image)
    assert_trailing_privacy_save(bounds, width, height)
    name = f"item-privacy-trailing-save-{int(scale * 100)}.png"
    (output / name).write_bytes(image)
    shots.append(dict(file=name, pixels=[width, height], bounds=list(bounds), fontScale=scale,
                      sha256=hashlib.sha256(image).hexdigest()))
    if not ui.click_node(save):
        raise RuntimeError("The trailing Item privacy Save could not be tapped.")

    def closed_after_save():
        tree = ui.snapshot()
        return tree if "項目隱私" not in labels(tree) and "關閉" in labels(tree) else None

    ui.poll("Item privacy editor closed after the Save action", closed_after_save, seconds=35)
    ui.tap_label("更多")
    ui.tap_label("項目隱私")
    ui.wait_labels("項目隱私", fixture)
    saved_zone, _ = seek_control("privacy-zone-" + zone)
    if saved_zone.get("selected") != "true" and saved_zone.get("checked") != "true":
        raise RuntimeError(f"Saved privacy zone did not survive reopening the editor: {saved_zone.attrib!r}.")
    unchanged_save, _ = seek_control("privacy-save-action")
    if unchanged_save.get("enabled") != "false":
        raise RuntimeError("A reopened, unchanged Item privacy form must not be savable.")
    (output / f"item-privacy-persisted-{int(scale * 100)}.xml").write_text(
        ET.tostring(ui.snapshot(), encoding="unicode"), encoding="utf-8")
    ui.shell("input", "keyevent", "KEYCODE_BACK")
    ui.tap_reachable("關閉", direction="up")
    ui.wait_labels("收件匣", fixture)


def exercise_official_privacy(output):
    screens = {
        "zh-TW": ("收件匣", "收藏集", "設定", "關於", "隱私政策", "第三方授權", "查看官方隱私權政策"),
        "en": ("Inbox", "Collections", "Settings", "About", "Privacy policy", "Third-party licenses",
               "View the official Privacy Policy"),
        "ja": ("受信トレイ", "コレクション", "設定", "アプリについて", "プライバシーポリシー",
               "サードパーティのライセンス", "公式プライバシーポリシーを開く"),
        "ko": ("받은편지함", "컬렉션", "설정", "정보", "개인정보 처리방침", "서드파티 라이선스",
               "공식 개인정보 처리방침 보기"),
    }
    source = Path(__file__).resolve().parents[1] / "androidApp/src/main/assets/privacy.json"
    policies = json.loads(source.read_text(encoding="utf-8"))
    for locale, (inbox, collections, settings, about, privacy, licenses, official) in screens.items():
        ui.shell("am", "force-stop", ui.PACKAGE)
        ui.shell("cmd", "locale", "set-app-locales", ui.PACKAGE, "--user", "0", "--locales", locale)
        ui.start_app()

        def ready():
            tree = ui.snapshot()
            for node in ui.matching(tree, ("略過",), ui.PACKAGE):
                if ui.click_node(node):
                    return None
            return tree if ui.has_labels(tree, inbox, collections, settings) else None

        ui.poll(f"{locale} Inbox with navigation", ready, seconds=70)
        ui.tap_label(settings)
        open_about_from_dock(about, privacy, licenses)
        ui.tap_label(privacy)
        document = policies[locale]
        ui.wait_labels(document["title"], document["lead"])
        (output / f"official-privacy-{locale}.png").write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))

        # Read every heading, paragraph and link label from the actual native screen.
        # When text is long, Compose exposes the whole semantic value as it enters the viewport.
        expected = {document["title"], document["lead"], document["revised"], official}
        for section in document["sections"]:
            expected.update([section["title"], *section["paragraphs"], *[pair[0] for pair in section.get("links", [])]])
        observed = set()
        for _ in range(21):
            observed.update(labels(ui.snapshot()))
            if expected <= observed:
                break
            ui.swipe_fraction(0.5, 0.77, 0.5, 0.36)
        else:
            raise RuntimeError(f"{locale} policy could not show all text: {sorted(expected - observed)!r}")
        (output / f"official-privacy-{locale}.json").write_text(
            json.dumps(dict(locale=locale, verifiedPolicyElements=len(expected), openedFrom="Settings > About",
                            asset="Bundled offline privacy.json"), ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )
        ui.shell("input", "keyevent", "KEYCODE_BACK")
        ui.wait_labels(about, privacy, licenses)


def review(apk, output, collections_only=False, trailing_actions_only=False, privacy_only=False, with_privacy=False):
    device_guard()
    ui.adb("install", str(apk), timeout=180)
    ui.zh_tw()
    ui.set_orientation("port")
    root = ui.width_dp(ui.config())
    if root is None or not 320 <= root < 600:
        raise RuntimeError(f"Expected a compact AVD, got {root}dp.")
    if privacy_only:
        exercise_official_privacy(output)
        return
    shots = []
    if collections_only or trailing_actions_only:
        ui.theme(False)
        ui.set_font_scale("1.0")
        ui.start_app()

        def inbox_ready():
            tree = ui.snapshot()
            # Onboarding prose mentions all three tabs, but does not expose them as actions.
            for node in ui.matching(tree, ("略過",), ui.PACKAGE):
                if ui.click_node(node):
                    return None
            if {"收件匣", "收藏集", SETTINGS}.issubset(labels(tree)) and ui.where_is_app():
                return tree
            return None

        ui.poll("first-run skip or Inbox navigation", inbox_ready, seconds=80)
        if trailing_actions_only:
            exercise_privacy_save(output, shots, 1.0, "PrivacyFormFixture", "work")
            ui.shell("am", "force-stop", ui.PACKAGE)
            ui.set_font_scale("2.0")
            ui.start_app()
            ui.poll("Inbox at 200 percent font", inbox_ready, seconds=60)
            exercise_privacy_save(output, shots, 2.0, "LargePrivacyFormFixture", "private")
            (output / "trailing-save-verification.json").write_text(
                json.dumps(dict(api=35, displayWidthDp=root, locale="zh-TW", screenshots=shots,
                                scope="Item privacy Save hit bounds and persisted zone"), indent=2) + "\n",
                encoding="utf-8")
            return
        evaluate_collections(output, shots)
        proof = dict(api=35, displayWidthDp=root, locale="zh-TW", screenshots=shots,
                     scope="Collections multi-selection on a disposable portrait phone")
        (output / "collections-verification.json").write_text(
            json.dumps(proof, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        return
    completed = []
    language_enabled = False
    for dark, scale in ((False, 1.0), (True, 1.0), (False, 2.0), (True, 2.0)):
        prefix = f"{'dark' if dark else 'light'}-font{int(scale * 100)}"
        ui.shell("am", "force-stop", ui.PACKAGE)
        ui.theme(dark)
        ui.set_font_scale(str(scale))
        ui.start_app()
        if not dark and scale == 1.0:
            def started():
                tree = ui.snapshot()
                return tree if ui.has_labels(tree, "收好筆記與檔案") or ui.has_labels(tree, "選擇語言") or ui.has_labels(tree, SETTINGS, "收件匣") else None
            initial = ui.poll("initial setup or the Inbox", started, seconds=60)
            language_enabled = ui.has_labels(initial, "選擇語言")
            if ui.has_labels(initial, "收好筆記與檔案") or language_enabled:
                exercise_first_run(output, shots)
                ui.tap_label(SETTINGS)
                open_about_from_dock()
                capture_setup_motion(output, "intro-replay", lambda: ui.tap_reachable("初始畫面啟動介紹"),
                                     ("選擇語言",))
                shots.append(screenshot_overlay(output, "intro-replayed-guide.png", ("選擇語言",)))
                exercise_first_run(output, shots, approve=True)
                ui.tap_label("搜尋")
                empty = ui.wait_labels("搜尋", "目前沒有可搜尋的項目")
                if "擷取" in labels(empty):
                    raise RuntimeError("Empty Search still has an extra Capture button.")
                shots.append(screenshot_overlay(output, "empty-search.png", ("目前沒有可搜尋的項目",)))
                ui.tap_label(BACK)
                ui.wait_labels("收件匣", "收藏集")
        def home():
            tree = ui.snapshot()
            shown = labels(tree)
            if "略過" in shown:
                for node in ui.matching(tree, ("略過",), ui.PACKAGE):
                    if ui.click_node(node):
                        break
                return None
            ready = ui.has_labels(tree, SETTINGS, "收件匣", "收藏集")
            return tree if ready and ui.where_is_app() else None
        ui.poll("Enfold navigation", home, seconds=60)
        ui.tap_label(SETTINGS)
        ui.wait_labels(SETTINGS, ROUTES[0][1])
        shots.append(capture(output, f"{prefix}-index.png", SETTINGS, dark, scale, is_index=True))
        open_about_from_dock()
        shots.append(screenshot_overlay(output, f"{prefix}-about-dock.png", ("隱私政策", "第三方授權")))
        for nested_key, nested_title in ABOUT_CHILDREN:
            ui.tap_reachable(nested_title)
            shots.append(capture(output, f"{prefix}-{nested_key}.png", nested_title, dark, scale))
            ui.tap_label(BACK, seconds=20)
            ui.wait_labels("關於", "隱私政策", "第三方授權")
        ui.shell("input", "keyevent", "KEYCODE_BACK")
        ui.wait_labels(SETTINGS, "備份與匯出")
        for index, (key, title) in enumerate(ROUTES):
            before_trash = settings_dock_identity() if key == "trash" else None
            seek(title)
            shots.append(capture(output, f"{prefix}-{key}.png", title, dark, scale))
            if key == "trash":
                if settings_dock_identity() != before_trash:
                    raise RuntimeError("Trash dock changed the Settings tab, About hit bounds or material tier.")
                if not dark and scale == 1.0:
                    open_about_from_dock()
                    ui.tap_reachable("隱私政策")
                    page("隱私政策")
                    ui.tap_label(BACK)
                    ui.wait_labels("關於", "隱私政策", "第三方授權")
                    ui.shell("input", "keyevent", "KEYCODE_BACK")
                    page(title)
                    if settings_dock_identity() != before_trash:
                        raise RuntimeError("Closing About from Trash did not restore the shared dock.")
            if language_enabled and key == "appearance" and not dark and scale == 1.0:
                ui.tap_reachable("應用程式語言")
                ui.tap_reachable("日本語")
                ui.wait_labels("外観")
                ui.tap_reachable("アプリの言語")
                ui.tap_reachable("繁體中文")
                page("外觀")
                ui.tap_reachable("應用程式語言")
                shots.append(screenshot_overlay(output, "settings-language.png",
                                                ("繁體中文", "日本語", "한국어")))
                ui.shell("input", "keyevent", "KEYCODE_BACK")
                page("外觀")
            # The compact Backup content can fit the entire viewport at 100%.
            # Exercise the real scroll reset where the 200% text forces overflow.
            if key == "backup" and not dark and scale == 2.0:
                top = "匯出加密備份"
                tail = "匯出原始檔案 ZIP"
                def top_position(tree):
                    positions = []
                    for node in ui.matching(tree, (top,), ui.PACKAGE):
                        rect = tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))
                        if len(rect) == 4 and rect[2] > rect[0] and rect[3] > rect[1]:
                            positions.append(rect[1])
                    return min(positions, default=None)

                initial_top = top_position(ui.wait_labels(top))
                if initial_top is None:
                    raise RuntimeError("The first Backup action has no visible bounds.")
                for _ in range(3):
                    ui.swipe_fraction(0.52, 0.76, 0.52, 0.30, duration=300)
                    moved_top = top_position(ui.snapshot())
                    if moved_top is None or moved_top < initial_top - 8:
                        break
                else:
                    raise RuntimeError("The Backup fixture did not travel away from its initial position.")
                ui.tap_reachable(tail, tap=False)
                back_to_index(on_screen=True)
                seek(title)
                reopened_top = top_position(ui.wait_labels(top))
                if reopened_top is None or abs(reopened_top - initial_top) > 8:
                    raise RuntimeError(f"Backup reopened at {reopened_top}, expected {initial_top}.")
                shots.append(screenshot_overlay(output, "settings-backup-reopened-at-top.png", (title, top)))
            if key == "privacy-permissions":
                ui.tap_reachable("保護畫面內容", tap=False)
                reject_preview(ui.snapshot())
            if key == "shortcuts" and not dark and scale == 1.0:
                ui.tap_reachable("只提供擷取捷徑，不會顯示收藏庫內容。", tap=False)
                shots.append(screenshot_overlay(output, "widget-shortcuts.png",
                                                ("只提供擷取捷徑，不會顯示收藏庫內容。",)))
            back_to_index(on_screen=index % 2 == 0)
            completed.append(f"{prefix}-{key}")
        rewind()
        shots.append(capture(output, f"{prefix}-index-returned.png", SETTINGS, dark, scale, is_index=True))
        ui.tap_label("收件匣")
        ui.tap_label("收錄")
        ui.tap_reachable("文字、連結與語音", tap=False)
        shots.append(screenshot_overlay(output, f"{prefix}-capture-actions.png", ("文字、連結與語音",)))
        shown = labels(ui.snapshot())
        if shown.intersection(("儲存聯絡電話", "儲存聯絡資訊")):
            raise RuntimeError("The removed contact capture action is still visible.")
        ui.shell("input", "keyevent", "KEYCODE_BACK")
        ui.wait_labels("收件匣", "收藏集")
        ui.tap_label("收錄")
        ui.tap_label("文字、連結與語音")
        shots.append(screenshot_overlay(output, f"{prefix}-composer.png", ("語音筆記", "取消")))
        ui.tap_label("語音筆記")
        shots.append(screenshot_overlay(output, f"{prefix}-recording-ready.png", ("開始錄音", "取消")))
        if "新增筆記" in labels(ui.snapshot()):
            raise RuntimeError("The text input remained visible under the inline recorder.")
        ui.shell("input", "keyevent", "KEYCODE_BACK")
        ui.wait_labels("語音筆記", "取消")
        ui.tap_label("取消")
        ui.wait_labels("收件匣", "收藏集")
        if not dark and scale == 1.0:
            evaluate_collections(output, shots)
            exercise_detail_layers(output, shots)
            exercise_reminder(output, shots)
            exercise_attachment_review(output)
            check_screen_shortcut(output)
    exercise_live_offline_workflows(output, shots)
    if with_privacy:
        ui.shell("am", "force-stop", ui.PACKAGE)
        ui.theme(False)
        ui.set_font_scale("1.0")
        exercise_official_privacy(output)
    proof = dict(api=35, displayWidthDp=root, locale="zh-TW", completedRoutes=completed, screenshots=shots,
                 build="unsigned release configuration with disposable emulator signature",
                 scope="Synthetic empty phone; navigation only, not device or store approval")
    (output / "screen-verification.json").write_text(json.dumps(proof, indent=2, ensure_ascii=False) + "\n",
                                                      encoding="utf-8")


def main():
    flags = sys.argv[3:]
    if len(sys.argv) < 3 or flags not in ([], ["--collections-only"], ["--trailing-actions-only"], ["--privacy-only"], ["--with-privacy"]):
        raise SystemExit("Usage: capture-settings-release.py EMULATOR_APK OUTPUT_DIRECTORY "
                         "[--collections-only|--trailing-actions-only|--privacy-only|--with-privacy]")
    apk = Path(sys.argv[1]).resolve(strict=True)
    output = Path(sys.argv[2])
    output.mkdir(parents=True, exist_ok=True)
    try:
        review(apk, output, collections_only="--collections-only" in flags,
               trailing_actions_only="--trailing-actions-only" in flags, privacy_only="--privacy-only" in flags,
               with_privacy="--with-privacy" in flags)
    except Exception as error:
        (output / "failure.txt").write_text(f"{error!r}\n", encoding="utf-8")
        try:
            (output / "failure-screen.png").write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))
            tree = ui.raw_snapshot()
            (output / "failure-ui.xml").write_text(ET.tostring(tree, encoding="unicode"), encoding="utf-8")
            focused = ui.shell("dumpsys", "window", "windows")
            focus_lines = [line.strip() for line in focused.splitlines() if "mCurrentFocus=" in line]
            lines = [*focus_lines, f"App accessibility labels: {sorted(labels(tree))!r}"]
            lines.append("About accessibility nodes: " + repr([
                {key: node.get(key) for key in ("text", "content-desc", "resource-id", "enabled", "clickable", "bounds")}
                for node in ui.matching(tree, ("關於",), ui.PACKAGE)
            ]))
            (output / "failure-ui.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")
            print("\n".join(lines), flush=True)
        except Exception as capture_error:
            print(f"Could not capture failing emulator state: {capture_error!r}", flush=True)
        raise


if __name__ == "__main__":
    main()
