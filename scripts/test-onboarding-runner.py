#!/usr/bin/env python3
"""Regression checks for direct-start onboarding emulator readiness."""

import importlib.util
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

SPEC = importlib.util.spec_from_file_location(
    "onboarding_runner", Path(__file__).with_name("capture-onboarding-review.py"))
review = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(review)


class AndroidReadinessTests(unittest.TestCase):
    def test_direct_start_keeps_android_checks_without_resolving_home(self):
        answers = {
            ("getprop", "sys.boot_completed"): "1",
            ("getprop", "init.svc.bootanim"): "stopped",
            ("getprop", "ro.build.version.sdk"): "35",
            ("am", "get-started-user-state", "0"): "RUNNING_UNLOCKED",
            **{("service", "check", name): "found" for name in ("activity", "package", "appwidget")},
            ("input", "keyevent", "KEYCODE_WAKEUP"): "",
            ("wm", "dismiss-keyguard"): "",
        }

        def shell(*args):
            self.assertIn(args, answers, f"Unexpected ADB shell call: {args}")
            return answers[args]

        def poll(description, check, *, seconds):
            self.assertTrue(check(), description)
            self.assertGreater(seconds, 0)

        with (patch.object(review.ui, "shell", side_effect=shell) as calls,
              patch.object(review.ui, "poll", side_effect=poll),
              patch.object(review.ui, "go_home") as go_home):
            review.ui.ensure_boot_ready(require_home=False)
            self.assertEqual(set(answers), {k.args for k in calls.call_args_list})
            go_home.assert_not_called()

    def test_home_stays_required_for_existing_review_callers(self):
        def shell(*args):
            if args[:3] == ("cmd", "package", "resolve-activity"):
                return "com.android.launcher3/.Launcher"
            return "35" if args == ("getprop", "ro.build.version.sdk") else ""

        with (patch.object(review.ui, "shell", side_effect=shell),
              patch.object(review.ui, "poll"),
              patch.object(review.ui, "go_home") as go_home,
              patch.object(review.ui, "LAUNCHER", "")):
            review.ui.ensure_boot_ready()
            go_home.assert_called_once_with()

    def test_existing_emulator_contents_fail_without_capturing_screen_or_installing(self):
        with (TemporaryDirectory() as tmp,
              patch.object(review, "require_isolated_device"),
              patch.object(review.ui, "ensure_boot_ready") as boot,
              patch.object(review.ui, "shell", return_value="package:com.example.existing"),
              patch.object(review, "capture_failure") as evidence,
              patch.object(review, "visit_stages") as stages):
            folder = Path(tmp)
            with self.assertRaisesRegex(RuntimeError, "not empty"):
                review.visit("fake.apk", folder, "phone")
            boot.assert_called_once_with(require_home=False)
            evidence.assert_called_once_with(folder, include_ui=False)
            stages.assert_not_called()

    def test_visit_retains_failure_evidence_after_verified_preflight(self):
        with (TemporaryDirectory() as tmp,
              patch.object(review, "require_isolated_device"),
              patch.object(review, "prepare_android"),
              patch.object(review, "capture_failure") as evidence,
              patch.object(review, "visit_stages", side_effect=RuntimeError("Permission screen missing"))):
            folder = Path(tmp)
            with self.assertRaisesRegex(RuntimeError, "Permission screen missing"):
                review.visit("fake.apk", folder, "tablet")
            evidence.assert_called_once_with(folder, include_ui=True)


if __name__ == "__main__":
    unittest.main()
