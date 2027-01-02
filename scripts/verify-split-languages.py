"""Verify the in-app picker against device-targeted splits, not a universal APK."""

import importlib.util
import json
import pathlib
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
(output / "result.txt").write_text(
    "Device-targeted English APK splits switched offline to Japanese, Korean, "
    "Traditional Chinese, back to system language, and from Settings to Korean.\n" + json.dumps(screens, ensure_ascii=False, indent=2) + "\n",
    encoding="utf-8",
)
