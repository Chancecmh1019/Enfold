"""Verify the in-app picker against device-targeted splits, not a universal APK."""

import importlib.util
import json
import pathlib
import re
import sys

script = pathlib.Path(__file__).with_name("capture-settings-release.py")
spec = importlib.util.spec_from_file_location("enfold_settings_review", script)
review = importlib.util.module_from_spec(spec)
spec.loader.exec_module(review)
ui = review.ui

bundletool, apks, output = map(pathlib.Path, sys.argv[1:4])
output.mkdir(parents=True, exist_ok=True)
review.device_guard()
import subprocess
subprocess.run(
    ["java", "-jar", str(bundletool), "install-apks", "--apks", str(apks)],
    timeout=180, check=True,
)
ui.shell("svc", "wifi", "disable")
ui.shell("svc", "data", "disable")
ui.set_orientation("port")
ui.theme(False)
ui.set_font_scale("1.0")
ui.start_app()
ui.wait_labels("Choose a language", *review.LANGUAGE_LABELS)
screens = []
ui.tap_label("繁體中文")
ui.wait_labels("選擇語言", *review.LANGUAGE_LABELS)
review.exercise_first_run(output, screens)
ui.tap_label(review.SETTINGS)
ui.tap_reachable("外觀")
ui.tap_reachable("應用程式語言")
ui.tap_reachable("한국어")
ui.wait_labels("모양")
screens.append(review.screenshot_overlay(output, "settings-korean-offline.png", ("모양",)))
# Check the same four-button detail surface for every UI locale, without
# changing the connected widths or using a universal APK.
fixture = "Compact action sample"
ui.shell("cmd", "locale", "set-app-locales", ui.PACKAGE, "--user", "0", "--locales", "zh-TW")
ui.shell("am", "force-stop", ui.PACKAGE)
ui.start_app()
ui.wait_labels("收件匣", "收藏集")
ui.shell("am", "start", "-W", "-n", ui.ACTIVITY, "-a", "android.intent.action.SEND",
         "-t", "text/plain", "--es", "android.intent.extra.TEXT", fixture)
ui.wait_labels("收件匣", fixture)
for locale, inbox in [("zh-TW", "收件匣"), ("en", "Inbox"), ("ja", "受信トレイ"), ("ko", "받은편지함")]:
    ui.shell("cmd", "locale", "set-app-locales", ui.PACKAGE, "--user", "0", "--locales", locale)
    ui.shell("am", "force-stop", ui.PACKAGE)
    ui.start_app()
    first = ui.wait_labels(inbox)
    if fixture not in review.labels(first):
        ui.tap_label(inbox)
    ui.wait_labels(inbox, fixture)
    ui.tap_label(fixture)

    def compact_actions():
        bounds = {}
        for node in ui.find_nodes(ui.snapshot(), ui.PACKAGE):
            tag = node.get("resource-id", "").rsplit("/", 1)[-1]
            if tag.startswith("enfold-detail-action-"):
                rect = tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))
                if len(rect) == 4 and rect[2] > rect[0] and rect[3] > rect[1]:
                    bounds[tag] = rect
        return sorted(bounds.values()) if len(bounds) == 4 else None

    boxes = ui.poll(f"{locale} four visible detail actions", compact_actions, seconds=25)
    assert max(b[1] for b in boxes) - min(b[1] for b in boxes) <= 2, (locale, boxes)
    assert max(b[3] for b in boxes) - min(b[3] for b in boxes) <= 2, (locale, boxes)
    (output / f"detail-actions-{locale}.png").write_bytes(ui.adb("exec-out", "screencap", "-p", binary=True))
(output / "result.txt").write_text(
    "Device-targeted English APK splits switched offline to Japanese, Korean, "
    "Traditional Chinese, back to system language, and from Settings to Korean.\n" + json.dumps(screens, ensure_ascii=False, indent=2) + "\n",
    encoding="utf-8",
)
