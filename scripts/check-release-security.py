#!/usr/bin/env python3
"""Verify the security contract of an Enfold release APK or base AAB manifest."""

import argparse
from pathlib import Path
from xml.etree import ElementTree as ET

APP = "com.enfold.studio"
ANDROID = "{http://schemas.android.com/apk/res/android}"
COMMON_PERMISSIONS = frozenset({
    "android.permission.RECORD_AUDIO",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.RECEIVE_BOOT_COMPLETED",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION",
    APP + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
})
TILE_PERMISSION = "android.permission.BIND_QUICK_SETTINGS_TILE"
EXPORTED_REQUIRED = {
    ("activity", APP + ".MainActivity"): None,
    ("activity-alias", APP + ".ScreenCaptureShortcut"): None,
    ("service", APP + ".ScreenCaptureTile"): TILE_PERMISSION,
    ("service", APP + ".OrganizerJobService"): "android.permission.BIND_JOB_SERVICE",
    ("service", APP + ".TextCaptureTile"): TILE_PERMISSION,
}
EXPORTED_OPTIONAL = {
    ("receiver", "androidx.profileinstaller.ProfileInstallReceiver"): "android.permission.DUMP",
}
PRIVATE_PROVIDERS = {
    APP + ".CameraOutputProvider": APP + ".camera-output",
    APP + ".CaptureShareProvider": APP + ".capture-share",
}
PLAY_EXTRACTION_SERVICE = "com.google.android.play.core.assetpacks.AssetPackExtractionService"
PLAY_FOREGROUND_SERVICE = "com.google.android.play.core.assetpacks.ExtractionForegroundService"
PLAY_SESSION_RECEIVER = "com.google.android.play.core.assetpacks.SessionStateBroadcastReceiver"
PLAY_WORK_JOB = "androidx.work.impl.background.systemjob.SystemJobService"
PLAY_WORK_DIAGNOSTICS = "androidx.work.impl.diagnostics.DiagnosticsReceiver"
PLAY_EXPORTS = {
    ("service", PLAY_EXTRACTION_SERVICE): None,
    ("receiver", PLAY_SESSION_RECEIVER): "android.permission.INSTALL_PACKAGES",
    ("service", PLAY_WORK_JOB): "android.permission.BIND_JOB_SERVICE",
    ("receiver", PLAY_WORK_DIAGNOSTICS): "android.permission.DUMP",
}
COMPONENT_TAGS = frozenset(("activity", "activity-alias", "service", "receiver", "provider"))


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def attr(element, name):
    return element.get(ANDROID + name)


def component_name(name):
    require(bool(name), "Component without a name")
    if name.startswith("."):
        return APP + name
    return name if "." in name else APP + "." + name


def expected_permissions(mode):
    extra = set()
    if mode in ("sideload", "play-web", "play-ai"):
        extra.add("android.permission.INTERNET")
    if mode == "play-ai":
        extra.update({
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.WAKE_LOCK",
        })
    return COMMON_PERMISSIONS | extra


def check_release_security(root, mode):
    require(mode in ("offline", "sideload", "play-web", "play-ai"), "Unknown release distribution mode")
    require(root.tag == "manifest" and root.get("package") == APP, "Unexpected release package")
    require(attr(root, "versionName") == "0.0.1" and attr(root, "versionCode") == "2",
            "Unexpected release version")
    require(attr(root, "sharedUserId") is None, "Unexpected shared Android user ID")
    actual = {attr(node, "name") for node in root if node.tag.startswith("uses-permission")}
    expected = expected_permissions(mode)
    require(actual == expected, f"Release permission drift: {sorted(str(p) for p in actual ^ expected)}")

    app = root.find("application")
    require(app is not None, "Release application manifest missing")
    require(attr(app, "debuggable") in (None, "false"), "Release must not be debuggable")
    require(attr(app, "testOnly") in (None, "false"), "Release must not be test-only")
    require(attr(app, "allowBackup") == "false", "Release must not allow platform backup")
    require(attr(app, "usesCleartextTraffic") == "false", "Release must disable cleartext traffic")
    require(attr(app, "networkSecurityConfig") is None, "Review new network security configuration")
    require(not root.findall("instrumentation"), "Release must not expose instrumentation")

    allowed_exports = EXPORTED_REQUIRED | EXPORTED_OPTIONAL
    if mode == "play-ai":
        allowed_exports |= PLAY_EXPORTS
    nodes = {}
    exports = set()
    for node in app:
        if node.tag not in COMPONENT_TAGS:
            continue
        name = component_name(attr(node, "name"))
        key = (node.tag, name)
        require(key not in nodes, f"Duplicate Android component: {name}")
        nodes[key] = node
        exposed = attr(node, "exported")
        require(exposed in (None, "false", "true"), f"Nonliteral Android component export: {name}")
        if exposed != "true":
            # Components with Intent filters need an explicit access posture.
            require(exposed == "false" or not node.findall("intent-filter"),
                    f"Implicitly exported Android component: {name}")
            continue
        require(key in allowed_exports,
                f"Unexpected exported Android component: {name}")
        expected_permission = allowed_exports[key]
        require(attr(node, "permission") == expected_permission,
                f"Unexpected protection on exported Android component: {name}")
        exports.add(key)

    require(EXPORTED_REQUIRED.keys() <= exports, "A required public capture entry is missing")
    if mode == "play-ai":
        require(PLAY_EXPORTS.keys() <= exports, "A Play delivery component is missing")
        extract = nodes[("service", PLAY_EXTRACTION_SERVICE)]
        require(attr(extract, "enabled") == "false", "Play extraction service must be disabled in the manifest")
        foreground = nodes.get(("service", PLAY_FOREGROUND_SERVICE))
        require(foreground is not None and attr(foreground, "enabled") == "false"
                and attr(foreground, "exported") == "false"
                and attr(foreground, "foregroundServiceType") in ("dataSync", "0x00000001", "0x1", "1"),
                "Unexpected Play foreground extraction service configuration")
    alias = nodes[("activity-alias", APP + ".ScreenCaptureShortcut")]
    target = ("activity", component_name(attr(alias, "targetActivity")))
    require(attr(alias, "enabled") == "false" and target == ("activity", APP + ".ScreenCaptureActivity")
            and target in nodes and attr(nodes[target], "exported") == "false",
            "Screen capture shortcut is not opt-in or lost its private activity")
    projection = nodes.get(("service", APP + ".ScreenCaptureService"))
    require(projection is not None and attr(projection, "exported") == "false",
            "Screen projection service must stay private")
    main = nodes[("activity", APP + ".MainActivity")]
    require(all(attr(category, "name") != "android.intent.category.BROWSABLE"
                for category in main.findall("intent-filter/category")),
            "Enfold's explicit URL capture entry must not become a browser target")

    for name, authority in PRIVATE_PROVIDERS.items():
        provider = nodes.get(("provider", name))
        require(provider is not None and attr(provider, "exported") == "false"
                and attr(provider, "authorities") == authority
                and attr(provider, "grantUriPermissions") == "true",
                f"Unexpected capture provider access: {name}")
    return sorted(name for _, name in exports)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("offline", "sideload", "play-web", "play-ai"))
    parser.add_argument("manifest", type=Path, help="XML emitted by apkanalyzer or bundletool")
    args = parser.parse_args()
    try:
        exports = check_release_security(ET.parse(args.manifest).getroot(), args.mode)
    except (OSError, ET.ParseError, ValueError) as error:
        parser.exit(1, f"Release security check failed: {error}\n")
    print(f"Release security contract passed ({args.mode}): {', '.join(exports)}")


if __name__ == "__main__":
    main()
