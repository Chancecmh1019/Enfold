#!/usr/bin/env python3
"""Capture actual store-review states on a native Pixel C profile with synthetic data only."""

import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import traceback

from PIL import Image

spec = importlib.util.spec_from_file_location(
    "emulator_review", Path(__file__).with_name("capture-emulator-screenshots.py"),
)
ui = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ui)

HOME = "收件匣"
COLLECTIONS = "收藏集"
SETTINGS = "設定"
HEADINGS = (
    ("backup", "備份與匯出"), ("storage", "儲存空間"),
    ("trash", "垃圾桶"), ("recognition", "擷取與辨識"),
    ("shortcuts", "小工具與捷徑"), ("appearance", "外觀"),
    ("privacy", "隱私與權限"),
)
DETAILS = (
    ("ticket", ui.IMAGE_TITLE), ("poster", "河岸放映"), ("note", "週六的行李"),
    ("chat", "北門集合"), ("link", ui.LINK_TITLE), ("pdf", ui.PDF_TITLE),
    ("long-document", ui.TEXT_TITLE),
)


def route(label):
    """Select the exposed rail action, not a decorative copy of its label."""
    def action():
        matching = ui.matching(ui.snapshot(), (label,), ui.PACKAGE)
        return next((node for node in matching if node.get("clickable") == "true"), None)

    chosen = ui.poll(f"rail action {label}", action, seconds=18)
    if not ui.click_node(chosen):
        raise RuntimeError(f"Could not select {label}.")


def close_detail():
    tree = ui.snapshot()
    hits = ui.matching(tree, ("關閉",), ui.PACKAGE)
    if hits:
        ui.click_node(hits[0])
        ui.poll("detail closed", lambda: not ui.has_labels(ui.snapshot(), "關閉"), seconds=14)


def ready():
    """Skip first-run options without granting Android permissions."""
    nav = {HOME, COLLECTIONS, SETTINGS}
    def probe():
        tree = ui.snapshot()
        values = {field for node in ui.find_nodes(tree, ui.PACKAGE) for field in ui.labels_of(node)}
        if nav <= values:
            return tree
        for label in ("略過", "下一步", "進入收件匣", "開始"):
            for node in ui.matching(tree, (label,), ui.PACKAGE):
                if ui.click_node(node):
                    return None
        return None
    return ui.poll("Library navigation", probe, seconds=70)


def main(apk, out, orientation):
    out.mkdir(parents=True, exist_ok=True)
    raw = out / "capture-sources"
    clean = out / "bar-free"
    raw.mkdir(exist_ok=True)
    clean.mkdir(exist_ok=True)
    ui.adb("wait-for-device")
    if not ui.adb("get-serialno").startswith("emulator-") or "1" not in {
        ui.shell("getprop", "ro.kernel.qemu"), ui.shell("getprop", "ro.boot.qemu")
    }:
        raise RuntimeError("A disposable Android emulator is required.")
    ui.ensure_boot_ready()
    ui.adb("install", "-r", apk, timeout=180)
    ui.shell("settings", "put", "system", "accelerometer_rotation", "0")
    ui.set_font_scale("1.0")
    ui.set_orientation(orientation)
    ui.zh_tw()
    density = ui.shell("wm", "density")
    size = ui.shell("wm", "size")
    if "Override" in density + size:
        raise RuntimeError(f"Expected native tablet dimensions, got {size}, {density}.")
    records = []
    errors = []
    digests = set()

    def persist():
        (out / "evidence.json").write_text(json.dumps({
            "commit": os.environ.get("GITHUB_SHA", ""),
            "profile": "Pixel C AOSP API 35; native display, no size or density override",
            "orientation": orientation, "physical_size": size, "physical_density": density,
            "configuration": ui.config(), "locale": "zh-TW", "failures": errors,
            "captures": records, "unique_count": len(digests),
        }, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    def shot(name, *labels):
        info = ui.capture(raw, name, (670, 5000), orientation, *labels)
        source = raw / (name + ".png")
        with Image.open(source) as image:
            width, height = image.size
            # Pixel C is 2x density. The fixed conservatively measured crop keeps the app rail.
            box = (0, 72, width, height - 132)
            result = image.convert("RGB").crop(box)
            fingerprint = hashlib.sha256(result.tobytes()).hexdigest()
            if fingerprint in digests:
                source.unlink()
                return
            digests.add(fingerprint)
            target = clean / (name + ".png")
            result.save(target, optimize=True)
            record = dict(info) if isinstance(info, dict) else {"capture": name}
            record.update(file=target.name, required_labels=labels,
                          original_pixels=[width, height], crop=box, output_pixels=result.size,
                          source_sha256=hashlib.sha256(source.read_bytes()).hexdigest(),
                          output_sha256=hashlib.sha256(target.read_bytes()).hexdigest())
            records.append(record)
        persist()

    def back():
        ui.shell("input", "keyevent", "KEYCODE_BACK")

    def restart():
        ui.shell("am", "force-stop", ui.PACKAGE)
        ui.start_app()
        ready()

    def attempt(name, callback):
        try:
            callback()
        except Exception as error:
            errors.append({"state": name, "error": str(error)})
            print(f"Capture state unavailable: {name}: {error}", flush=True)

    def intro_walk():
        labels = [
            ("language", "選擇語言"), ("welcome", "收好筆記與檔案"),
            ("capture", "擷取與收納"), ("permissions", "權限與存取"),
            ("appearance", "外觀"), ("models", "智慧模型"),
            ("restore", "從備份還原"), ("ready", "收件匣準備好了"),
        ]
        last = ""
        for _ in range(20):
            tree = ui.snapshot()
            for key, title in labels:
                if ui.has_labels(tree, title) and key != last:
                    shot(f"first-run-{key}", title)
                    last = key
                    break
            if ui.has_labels(tree, HOME, COLLECTIONS, SETTINGS):
                return
            for label in ("下一步", "略過", "進入收件匣", "開始"):
                candidates = ui.matching(tree, (label,), ui.PACKAGE)
                if any(ui.click_node(node) for node in candidates):
                    break
        ready()

    ui.theme(False)
    ui.start_app()
    attempt("first-run", intro_walk)
    ready()
    shot("empty-inbox", HOME)
    ui.prepare_review_fixture()
    route(SETTINGS)
    ui.select_review_archive(wait_all_labels=False)
    shot("backup-restore-preview", "還原預覽")
    ui.tap_reachable("還原")
    ui.wait_labels("備份與匯出", "匯入備份")
    route(HOME)
    ui.tap_reachable(ui.IMAGE_TITLE, direction="up", tap=False)

    for dark in (False, True):
        ui.theme(dark)
        restart()
        prefix = "dark" if dark else "light"

        def discover():
            route(HOME)
            close_detail()
            shot(f"{prefix}-inbox", HOME, ui.IMAGE_TITLE)
            ui.tap_label("搜尋", seconds=12)
            shot(f"{prefix}-search", "只搜尋來源文字")
            back()

        attempt(f"{prefix}-inbox-search", discover)

        def detail(key, title):
            route(HOME)
            close_detail()
            ui.tap_reachable(title)
            shot(f"{prefix}-detail-{key}", title)
            close_detail()

        for key, title in DETAILS:
            attempt(f"{prefix}-detail-{key}", lambda k=key, t=title: detail(k, t))

        def collections():
            route(COLLECTIONS)
            shot(f"{prefix}-collections", ui.COLLECTION_TITLE)
            ui.tap_reachable(ui.COLLECTION_TITLE)
            shot(f"{prefix}-collection-items", ui.COLLECTION_TITLE, ui.IMAGE_TITLE)
            route(HOME)

        attempt(f"{prefix}-collections", collections)

        def capture_flow():
            route(HOME)
            close_detail()
            ui.tap_label("收錄", seconds=15)
            shot(f"{prefix}-capture-menu", "文字、連結與語音")
            ui.tap_reachable("文字、連結與語音")
            shot(f"{prefix}-composer", "語音筆記", "取消")
            ui.tap_label("語音筆記", seconds=15)
            shot(f"{prefix}-recorder", "開始錄音", "取消")
            restart()

        attempt(f"{prefix}-capture-flow", capture_flow)
        restart()

        def setting(key, title):
            route(SETTINGS)
            ui.tap_reachable(title)
            shot(f"{prefix}-settings-{key}", title)
            back()
            ui.wait_labels(SETTINGS, "備份與匯出")

        route(SETTINGS)
        shot(f"{prefix}-settings", SETTINGS, "備份與匯出")
        for key, title in HEADINGS:
            attempt(f"{prefix}-settings-{key}", lambda k=key, t=title: setting(k, t))
            if not ui.has_labels(ui.snapshot(), SETTINGS, "備份與匯出"):
                restart()

    persist()
    if len(digests) < 29:
        raise RuntimeError(f"Expected at least 29 distinct app captures; got {len(digests)}.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk")
    parser.add_argument("output", type=Path)
    parser.add_argument("--orientation", choices=("land", "port"), default="land")
    args = parser.parse_args()
    try:
        main(args.apk, args.output, args.orientation)
    except Exception:
        (args.output / "failure.txt").write_text(traceback.format_exc(), encoding="utf-8")
        raise
