#!/usr/bin/env python3
"""Render actual host outputs in a clean AVD without device inference."""
import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import uuid
import zipfile

VIEW_LABELS = {
    "checklist": "待辦清單", "timeline": "時間軸", "table": "表格",
    "map": "心智圖", "cards": "卡片",
}


def views(document):
    sections = [s for s in document["sections"] if s["items"]]
    items = [i for s in sections for i in s["items"]]
    def fact_count(kind):
        return sum(any(f["kind"] == kind for f in i["facts"]) for i in items)
    yield "cards"
    if any(s["h"] == "todo" for s in sections):
        yield "checklist"
    if fact_count("Date") >= 2:
        yield "timeline"
    if (document["type"] == "receipt" and fact_count("Amount") > 0) or fact_count("Amount") >= 2:
        yield "table"
    if len(sections) >= 2 and len(items) >= 4:
        yield "map"


def plan(rows):
    if len({row["variant"] for row in rows}) > 1:
        raise ValueError("Use one explicitly selected eligible variant; do not mix prompts")
    rows = sorted(rows, key=lambda row: row["id"])
    used_ids, used_titles, selected, covered = set(), set(), [], set()

    def add(row, view):
        title = row["document"]["title"]
        used_ids.add(row["id"])
        used_titles.add(title)
        selected.append(dict(row, view=view))
        covered.add(view)

    def available(row):
        return row["id"] not in used_ids and row["document"]["title"] not in used_titles

    capabilities = {row["id"]: set(views(row["document"])) for row in rows}
    nondefault = ("checklist", "timeline", "table", "map")
    ordered = sorted(nondefault, key=lambda view: (sum(view in x for x in capabilities.values()), view))
    for view in ordered:
        for row in rows:
            if available(row) and view in capabilities[row["id"]]:
                add(row, view)
                break
    for row in rows:
        if len(selected) >= 6:
            break
        if available(row):
            add(row, "cards")
    return selected, sorted(set(VIEW_LABELS) - covered)


def write_backup(path, selected):
    records = []
    for index, row in enumerate(selected):
        case_id = row["id"]
        package_id = str(uuid.uuid5(uuid.NAMESPACE_URL, f"https://example.com/enfold/structured-review/{case_id}"))
        row["capture_id"] = package_id
        records.append({
            "id": package_id,
            "kind": "text",
            "title": row["document"]["title"],
            "source": "share",
            "note": "",
            "text": row["source"],
            "name": None, "mime": None, "asset": None,
            # The same reference date as the host benchmark; set the AVD to UTC.
            "created": 1798804800000 - 60000 * index,
            "trashed": False,
            "ocrText": None, "ocrCorrection": None, "ocrPartial": False,
        })
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as backup:
        backup.writestr("manifest.json", json.dumps({"schemaVersion": 3, "recordCount": len(records)}))
        backup.writestr("records.jsonl", "".join(json.dumps(row, ensure_ascii=False) + "\n" for row in records))
        backup.writestr("collections.jsonl", "")
        backup.writestr("collection-items.jsonl", "")


def seed(s, rows):
    path = "no_backup/organizer-jobs"
    s.shell("am", "force-stop", s.PACKAGE)
    s.shell("run-as", s.PACKAGE, "mkdir", "-p", path)
    for row in rows:
        doc = row["document"]
        evidence = [item["text"] for section in doc["sections"] for item in section["items"]]
        job = dict(
            ticket=str(uuid.uuid5(uuid.NAMESPACE_URL, row["capture_id"] + "/render-review")),
            status="done", attempts=1, skipMemory=True, references=0, preferences=0,
            partial=row["partial"], force=False, checked=[],
            draft=dict(title=doc["title"], category="general", evidence=evidence, document=doc),
        )
        target = f'{path}/{row["capture_id"]}.json'
        payload = json.dumps(job, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        remote = f"run-as {s.PACKAGE} sh -c 'cat > {target}'"
        subprocess.run(["adb", "shell", "-T", remote], input=payload, check=True, timeout=30)
        recovered = s.adb("exec-out", "run-as", s.PACKAGE, "cat", target, binary=True)
        if recovered != payload:
            raise RuntimeError(f"Seeded job bytes could not be verified for {row['id']}")


def popup_label(view, document, resource_labels):
    if view == "map":
        return "縮放至全圖", "拖曳可移動畫布"
    if view == "table":
        return "原文項目", "金額"
    if view == "checklist":
        return (next(s["items"][0]["text"] for s in document["sections"] if s["h"] == "todo"),)
    if view == "timeline":
        return (next(f["text"] for s in document["sections"] for i in s["items"]
                     for f in i["facts"] if f["kind"] == "Date"),)
    return (resource_labels.get(document["sections"][0]["h"], document["sections"][0]["h"]),)


def android_capture(args, rows, metadata):
    if not re.fullmatch(r"emulator-\d+", args.serial):
        raise SystemExit("Specify an explicit Android emulator serial (emulator-####)")
    os.environ["ANDROID_SERIAL"] = args.serial
    start = args.repo / "scripts" / "capture-emulator-screenshots.py"
    spec = importlib.util.spec_from_file_location("enfold_review", start)
    s = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(s)
    s.adb("wait-for-device", timeout=200)
    if s.adb("get-serialno") != args.serial or "1" not in {
            s.shell("getprop", "ro.kernel.qemu"), s.shell("getprop", "ro.boot.qemu")}:
        raise RuntimeError("Refusing a non-emulator device")
    if s.shell("pm", "list", "packages", s.PACKAGE):
        raise RuntimeError("App already installed: use a fresh, dedicated emulator with no Enfold data")
    s.ensure_boot_ready()
    s.shell('dumpsys', 'battery', 'unplug')
    s.shell('cmd', 'power', 'set-mode', '1')
    s.poll('matte fallback via power saver', lambda: s.shell('settings', 'get', 'global', 'low_power') == '1')
    metadata['surface'] = 'Matte fallback; AOSP GPU disconnected during glass runs.'
    s.adb("install", str(args.apk), timeout=180)
    s.shell("run-as", s.PACKAGE, "id")
    s.set_font_scale("1.0")
    s.shell("cmd", "alarm", "set-timezone", "UTC")
    s.set_orientation("port")
    s.zh_tw()
    s.theme(args.dark)
    s.ARCHIVE_NAME = "enfold-structured-host-review.zip"
    s.REMOTE_ARCHIVE = f"/sdcard/Download/{s.ARCHIVE_NAME}"
    with tempfile.TemporaryDirectory(prefix="enfold-review-") as directory:
        archive = Path(directory) / s.ARCHIVE_NAME
        write_backup(archive, rows)
        s.shell("mkdir", "-p", "/sdcard/Download")
        s.adb("push", str(archive), s.REMOTE_ARCHIVE)
    s.shell("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", f"file://{s.REMOTE_ARCHIVE}")
    s.start_app()
    s.tap_reachable("略過", exact=False)
    s.wait_labels("收件匣", "設定")
    s.tap_label("設定")
    os.environ["FINAL_ZIP_REVIEW"] = "true"
    s.select_review_archive()
    s.tap_reachable("還原")
    s.tap_label("返回")
    s.tap_label("收件匣")
    s.wait_labels("收件匣")
    seed(s, rows)
    s.shell("rm", "-f", s.REMOTE_ARCHIVE)
    s.start_app()

    root = s.ET.parse(args.repo / "androidApp/src/main/res/values-zh-rTW/organized_doc.xml").getroot()
    headings = {string.attrib["name"].removeprefix("organized_head_"): string.text
                for string in root if string.attrib["name"].startswith("organized_head_")}
    size = s.shell("wm", "size")
    density = s.shell("wm", "density")
    if "Override" in size or "Override" in density:
        raise RuntimeError("Use a native emulator display profile without display overrides")
    metadata.update({"native_size": size, "native_density": density})
    for row in rows:
        document = row["document"]
        capture_title, view = document["title"], row["view"]
        s.wait_labels("收件匣")
        tree = s.snapshot()
        if not s.matching(tree, (capture_title,), s.PACKAGE):
            try:
                s.tap_reachable(capture_title, direction="up", tap=False)
            except RuntimeError:
                pass
        s.tap_reachable(capture_title)
        # Export is a reliable panel marker even for results with no alternate chips.
        s.tap_reachable("匯出 Markdown", tap=False)
        # Once in the panel, locate its view control/content without scrolling the map itself.
        view_label = VIEW_LABELS[view]
        if view != "cards":
            s.tap_reachable(view_label, direction="up", position=0.7)
        target = popup_label(view, document, headings)
        if not s.has_labels(s.snapshot(), *target):
            s.tap_reachable(target[0], direction="down", tap=False, exact=False, position=0.8)
        if view != "cards":
            # Require affirmative view selection, not a false positive from the original text.
            def selected_view():
                nodes = s.matching(s.snapshot(), (view_label,), s.PACKAGE)
                return any(node.get("selected") == "true" or node.get("checked") == "true" for node in nodes)
            s.poll(f"active {view} tab", selected_view, seconds=10)
        result = s.capture(args.output, f"{view}-{row['id']}", (0, 600), "port", *target)
        metadata["captures"].append(dict(result, case=row["id"], model_variant=row["variant"],
            source_log=row["source_log"], view=view, original_fixture_kind=row["original_kind"]))
        write_metadata(args.output, metadata)
        s.shell("input", "keyevent", "KEYCODE_BACK")


def write_metadata(output, metadata):
    (output / "render-metadata.json").write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--rows", required=True, type=Path, help="JSONL from prepare.sh")
    p.add_argument("--output", required=True, type=Path)
    p.add_argument("--repo", type=Path)
    p.add_argument("--apk", type=Path)
    p.add_argument("--serial")
    p.add_argument("--plan-only", action="store_true")
    p.add_argument("--dark", action="store_true")
    args = p.parse_args()
    file = args.rows.read_bytes()
    selected, missing = plan([json.loads(line) for line in file.splitlines() if line.strip()])
    args.output.mkdir(exist_ok=False, parents=True)
    metadata = dict(
        provenance="Synthetic text from benchmark fixtures. Parsed real host model outputs written only to this AVD. Screenshots verify rendering, not Android inference or OCR.",
        source_data_sha256=hashlib.sha256(file).hexdigest(),
        planned=[{k: row[k] for k in ("id", "variant", "view", "source_log")} for row in selected],
        missing_views=missing,
        all_five_views_available=len(missing) == 0,
        six_distinct_cases=len(selected) >= 6,
        captures=[],
        status="planned",
    )
    write_metadata(args.output, metadata)
    print(f"Planned {len(selected)} distinct cases; uncovered views: {', '.join(missing) or 'none'}")
    if args.plan_only:
        return
    if not args.repo or not args.serial or not args.apk or not selected:
        p.error("Rendering requires --repo, --apk, --serial, and non-empty eligible rows")
    args.repo = args.repo.resolve(strict=True)
    args.apk = args.apk.resolve(strict=True)
    metadata["apk_sha256"] = hashlib.sha256(args.apk.read_bytes()).hexdigest()
    try:
        android_capture(args, selected, metadata)
    except Exception as error:
        metadata.update(status="blocked", failure=str(error))
        write_metadata(args.output, metadata)
        raise
    finally:
        write_metadata(args.output, metadata)
    metadata.update(status="captured" if len(selected) >= 6 and not missing else "partial")
    write_metadata(args.output, metadata)


if __name__ == "__main__":
    main()
