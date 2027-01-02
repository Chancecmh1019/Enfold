#!/usr/bin/env python3
"""Verify the migrated Compose surfaces without third-party dependencies."""

from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "androidApp/src/main/java/com/enfold/studio"
RES = ROOT / "androidApp/src/main/res"
THEME = (SOURCE / "design/EnfoldTheme.kt").read_text()
SPEC = (ROOT / "DESIGN.md").read_text().split("---")[1]
ERRORS = []

def check(test, message):
    if not test:
        ERRORS.append(message)

def token(name):
    match = re.search(rf'^  {name}: "(#[A-Fa-f0-9]{{6}})"$', SPEC, re.M)
    if not match:
        ERRORS.append(f"Missing color token: {name}")
        return "#000000"
    return match[1].upper()

def luminance(color):
    srgb = [int(color[i:i+2], 16) / 255 for i in (1, 3, 5)]
    linear = [x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in srgb]
    return sum(x * w for x, w in zip(linear, (.2126, .7152, .0722)))

pairs = (
    ("canvas", "ink", "background", "onBackground"),
    ("paper", "ink", "surface", "onSurface"),
    ("primary", "on-primary", "primary", "onPrimary"),
    ("feature", "on-feature", "primaryContainer", "onPrimaryContainer"),
)
for mode, folder in (("light", "values"), ("dark", "values-night")):
    block = THEME.split(f"val {mode} = {mode}ColorScheme(", 1)[1].split("\n    )", 1)[0]
    for bg, fg, bg_role, fg_role in pairs:
        background, foreground = token(f"{bg}-{mode}"), token(f"{fg}-{mode}")
        for value, role in ((background, bg_role), (foreground, fg_role)):
            check(bool(re.search(rf"\b{role} = Color\(0xFF{value[1:]}\)", block)),
                  f"{mode}: {role} does not match DESIGN.md")
        low, high = sorted((luminance(background), luminance(foreground)))
        contrast = (high + .05) / (low + .05)
        check(contrast >= 4.5, f"{mode}: {bg}/{fg} contrast {contrast:.2f}:1 is below 4.5:1")
        print(f"{mode}: {bg}/{fg} {contrast:.2f}:1")
    if mode == "dark":
        layer_roles = ("surfaceContainerLowest", "background", "surface", "surfaceContainerLow",
                       "surfaceContainer", "surfaceContainerHigh", "surfaceContainerHighest")
        layers = []
        for role in layer_roles:
            match = re.search(rf"\b{role} = Color\(0xFF([A-F0-9]{{6}})\)", block)
            check(match is not None, f"dark: missing neutral layer: {role}")
            if match:
                layer = match[1]
                check(len({layer[i:i + 2] for i in (0, 2, 4)}) == 1,
                      f"dark: {role} must be neutral")
                layers.append(luminance("#" + layer))
        check(len(layers) == len(layer_roles) and 0 < layers[0] and
              all(a < b for a, b in zip(layers, layers[1:])),
              "dark: neutral surfaces must rise in tone without using pure black")
    launch = ET.parse(RES / folder / "enfold_theme.xml").find("color[@name='enfold_launch_surface']")
    check(launch is not None and launch.text == token(f"canvas-{mode}"),
          f"{mode}: startup surface differs from the brand canvas")

for name in ("EditorialHome", "EnfoldDetail", "EnfoldWall", "EnfoldScreen", "EnfoldLibrary", "ReleaseSettingsContent", "BackupAndExport"):
    src = (SOURCE / f"{name}.kt").read_text()
    forbidden = r"\b(?:Color\(0x|(?:FilledTonal|Filled|Outlined)?IconButton\s*\(|Popup\s*\(|BlurEffect\s*\(|dragHandle\s*=)"
    for found in re.finditer(forbidden, src):
        line = src.count("\n", 0, found.start()) + 1
        ERRORS.append(f"{name}.kt:{line}: use a shared design primitive: {found[0]}")
settings = (SOURCE / "EnfoldScreen.kt").read_text()
check("PrimaryHeaderLayout(R.string.settings" in settings and "AboutEnfoldSheet(" in settings
      and "val settingsAction = destination == Destination.Settings || inTrash" in settings
      and "settingsAction -> R.string.about_action" in settings
      and 'release_group_information, ::openSettingsCategory' not in settings,
      "Settings shares the primary collapsing header and the dock About action")
settings_index = settings.partition("private enum class SettingsCategory")[2].partition("private enum class AboutPage")[0]
check("R.string.privacy_policy" not in settings_index and "R.string.third_party_licenses" not in settings_index,
      "Privacy policy and licenses must only be reachable inside About")
check("LocalRuleReviewPanel(" not in settings and "DesktopAccessSettings(" not in settings
      and "val category = settingsCategory?.takeUnless { it.isRetired }" in settings
      and "SettingsCategory.Backup, SettingsCategory.Storage, SettingsCategory.Trash)" in settings,
      "Retired Settings pages must have no navigation entry or restored content")
check("R.string.privacy_affected_items" not in settings and "MemorySettings(" not in settings
      and "PrivacyWindowPreferencesControls(settingsPage = true)" in settings
      and "R.string.privacy_item_title" in (SOURCE / "EnfoldDetail.kt").read_text(),
      "The privacy overview is removed without removing screen protection or per-item privacy")
navigation = settings.partition("fun navigate(next: Destination)")[2].partition("LaunchedEffect(destination)")[0]
check(re.search(r"if \(next == Destination\.Collections\) \{\s*//[^\n]+\s*collectionId = null\s*"
                r"collectionCaptureId = null\s*collectionDetail = false", navigation),
      "Entering Collections from another tab must clear the folder and its selected item")
check("LocalInboxHeaderVisible" not in settings and "LocalInboxHeaderVisible" not in (SOURCE / "EditorialHome.kt").read_text(),
      "Opening detail must not hide or resize the underlying inbox header")
check("val primaryDestination = if (destination == Destination.Trash) Destination.Settings else destination" in settings
      and "DestinationBar(primaryDestination" in settings and "DestinationRail(primaryDestination" in settings
      and "LocalFloatingChromeInset provides inset, content = content" in settings
      and settings.count("bottom = EnfoldDesign.section + LocalFloatingChromeInset.current") >= 2
      and "val bodyAboveDock" not in settings
      and "val tapShield = Modifier.pointerInput(Unit)" in settings and "then(tapShield).selectableGroup()" in settings,
      "Settings and Trash must share the dock, flow beneath Liquid, block ghost taps, and reserve scroll-end space")
check("SettingsOverviewRow(" in settings and "Editorial.rowShape(index, folders.lastIndex)" in settings
      and "SettingsOverviewRow(" in (SOURCE / "EnfoldLibrary.kt").read_text()
      and "SettingsOverviewRow(" in (SOURCE / "CollectionDestinationPicker.kt").read_text(),
      "Collections and both Add pickers must share the Settings overview row family")
check("PrimaryHeaderLayout(title, PrimaryTitleMetrics(titleMetrics.compact, titleMetrics.compact)" in settings
      and "scroll.value, showTitle = false, body = settingsBody" in settings,
      "Settings subpages must render pinned Back/title inside the shared frosted header")
check("capabilities.showDiagnostics" in settings and "capabilities.canOrganize" in settings,
      "Model and developer destinations need real capability gates")
check("CaptureRecognitionSettings(model, state.busy, termsAvailable)" in settings,
      "The queue belongs to the shared recognition page")
capture = (SOURCE / "ReleaseSettingsContent.kt").read_text()
check("queue.pendingCount" in capture and "else -> queue.pending" in capture,
      "Recognition queue title and rows must use the same snapshot")
composer = (SOURCE / "design/QuickNoteOverlay.kt").read_text()
recorder = (SOURCE / "VoicePanel.kt").read_text().partition("internal fun InlineRecording(")[2].partition("internal fun RecordingPreview(")[0]
check("InlineRecording(model," in composer and composer.count("    Dialog(") == 1 and
      "ScrollDialog(" not in recorder and "if (state.writing)" in settings,
      "Recording and editing must share a single capture dialog")
check(composer.index("outward.animateTo(") < composer.index("model.finishVoiceCapture()") and
      "translationX = size.width * outward.value" in composer,
      "Successful recording sends must animate right before closing the composer")
if ERRORS:
    print("\n".join(ERRORS), file=sys.stderr)
    sys.exit(1)
print("Design check passed: 8 text pairs, 2 startup surfaces, 7 Compose files, Settings navigation guards.")
