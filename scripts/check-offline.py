"""Host checks for a clean workstation with no active Android device."""
import hashlib
import json
from pathlib import Path
import re
import runpy
import tempfile
import xml.etree.ElementTree as xml
import zipfile

root = Path(__file__).resolve().parents[1]
src = root / "androidApp/src/main"
manifest = xml.parse(src / "AndroidManifest.xml")
android = "{http://schemas.android.com/apk/res/android}"
for permission in manifest.findall("uses-permission"):
    if permission.get(android + "name") not in {
        "android.permission.RECORD_AUDIO", "android.permission.FOREGROUND_SERVICE",
        "android.permission.FOREGROUND_SERVICE_MICROPHONE", "android.permission.POST_NOTIFICATIONS",
        "android.permission.RECEIVE_BOOT_COMPLETED",
        "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION"
    }:
        assert permission.get("{http://schemas.android.com/tools}node") == "remove", permission.attrib

# Only manual item controls and a directly authored capture note may create a reminder.
# Source/OCR/generated text and untouched shared captions must never act as commands.
kotlin = src / "java/com/enfold/studio"
assert not any("ReminderRequest.parse(" in path.read_text(encoding="utf-8")
               for path in kotlin.rglob("*.kt"))
assert {path.name for path in kotlin.rglob("*.kt")
        if "ReminderRequest.fromCaptureNote(" in path.read_text(encoding="utf-8")} == {"ScreenCaptureActivity.kt"}
assert {path.name for path in kotlin.rglob("*.kt")
        if "service.schedule(" in path.read_text(encoding="utf-8")} == {"ReminderUi.kt", "ScreenCaptureActivity.kt"}
review = (kotlin / "ScreenCaptureActivity.kt").read_text(encoding="utf-8")
assert "ReminderRequest.fromCaptureNote(note, importedNote, clock)" in review
assert review.index("sharedCaptureStore(app).captureAndReturn(") < review.index("service.schedule(saved.id, reminder.dueAt)")
reminder_ui = (kotlin / "ReminderUi.kt").read_text(encoding="utf-8")
assert "OutlinedTextField" not in reminder_ui
detail = (kotlin / "EnfoldDetail.kt").read_text(encoding="utf-8")
assert "DetailReminderDialog(row)" in detail and "DetailAction(R.string.reminder_setup_title" in detail
assert not any(re.search(r"ContactsContract|ContactCaptureDialog|R\.string\.capture_add_contact",
                         path.read_text(encoding="utf-8")) for path in kotlin.rglob("*.kt"))
assert not (src / "res/drawable/ic_capture_contact.xml").exists()
requested_permissions = {node.attrib[android + "name"] for node in manifest.findall("uses-permission")
                         if node.get("{http://schemas.android.com/tools}node") != "remove"}
assert {"android.permission.POST_NOTIFICATIONS", "android.permission.RECEIVE_BOOT_COMPLETED"} <= requested_permissions
assert not {"android.permission.SCHEDULE_EXACT_ALARM", "android.permission.USE_EXACT_ALARM"} & requested_permissions
receivers = {receiver.attrib[android + "name"]: receiver
             for receiver in manifest.getroot().find("application").findall("receiver")}
assert receivers[".ReminderAlarmReceiver"].get(android + "exported") == "false"
assert receivers[".ReminderAlarmReceiver"].find("intent-filter") is None
assert receivers[".ReminderRecoveryReceiver"].get(android + "exported") == "false"


def strings(directory):
    table = {}
    for element in (e for path in (src / "res" / directory).glob("*.xml")
                    for e in xml.parse(path).getroot() if e.tag in ("string", "plurals")):
        key = (element.tag, element.get("name"))
        assert key not in table, key
        table[key] = set(re.findall(r"%[0-9]+\$[ds]", "".join(element.itertext())))
    return table


base = strings("values")
local = strings("values-zh-rTW")
assert base == local, [k for k in base.keys() | local.keys() if base.get(k) != local.get(k)]
removed_controls = {
    "attach_voice_note", "focus_title", "focus_rule", "focus_hour", "focus_enable",
    "focus_preview", "focus_digest", "focus_history",
}
assert not removed_controls.intersection(name for _, name in base)
assert not list((src / "java").rglob("Compare.kt")), "The retired capture comparison must not return"

for path in (src / "java").rglob("*.kt"):
    for label in re.findall(r"(?<!android\.)\bR.string\.(\w+)", path.read_text(encoding="utf8")):
        assert ("string", label) in base, (path, label)
fixture = runpy.run_path(str(root / "scripts/capture-emulator-screenshots.py"))
with tempfile.TemporaryDirectory() as directory:
    path = Path(directory) / "original.zip"
    fixture["write_review_backup"](path)
    with zipfile.ZipFile(path) as z:
        rows = [json.loads(line) for line in z.read("records.jsonl").splitlines()]
        assert len({r["id"] for r in rows}) == len(rows) >= 12
        assert max(r["created"] for r in rows) - min(r["created"] for r in rows) >= 172800000
        assert any(not r["title"] for r in rows)
        for row in rows:
            if row["asset"]:
                assert hashlib.sha256(z.read("assets/" + row["asset"])).hexdigest() == row["asset"]
print(f"Checked source permissions, {len(base)} localized resources and {len(rows)} synthetic records.")
