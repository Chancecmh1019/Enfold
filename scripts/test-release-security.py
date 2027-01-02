#!/usr/bin/env python3
"""Contract tests using small manifest fixtures rather than executable app inputs."""

import importlib.util
from pathlib import Path
import unittest
from xml.etree import ElementTree as ET

path = Path(__file__).with_name("check-release-security.py")
spec = importlib.util.spec_from_file_location("release_security", path)
security = importlib.util.module_from_spec(spec)
spec.loader.exec_module(security)
A = security.ANDROID
APP = security.APP


class ReleaseSecurityTest(unittest.TestCase):
    def manifest(self, mode="offline"):
        root = ET.Element("manifest", {"package": APP, A + "versionName": "0.0.1", A + "versionCode": "1"})
        for p in security.expected_permissions(mode):
            ET.SubElement(root, "uses-permission", {A + "name": p})
        app = ET.SubElement(root, "application", {A + "allowBackup": "false", A + "usesCleartextTraffic": "false"})
        for (tag, name), permission in security.EXPORTED_REQUIRED.items():
            values = {A + "name": name, A + "exported": "true"}
            if permission:
                values[A + "permission"] = permission
            if tag == "activity-alias":
                values.update({A + "enabled": "false", A + "targetActivity": ".ScreenCaptureActivity"})
            ET.SubElement(app, tag, values)
        ET.SubElement(app, "activity", {A + "name": ".ScreenCaptureActivity", A + "exported": "false"})
        ET.SubElement(app, "service", {A + "name": ".ScreenCaptureService", A + "exported": "false"})
        for name, authority in security.PRIVATE_PROVIDERS.items():
            ET.SubElement(app, "provider", {A + "name": name, A + "exported": "false",
                                           A + "authorities": authority, A + "grantUriPermissions": "true"})
        if mode == "play-ai":
            ET.SubElement(app, "service", {A + "name": security.PLAY_EXTRACTION_SERVICE,
                                          A + "exported": "true", A + "enabled": "false"})
            ET.SubElement(app, "service", {A + "name": security.PLAY_FOREGROUND_SERVICE, A + "exported": "false",
                                          A + "enabled": "false", A + "foregroundServiceType": "dataSync"})
            ET.SubElement(app, "receiver", {A + "name": security.PLAY_SESSION_RECEIVER,
                                           A + "exported": "true", A + "permission": "android.permission.INSTALL_PACKAGES"})
            ET.SubElement(app, "service", {A + "name": security.PLAY_WORK_JOB,
                                          A + "exported": "true", A + "permission": "android.permission.BIND_JOB_SERVICE"})
            ET.SubElement(app, "receiver", {A + "name": security.PLAY_WORK_DIAGNOSTICS,
                                           A + "exported": "true", A + "permission": "android.permission.DUMP"})
        return root, app

    def test_release_profiles(self):
        for mode in ("offline", "sideload", "play-web", "play-ai"):
            with self.subTest(mode=mode):
                root, app = self.manifest(mode)
                ET.SubElement(app, "receiver", {A + "name": "androidx.profileinstaller.ProfileInstallReceiver",
                                               A + "exported": "true", A + "permission": "android.permission.DUMP"})
                self.assertIn(APP + ".ScreenCaptureShortcut", security.check_release_security(root, mode))

    def test_play_service_must_remain_disabled(self):
        root, app = self.manifest("play-ai")
        service = next(node for node in app if node.get(A + "name") == security.PLAY_EXTRACTION_SERVICE)
        service.set(A + "enabled", "true")
        with self.assertRaisesRegex(ValueError, "must be disabled"):
            security.check_release_security(root, "play-ai")

    def test_play_background_workers_require_system_permissions(self):
        for component in (security.PLAY_WORK_JOB, security.PLAY_WORK_DIAGNOSTICS):
            with self.subTest(component=component):
                root, app = self.manifest("play-ai")
                node = next(n for n in app if n.get(A + "name") == component)
                node.attrib.pop(A + "permission")
                with self.assertRaisesRegex(ValueError, "Unexpected protection"):
                    security.check_release_security(root, "play-ai")

    def test_side_profile_rejects_play_worker_permissions(self):
        root, _ = self.manifest("sideload")
        ET.SubElement(root, "uses-permission", {A + "name": "android.permission.WAKE_LOCK"})
        with self.assertRaisesRegex(ValueError, "permission drift"):
            security.check_release_security(root, "sideload")

    def test_offline_permission_drift_rejected(self):
        root, _ = self.manifest("sideload")
        with self.assertRaisesRegex(ValueError, "permission drift"):
            security.check_release_security(root, "offline")

    def test_sideload_must_match_the_official_network_profile(self):
        root, _ = self.manifest()
        with self.assertRaisesRegex(ValueError, "permission drift"):
            security.check_release_security(root, "sideload")

    def test_application_flags_cannot_relax(self):
        for flag, value in (("debuggable", "true"), ("testOnly", "true"), ("allowBackup", "true"),
                            ("usesCleartextTraffic", "true"), ("networkSecurityConfig", "@xml/net")):
            with self.subTest(flag=flag):
                root, app = self.manifest()
                app.set(A + flag, value)
                with self.assertRaises(ValueError):
                    security.check_release_security(root, "offline")

    def test_unexpected_public_receiver_rejected(self):
        root, app = self.manifest()
        ET.SubElement(app, "receiver", {A + "name": ".NewReceiver", A + "exported": "true"})
        with self.assertRaisesRegex(ValueError, "Unexpected exported"):
            security.check_release_security(root, "offline")

    def test_implicit_public_receiver_rejected(self):
        root, app = self.manifest()
        node = ET.SubElement(app, "receiver", {A + "name": ".NewReceiver"})
        ET.SubElement(node, "intent-filter")
        with self.assertRaisesRegex(ValueError, "Implicitly exported"):
            security.check_release_security(root, "offline")

    def test_protected_service_requires_permission(self):
        root, app = self.manifest()
        app.find("service").attrib.pop(A + "permission")
        with self.assertRaisesRegex(ValueError, "Unexpected protection"):
            security.check_release_security(root, "offline")

    def test_capture_alias_must_remain_opt_in(self):
        root, app = self.manifest()
        app.find("activity-alias").set(A + "enabled", "true")
        with self.assertRaisesRegex(ValueError, "not opt-in"):
            security.check_release_security(root, "offline")

    def test_provider_authority_and_visibility_are_pinned(self):
        for change in (("authorities", APP + ".other"), ("exported", "true"), ("grantUriPermissions", "false")):
            with self.subTest(change=change):
                root, app = self.manifest()
                app.find("provider").set(A + change[0], change[1])
                with self.assertRaises(ValueError):
                    security.check_release_security(root, "offline")

    def test_browser_and_instrumentation_not_allowed(self):
        root, app = self.manifest()
        capture_filter = ET.SubElement(app.find("activity"), "intent-filter")
        ET.SubElement(capture_filter, "category", {A + "name": "android.intent.category.BROWSABLE"})
        with self.assertRaisesRegex(ValueError, "browser target"):
            security.check_release_security(root, "offline")
        root, _ = self.manifest()
        ET.SubElement(root, "instrumentation")
        with self.assertRaisesRegex(ValueError, "instrumentation"):
            security.check_release_security(root, "offline")


if __name__ == "__main__":
    unittest.main()
