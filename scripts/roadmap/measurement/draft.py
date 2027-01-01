"""Synthetic foreground draft recovery on the disposable AVD left by lab.py."""
import json
import re
import subprocess
import sys
import time
from xml.etree import ElementTree as ET

from lab import APP, adb, require, shell

MARKER = "enfoldlab314159"
OPEN = f"am start -W -n {APP}/.MainActivity -a {APP}.action.TEXT_CAPTURE"
DRAFT = "files/text-capture.draft"


def editor(expected):
    for _ in range(4):
        time.sleep(1)
        raw = adb("exec-out", "uiautomator", "dump", "/dev/tty")
        if "<hierarchy" not in raw or "</hierarchy>" not in raw:
            continue
        tree = ET.fromstring(raw[raw.index("<hierarchy"):raw.index("</hierarchy>") + 12])
        for node in tree.iter("node"):
            if (node.get("package") == APP and node.get("class") == "android.widget.EditText"
                    and node.get("text") == expected):
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
                return (x1 + x2) // 2, (y1 + y2) // 2
    raise ValueError("editor")


def run():
    require(adb("emu", "avd", "name").splitlines()[0] == "EnfoldLab")
    require(shell("getprop ro.kernel.qemu") == "1" and shell("getprop sys.boot_completed") == "1")
    require(shell("pm list packages -3") == "package:" + APP)
    files = shell("run-as " + APP + " ls files").splitlines()
    require("inbox" in files and not any(name.startswith("text-capture.draft") for name in files))
    shell(OPEN)
    x, y = editor("")
    shell(f"input tap {x} {y}")
    time.sleep(1)
    shell("input text " + MARKER)
    shell("input keyevent KEYCODE_HOME")
    time.sleep(2)
    require(shell(f"run-as {APP} cat {DRAFT}") == MARKER)
    old = shell("pidof " + APP)
    require(old)
    shell("am force-stop " + APP)
    shell(OPEN)
    editor(MARKER)
    new = shell("pidof " + APP)
    require(new and new != old)
    return {"background_saved": True, "process_changed": True, "editor_restored": True}


if __name__ == "__main__":
    try:
        print(json.dumps(run()))
    except (ValueError, IndexError, ET.ParseError, subprocess.SubprocessError, OSError) as error:
        print(json.dumps({"failed": type(error).__name__}), file=sys.stderr)
        sys.exit(1)
