#!/usr/bin/env python3
"""Verify exported encrypted backup survives a normal uninstall on a disposable AVD."""

import hashlib
import importlib.util
import io
import json
import os
from pathlib import Path
import secrets
import sys
import tempfile
import zipfile

spec = importlib.util.spec_from_file_location(
    "stress_review", Path(__file__).with_name("capture-release-stress.py")
)
stress = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stress)
review = stress.review
ui = review.ui

ATTACHMENT = "reinstall-attachment-fixture.txt"
BODY = "Reinstall exercise original attachment bytes. 保留原始內容。"
NOTE = "Reinstall exercise annotation"
PLAIN = "Reinstall exercise standalone note"
ARCHIVE = "Enfold-backup.enfold"
EMPTY = "收件匣目前沒有項目"


def checkpoint(message):
    print(message, flush=True)


def install(apk):
    ui.adb("install", str(apk), timeout=180)
    ui.zh_tw()
    stress.enter_inbox()


def picker_select(name):
    def choose():
        tree = ui.snapshot()
        # DocumentsUI exposes a separate "Preview the file <name>" action.
        # Click only the actual filename, not the similarly named preview.
        nodes = [n for n in ui.find_nodes(tree, None) if n.get("text") == name
                 and n.get("package", "").endswith(".documentsui")]
        if any(ui.click_node(n) for n in nodes):
            return True
        roots = ui.matching(tree, ("Show roots", "Open navigation drawer", "顯示根目錄", "開啟導覽匣"), exact=False)
        if any(ui.click_node(n) for n in roots):
            candidates = ui.poll("Downloads root", lambda: ui.matching(ui.snapshot(), ("Downloads", "下載")), seconds=20)
            if not any(ui.click_node(n) for n in candidates):
                raise RuntimeError("Could not choose Downloads.")
        return False

    ui.poll(f"selecting synthetic {name} from Android's document picker", choose, seconds=55)


def backup_settings():
    ui.tap_label("設定")
    ui.tap_reachable("備份與匯出")


def enter_password(index, value):
    def fields():
        return [node for node in ui.find_nodes(ui.snapshot(), ui.PACKAGE)
                if node.get("class", "").endswith("EditText")]

    edit = ui.poll("visible backup password field", lambda: fields()[index:index + 1], seconds=30)[0]
    if not ui.click_node(edit):
        raise RuntimeError("Password input was not tappable.")
    ui.shell("input", "text", value)
    # Hide only an actually displayed keyboard; Back would otherwise dismiss the sheet.
    if "mInputShown=true" in ui.shell("dumpsys", "input_method"):
        ui.shell("input", "keyevent", "KEYCODE_BACK")


def click_button(label):
    def candidates():
        tree = ui.snapshot()
        matching = ui.matching(tree, (label,), ui.PACKAGE)
        matches = set(matching)
        controls = [node for node in ui.find_nodes(tree, ui.PACKAGE)
                    if node.get("clickable") == "true" and node.get("enabled") == "true"
                    and any(child in matches for child in node.iter("node"))]
        # Android may expose the button's caption as a child, rather than on its
        # actionable parent. At most one enabled control is expected in this sheet.
        return controls if len(controls) == 1 else []

    for _ in range(4):
        nodes = candidates()
        if any(ui.click_node(n) for n in nodes):
            return
        ui.swipe_fraction(0.5, 0.76, 0.5, 0.45, duration=260)
    # If this exported-release build flattens text and button semantics into
    # separate peers, tap the lower caption, not the identically named heading.
    tree = ui.snapshot()
    labels = [n for n in ui.matching(tree, (label,), ui.PACKAGE)
              if n.get("enabled") == "true" and n.get("bounds")]
    if len(labels) != 2 or not ui.click_node(labels[-1]):
        raise RuntimeError(f"No enabled app button for {label!r}.")


def accept_system_save():
    def save_control():
        return [n for n in ui.find_nodes(ui.snapshot(), None)
                if n.get("package", "").endswith(".documentsui") and n.get("enabled") == "true"
                and (n.get("resource-id", "") == "android:id/button1"
                     or {v.casefold() for v in ui.labels_of(n)}.intersection(("save", "儲存")))]

    ui.poll("Android save dialog", save_control, seconds=45)
    tree = ui.snapshot()
    downloads = any(n.get("resource-id", "").endswith(":id/breadcrumb_text")
                    for n in ui.matching(tree, ("Downloads", "下載")))
    if not downloads:
        roots = ui.matching(tree, ("Show roots", "Open navigation drawer", "顯示根目錄", "開啟導覽匣"), exact=False)
        if not any(ui.click_node(n) for n in roots):
            raise RuntimeError("Could not expose Android's Downloads document provider.")
        candidates = ui.poll("Downloads provider", lambda: ui.matching(ui.snapshot(), ("Downloads", "下載")), seconds=20)
        if not any(ui.click_node(n) for n in candidates):
            raise RuntimeError("Could not open Android's Downloads document provider.")
    if not any(ui.click_node(n) for n in ui.poll("enabled system Save", save_control, seconds=30)):
        raise RuntimeError("Could not save the synthetic archive.")
    ui.poll("return from Android's file picker", ui.where_is_app)
    ui.wait_labels("已匯出備份。")


def read_download(name):
    return ui.adb("exec-out", "cat", f"/sdcard/Download/{name}", binary=True)


def run(apk, output):
    review.device_guard()
    ui.set_orientation("port")
    ui.theme(False)
    ui.set_font_scale("1.0")
    ui.shell("cmd", "connectivity", "airplane-mode", "enable")
    ui.shell("svc", "wifi", "disable")
    ui.shell("svc", "data", "disable")
    if ui.shell("settings", "get", "global", "airplane_mode_on") != "1":
        raise RuntimeError("The test AVD is not offline.")
    install(apk)
    ui.wait_labels(EMPTY)
    stress.deliver_text(PLAIN)
    stress.wait_for_tail(PLAIN)

    external = f"/sdcard/Download/{ATTACHMENT}"
    with tempfile.TemporaryDirectory() as directory:
        path = Path(directory) / ATTACHMENT
        path.write_bytes(BODY.encode())
        ui.adb("push", str(path), external)
    ui.shell("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
             "-d", f"file://{external}")
    ui.tap_label("收錄")
    ui.tap_reachable("PDF 與文字檔")
    picker_select(ATTACHMENT)
    ui.wait_labels(BODY, "輸入文字", "儲存擷取項目")
    ui.tap_label("輸入文字")
    ui.shell("input", "text", NOTE.replace(" ", "%s"))
    ui.tap_reachable("儲存擷取項目")
    ui.wait_labels("收件匣", NOTE)
    checkpoint("Seeded one shared text and one imported attachment with separate annotation.")

    backup_settings()
    title = "匯出加密備份"
    ui.tap_reachable(title)
    ui.wait_labels("備份密碼", "確認密碼")
    passphrase = "Fixture" + secrets.token_hex(10)
    enter_password(0, passphrase)
    enter_password(1, passphrase)
    click_button(title)
    accept_system_save()
    encrypted = read_download(ARCHIVE)
    if not encrypted.startswith(b"ENFOLDBK") or len(encrypted) <= 32 or zipfile.is_zipfile(io.BytesIO(encrypted)):
        raise RuntimeError("The exported file is not an Enfold encrypted envelope.")
    for marker in (PLAIN, BODY, NOTE, ATTACHMENT, passphrase):
        if marker.encode() in encrypted:
            raise RuntimeError("A synthetic secret appeared as plaintext in the exported envelope.")
    digest = hashlib.sha256(encrypted).hexdigest()
    checkpoint("Encrypted backup exported; envelope and plaintext-absence checks passed.")

    ui.shell("rm", "-f", external)
    if ui.adb("uninstall", ui.PACKAGE, timeout=120) != "Success":
        raise RuntimeError("The ordinary uninstall did not complete.")
    if ui.shell("pm", "list", "packages", ui.PACKAGE):
        raise RuntimeError("The package is still installed.")
    if hashlib.sha256(read_download(ARCHIVE)).hexdigest() != digest:
        raise RuntimeError("The public Downloads backup changed or was lost during uninstall.")
    install(apk)
    before = ui.wait_labels(EMPTY)
    if {PLAIN, NOTE, BODY} & review.labels(before):
        raise RuntimeError("The reinstalled app still has data before explicit restore.")
    checkpoint("Ordinary uninstall removed app data; Downloads copy survived byte-for-byte.")

    backup_settings()
    ui.tap_reachable("匯入備份")
    picker_select(ARCHIVE)
    ui.wait_labels("備份密碼", "解鎖備份")
    enter_password(0, "WrongLocalFixturePassword")
    click_button("解鎖備份")
    ui.wait_labels("密碼不正確，或備份已損壞或遭修改。未匯入任何資料。")
    if "還原預覽" in review.labels(ui.snapshot()):
        raise RuntimeError("An invalid password exposed a restore preview.")
    ui.tap_reachable("取消")
    ui.wait_labels("備份與匯出", "匯入備份")
    ui.tap_label("收件匣")
    ui.wait_labels(EMPTY)
    checkpoint("Wrong password was rejected and the Inbox remained empty.")

    backup_settings()
    ui.tap_reachable("匯入備份")
    picker_select(ARCHIVE)
    ui.wait_labels("備份密碼", "解鎖備份")
    enter_password(0, passphrase)
    click_button("解鎖備份")
    ui.wait_labels("還原預覽")
    ui.tap_reachable("還原")
    ui.wait_labels("備份與匯出", "匯入備份")
    ui.tap_label("收件匣")
    ui.wait_labels(PLAIN, NOTE)
    review.open_recent_inbox_capture(NOTE, detail_label=BODY)
    ui.tap_reachable(NOTE, tap=False)
    ui.tap_reachable("關閉", direction="up")
    ui.wait_labels(PLAIN, NOTE)
    checkpoint("Correct passphrase restored the shared note, attachment and annotation in the actual UI.")

    plain_zip = stress.export_backup()
    with zipfile.ZipFile(io.BytesIO(plain_zip)) as archive:
        rows = [json.loads(line) for line in archive.read("records.jsonl").splitlines()]
        kind_text = [row for row in rows if row["kind"] == "text"]
        kind_file = [row for row in rows if row["name"] == ATTACHMENT]
        if len(rows) != 2 or len(kind_text) != 1 or kind_text[0]["text"] != PLAIN or len(kind_file) != 1:
            raise RuntimeError("The restored archive does not contain the two expected records.")
        if kind_file[0]["note"] != NOTE or archive.read(f"assets/{kind_file[0]['asset']}") != BODY.encode():
            raise RuntimeError("Restored attachment bytes or annotation differ from their original.")
    report = dict(status="pass", api=35, sourceCommit=os.getenv("GITHUB_SHA"), normalUninstall=True,
                  freshInboxEmpty=True, encryptedDownloadsBackupSurvived=True, wrongPasswordRejected=True,
                  originalAttachmentRemovedBeforeRestore=True, encryptedBackupBytes=len(encrypted),
                  restoredCaptures=len(rows), originalAttachmentBytesMatch=True, companionNoteExact=True)
    output.mkdir(parents=True, exist_ok=True)
    (output / "encrypted-backup-reinstall.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, sort_keys=True), flush=True)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("usage: capture-encrypted-backup-reinstall.py RELEASE_APK OUTPUT_DIRECTORY")
    try:
        run(Path(sys.argv[1]), Path(sys.argv[2]))
    except Exception:
        try:
            print("Final window:", [line.strip() for line in ui.shell("dumpsys", "window").splitlines()
                                    if "mCurrentFocus=" in line], flush=True)
            for node in ui.find_nodes(ui.snapshot(), None):
                if node.get("password") == "true":
                    print("Final password field:", node.get("class"), node.get("focused"),
                          node.get("bounds"), "maskedLength", len(node.get("text", "")), flush=True)
                elif any(ui.labels_of(node)):
                    print("Final UI:", node.get("package"), node.get("resource-id"),
                          ui.labels_of(node), node.get("enabled"), node.get("clickable"),
                          node.get("bounds"), flush=True)
        except Exception as diagnostic:
            print(f"Window diagnostics unavailable: {diagnostic!r}", flush=True)
        raise
