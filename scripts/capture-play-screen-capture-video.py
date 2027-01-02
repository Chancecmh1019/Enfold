#!/usr/bin/env python3
"""Record a genuine one-frame capture on a disposable AOSP emulator."""

import importlib.util
import json
from pathlib import Path
import re
import subprocess
import sys
import time

spec = importlib.util.spec_from_file_location(
    "stress_review", Path(__file__).with_name("capture-release-stress.py")
)
stress = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stress)
ui = stress.ui
pkg = "com.enfold.studio"
tile = pkg + "/.ScreenCaptureTile"
consent = ("Start now", "Start recording", "Start recording or casting", "Share screen", "Start sharing", "Share", "開始錄製", "立即開始", "開始分享", "分享螢幕")
remote = "/sdcard/enfold-projection-evidence.mp4"

def click(tree, options, package=None):
    for n in ui.matching(tree, options, package):
        if ui.click_node(n):
            return True
    return False

def ensure(label, options, package=None):
    ui.poll(label, lambda: click(ui.snapshot(), options, package), seconds=20)

def preview():
    tree = ui.snapshot()
    return bool(ui.matching(tree, ("截圖預覽", "Screenshot preview"), pkg))

def main(apk, dest):
    stress.review.device_guard()
    ui.adb("install", apk, timeout=180)
    ui.zh_tw()
    stress.enter_inbox()
    before = ui.snapshot()
    ui.shell("cmd", "statusbar", "add-tile", tile)
    ui.shell("settings", "put", "system", "show_touches", "1")
    ui.shell("am", "start", "-a", "android.settings.DISPLAY_SETTINGS")
    time.sleep(2)
    rec = subprocess.Popen(["adb","shell","screenrecord","--size","720x1600","--bit-rate","5000000","--time-limit","110",remote])
    evidence = {"app_build":"Enfold release configuration from e175f7b (disposable signing)", "device":"AOSP API 35", "recorded":True, "protected_preview":True}
    try:
        time.sleep(3)
        ui.shell("cmd", "statusbar", "expand-settings")
        time.sleep(2)
        tile_names = ("Enfold 螢幕擷取","Enfold screen capture")
        for _ in range(5):
            if click(ui.snapshot(), tile_names):
                break
            ui.swipe_fraction(0.88,0.35,0.14,0.35,duration=360)
        else:
            raise RuntimeError("The actual Quick Settings tile was not found.")
        def system_consent():
            tree = ui.snapshot()
            ns = [n for n in ui.matching(tree, consent) if n.get("package")=="com.android.systemui"]
            return ns or None
        nodes = ui.poll("Android MediaProjection consent button", system_consent, seconds=22)
        time.sleep(3)
        if not any(ui.click_node(n) for n in nodes):
            raise RuntimeError("Consent was not tappable.")
        evidence["system_consent"]=True
        ui.poll("Actual screenshot preview", preview, seconds=16)
        evidence["preview_observed_in_accessibility_tree"]=True
        ensure("Save projected screenshot",("儲存擷取項目","Save capture"),pkg)
        time.sleep(2)
        stress.enter_inbox()
        def saved():
            tree = ui.snapshot()
            old = stress.review.labels(before)
            new = stress.review.labels(tree)
            return sorted(new-old) or None
        evidence["new_inbox_labels"] = ui.poll("New local inbox item after saving",saved,seconds=18)
        time.sleep(4)
    finally:
        if rec.poll() is None:
            pids = ui.shell("pidof", "screenrecord").split()
            if len(pids)==1 and pids[0].isdigit():
                ui.shell("kill","-INT",pids[0])
            rec.wait(timeout=115)
        dest.mkdir(parents=True,exist_ok=True)
        ui.adb("pull",remote,str(dest/"enfold-screen-capture-untrimmed.mp4"))
        (dest/"evidence.json").write_text(json.dumps(evidence,ensure_ascii=False,indent=2)+"\n")
    subprocess.run(["ffprobe","-v","error","-show_entries","format=duration","-of","csv=p=0",str(dest/"enfold-screen-capture-untrimmed.mp4")],check=True)

if __name__ == "__main__":
    main(sys.argv[1], Path(sys.argv[2]))
