"""Host tests for the release-configuration packaging boundary."""

import importlib.util
from io import BytesIO
from pathlib import Path
import unittest
from unittest.mock import patch
from xml.etree import ElementTree as ET
from zipfile import ZipFile

spec = importlib.util.spec_from_file_location("release_guard", Path(__file__).with_name("check-settings-release.py"))
guard = importlib.util.module_from_spec(spec)
spec.loader.exec_module(guard)


class GuardTest(unittest.TestCase):
    def manifest(self):
        a = guard.ANDROID
        root = ET.Element("manifest", {"package": guard.APP, a + "versionCode": "1", a + "versionName": "0.0.1"})
        ET.SubElement(root, "uses-sdk", {a + "minSdkVersion": "26", a + "targetSdkVersion": "36"})
        for permission in guard.PERMISSIONS:
            ET.SubElement(root, "uses-permission", {a + "name": permission})
        ET.SubElement(root, "uses-feature", {a + "required": "false", a + "name": "android.hardware.microphone"})
        ET.SubElement(root, "application", {a + "allowBackup": "false"})
        return root

    def fixture(self, extra=None, exclude=None, policy=None):
        entries = {f"lib/{abi}/{lib}" for abi in guard.FAMILIES for lib in guard.NATIVE_LIBS}
        entries |= {"lib/armeabi/libjnidispatch.so", guard.POLICY_ASSET,
                    "assets/licenses/llama.cpp-MIT.txt", guard.OCR_PREFIX + "layout/model.tflite"}
        if extra:
            entries.add(extra)
        if exclude:
            entries.remove(exclude)
        data = BytesIO()
        with ZipFile(data, "w") as z:
            for entry in entries:
                value = (guard.POLICY_SOURCE.read_bytes() if policy is None else policy) if entry == guard.POLICY_ASSET else b"fixture"
                z.writestr(entry, value)
        return ZipFile(data)

    def test_valid_apk_allows_ocr_legal_notices_and_legacy_jna_but_no_model(self):
        with self.fixture() as archive:
            ocr, natives = guard.check_entries(archive)
        self.assertEqual(ocr, [guard.OCR_PREFIX + "layout/model.tflite"])
        self.assertEqual(set(natives), set(guard.FAMILIES) | {"armeabi"})

    def test_rejects_model_payloads_and_new_natives(self):
        for extra in ("assets/checkpoint.gguf", "assets/vosk-model-small-cn-0.22.zip",
                      guard.OCR_PREFIX + "encoder.onnx", "res/raw/another.tflite",
                      "lib/arm64-v8a/libenfold_ai.so", "lib/x86_64/libggml-cpu.so",
                      "lib/riscv64/libvosk.so", "../model"):
            with self.subTest(extra=extra), self.fixture(extra=extra) as archive:
                with self.assertRaises(ValueError):
                    guard.check_entries(archive)

    def test_rejects_missing_required_runtime_or_ocr(self):
        for exclude in ("lib/arm64-v8a/libmlkit_google_ocr_pipeline.so",
                        guard.OCR_PREFIX + "layout/model.tflite", guard.POLICY_ASSET):
            with self.subTest(exclude=exclude), self.fixture(exclude=exclude) as archive:
                with self.assertRaises(ValueError):
                    guard.check_entries(archive)

    def test_rejects_a_privacy_asset_that_differs_from_the_source(self):
        with self.fixture(policy=b'{"en": {}}') as archive:
            with self.assertRaisesRegex(ValueError, "Packaged privacy policy differs"):
                guard.check_entries(archive)

    def test_manifest_permissions_identity_and_hardware(self):
        manifest = self.manifest()
        self.assertEqual(guard.check_manifest(manifest), sorted(guard.PERMISSIONS))
        a = guard.ANDROID
        for permission in ("android.permission.INTERNET", "android.permission.CAMERA"):
            manifest = self.manifest()
            ET.SubElement(manifest, "uses-permission-sdk-23", {a + "name": permission})
            with self.assertRaises(ValueError):
                guard.check_manifest(manifest)
        for attr, value in (("debuggable", "true"), ("resizeableActivity", "false"), ("screenOrientation", "portrait")):
            manifest = self.manifest()
            manifest.find("application").set(a + attr, value)
            with self.assertRaises(ValueError):
                guard.check_manifest(manifest)
        manifest = self.manifest()
        manifest.set(a + "versionCode", "2")
        with self.assertRaises(ValueError):
            guard.check_manifest(manifest)
        manifest = self.manifest()
        manifest.find("uses-feature").set(a + "required", "true")
        with self.assertRaises(ValueError):
            guard.check_manifest(manifest)


class DockAccessibilityTest(unittest.TestCase):
    def test_settings_tap_rejects_rows_visible_beneath_the_glass_dock(self):
        spec = importlib.util.spec_from_file_location(
            "settings_screens", Path(__file__).with_name("capture-settings-release.py"))
        screens = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(screens)
        tree = ET.fromstring(
            '<hierarchy><node package="com.enfold.studio" text="擷取與辨識" bounds="[33,1230][880,1400]"/>'
            '<node package="com.enfold.studio" text="擷取與辨識" bounds="[33,2060][880,2180]"/>'
            '<node package="com.enfold.studio" resource-id="enfold-chrome-settings" bounds="[490,2058][710,2240]"/>'
            '<node package="com.enfold.studio" text="擷取與辨識" bounds="[33,92][880,162]"/>'
            '</hierarchy>')
        self.assertTrue(screens.settings_row_is_exposed(tree, tree[0], 2400))
        self.assertFalse(screens.settings_row_is_exposed(tree, tree[1], 2400))
        self.assertFalse(screens.settings_row_is_exposed(tree, tree[3], 2400))


    def test_settings_heading_must_precede_categories_not_be_a_dock_label(self):
        spec = importlib.util.spec_from_file_location(
            "settings_screens", Path(__file__).with_name("capture-settings-release.py"))
        screens = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(screens)
        tree = ET.fromstring(
            '<hierarchy><node package="com.enfold.studio" text="設定" bounds="[67,479][238,560]"/>'
            '<node package="com.enfold.studio" text="資料" bounds="[66,655][172,704]"/>'
            '<node package="com.enfold.studio" text="設定" bounds="[620,2100][725,2240]"/></hierarchy>')
        self.assertTrue(screens.settings_heading_precedes_content(tree, "設定", 2400))
        tree.remove(tree[0])
        self.assertFalse(screens.settings_heading_precedes_content(tree, "設定", 2400))


    def test_about_uses_unique_visible_region_even_without_button_metadata(self):
        spec = importlib.util.spec_from_file_location(
            "settings_screens", Path(__file__).with_name("capture-settings-release.py"))
        screens = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(screens)
        tree = ET.fromstring(
            '<hierarchy><node package="com.enfold.studio" text="關於" clickable="true" enabled="true"/>'
            '<node package="com.enfold.studio" content-desc="關於" resource-id="" '
            'clickable="false" bounds="[776,2076][928,2241]"/></hierarchy>')
        action = screens.find_about_dock_action(tree)
        self.assertIsNotNone(action)
        self.assertEqual(action.get("bounds"), "[776,2076][928,2241]")
        with (patch.object(screens.ui, "snapshot", return_value=tree),
              patch.object(screens.ui, "click_node", return_value=True) as click,
              patch.object(screens.ui, "wait_labels") as wait_labels,
              patch.object(screens.ui.time, "sleep", side_effect=AssertionError("Leaf action was not ready"))):
            screens.open_about_from_dock()
        click.assert_called_once_with(action)
        wait_labels.assert_called_once_with("關於", "隱私政策", "第三方授權")
        tree[1].set("text", "關於")
        tree[1].attrib.pop("content-desc")
        self.assertIsNotNone(screens.find_about_dock_action(tree))
        tree.append(ET.fromstring(
            '<node package="com.enfold.studio" content-desc="關於" bounds="[10,10][200,80]"/>'))
        self.assertIsNone(screens.find_about_dock_action(tree))


class CollectionConfirmationAccessibilityTest(unittest.TestCase):
    def test_requires_the_unique_enabled_action_not_its_duplicate_title(self):
        spec = importlib.util.spec_from_file_location(
            "settings_screens", Path(__file__).with_name("capture-settings-release.py"))
        screens = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(screens)
        tree = ET.fromstring(
            '<hierarchy>'
            '<node package="com.enfold.studio" text="刪除收藏集" enabled="true" clickable="false" '
            'bounds="[52,1670][300,1750]"/>'
            '<node package="com.enfold.studio" text="刪除收藏集" resource-id="collection-delete-confirm" '
            'enabled="true" clickable="true" bounds="[52,1930][1040,2030]"/>'
            '</hierarchy>')
        target = tree[1]
        self.assertIs(screens.find_collection_delete_confirmation(tree), target)
        target.set("resource-id", "com.enfold.studio:id/collection-delete-confirm")
        self.assertIs(screens.find_collection_delete_confirmation(tree), target)
        target.set("enabled", "false")
        self.assertIsNone(screens.find_collection_delete_confirmation(tree))
        target.set("enabled", "true")
        target.set("bounds", "[52,1930][52,1930]")
        self.assertIsNone(screens.find_collection_delete_confirmation(tree))
        target.set("bounds", "[52,1930][1040,2030]")
        tree.append(ET.fromstring(
            '<node package="com.enfold.studio" resource-id="collection-delete-confirm" '
            'enabled="true" clickable="true" bounds="[35,30][200,80]"/>'))
        self.assertIsNone(screens.find_collection_delete_confirmation(tree))


class InboxCaptureAccessibilityTest(unittest.TestCase):
    def test_scrolls_past_an_occluded_capture_before_tapping_and_checks_the_detail(self):
        spec = importlib.util.spec_from_file_location(
            "settings_screens", Path(__file__).with_name("capture-settings-release.py"))
        screens = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(screens)
        tree = ET.fromstring(
            '<hierarchy>'
            '<node package="com.enfold.studio" resource-id="com.enfold.studio:id/primary-header-overlay" '
            'bounds="[0,128][1080,433]"/>'
            '<node package="com.enfold.studio" resource-id="enfold-chrome-glass" '
            'bounds="[133,2076][737,2240]"/>'
            '<node package="com.enfold.studio" text="器材採購測試" bounds="[53,310][500,396]"/>'
            '</hierarchy>')
        exposed = ET.fromstring(ET.tostring(tree))
        exposed[-1].set("bounds", "[53,553][500,633]")
        self.assertEqual(screens.inbox_hit_band(tree, 2400), (433, 2076))
        with (patch.object(screens.ui, "snapshot", side_effect=[tree, exposed]),
              patch.object(screens.ui, "adb", return_value=b"screenshot"),
              patch.object(screens.ui, "png_dimensions", return_value=(1080, 2400)),
              patch.object(screens.ui, "swipe_fraction") as swipe,
              patch.object(screens.ui.time, "sleep"),
              patch.object(screens.ui, "click_node", return_value=True) as click,
              patch.object(screens.ui, "wait_labels") as wait_labels):
            screens.open_recent_inbox_capture("器材採購測試")
        swipe.assert_called_once()
        click.assert_called_once_with(exposed[-1])
        wait_labels.assert_called_once_with("關閉", "器材採購測試")


class TrailingSaveAccessibilityTest(unittest.TestCase):
    def test_right_bottom_bounds_do_not_accept_a_left_or_hidden_save(self):
        spec = importlib.util.spec_from_file_location(
            "settings_screens", Path(__file__).with_name("capture-settings-release.py"))
        screens = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(screens)
        tree = ET.fromstring(
            '<hierarchy>'
            '<node package="com.enfold.studio" text="儲存" enabled="true" clickable="false" '
            'bounds="[850,1550][980,1640]"/>'
            '<node package="com.enfold.studio" resource-id="privacy-save-action" '
            'enabled="true" clickable="true" bounds="[785,1530][1027,1670]"/>'
            '</hierarchy>')
        node, bounds = screens.find_privacy_control(tree, "privacy-save-action")
        self.assertIs(node, tree[1])
        screens.assert_trailing_privacy_save(bounds, 1080, 2200)
        for wrong in ((53, 1530, 295, 1670), (785, 210, 1027, 350), (785, 2130, 1027, 2270)):
            with self.subTest(wrong=wrong), self.assertRaises(RuntimeError):
                screens.assert_trailing_privacy_save(wrong, 1080, 2200)
        node.set("bounds", "[0,0][0,0]")
        self.assertIsNone(screens.find_privacy_control(tree, "privacy-save-action"))

if __name__ == "__main__":
    unittest.main()
