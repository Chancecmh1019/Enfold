#!/usr/bin/env python3
"""Verify capture widget providers, picker parity, offline previews, and safe action routing."""
from pathlib import Path
import struct
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1] / "androidApp/src/main"
ANDROID = "{http://schemas.android.com/apk/res/android}"
WIDGET_PARTS = (
    ("", "CaptureWidget", (2, 1), (118, 60)),
    ("_medium", "CaptureWidgetMedium", (4, 1), (236, 60)),
    ("_large", "CaptureWidgetLarge", (4, 2), (236, 120)),
)
QUALIFIERS = ("", "-zh-rTW", "-ja", "-ko")
ACTIONS = (
    ("widget_new_text", "widget_text_short", "shortcut_new_text", "ACTION_TEXT_CAPTURE"),
    ("widget_new_photo", "widget_camera_short", "take_photo", "ACTION_PHOTO_CAPTURE"),
    ("widget_choose_photos", "widget_photos_short", "capture_photo", "ACTION_CHOOSE_CAPTURE_PHOTO"),
    ("widget_choose_files", "widget_files_short", "capture_file", "ACTION_CHOOSE_CAPTURE_FILE"),
)


def parse(file):
    return ET.parse(ROOT / file).getroot()


def field(element, name):
    return element.attrib[ANDROID + name]


manifest = parse("AndroidManifest.xml")
receivers = {field(e, "name"): e for e in manifest.findall("./application/receiver")}
for suffix, provider, cells, dimensions in WIDGET_PARTS:
    base = f"capture_widget{suffix}"
    receiver = receivers[f".{provider}"]
    assert field(receiver, "exported") == "false", provider
    metadata = receiver.find("./meta-data")
    assert field(metadata, "name") == "android.appwidget.provider"
    assert field(metadata, "resource") == f"@xml/{base}"
    callbacks = {field(a, "name") for a in receiver.findall("./intent-filter/action")}
    assert callbacks == {"android.appwidget.action.APPWIDGET_UPDATE", "android.intent.action.LOCALE_CHANGED"}

    spec = parse(f"res/xml/{base}.xml")
    assert field(spec, "previewLayout") == field(spec, "initialLayout") == f"@layout/{base}"
    assert field(spec, "previewImage") == f"@drawable/{base}_preview"
    assert (int(field(spec, "targetCellWidth")), int(field(spec, "targetCellHeight"))) == cells
    assert (field(spec, "minWidth"), field(spec, "minHeight")) == tuple(f"{x}dp" for x in dimensions)
    assert (field(spec, "minResizeWidth"), field(spec, "minResizeHeight")) == ("118dp", "60dp")
    assert field(spec, "widgetCategory") == "home_screen"
    assert field(spec, "updatePeriodMillis") == "0"

    layout = parse(f"res/layout/{base}.xml")
    assert field(layout, "id") == "@android:id/background"
    assert field(layout, "padding") == "4dp"
    assert [len(row) for row in layout] == ([2, 2] if suffix == "_large" else [len(ACTIONS[:4 if suffix else 2])])
    assert all(4 <= int(field(row[i], "layout_marginStart").removesuffix("dp")) <= 6
               for row in layout for i in range(1, len(row))), base
    expected = ACTIONS[:4 if suffix else 2]
    controls = {field(e, "id"): e for e in layout.iter("LinearLayout") if ANDROID+"contentDescription" in e.attrib}
    assert len(controls) == len(expected), base
    for ident, label, description, _ in expected:
        control = controls[f"@+id/{ident}"]
        assert control.attrib["style"] == "@style/CaptureWidgetAction"
        assert field(control, "contentDescription") == f"@string/{description}"
        surface = field(control, "background").split("/", 1)[1]
        assert surface.startswith("widget_segment_"), surface
        shape = parse(f"res/drawable/{surface}.xml").find("./item/shape")
        assert field(shape.find("solid"), "color") == (
            "@color/widget_accent_surface" if ident == "widget_new_text" else "@color/widget_action_surface"
        )
        corners = {int(field(shape.find("corners"), edge + "Radius").removesuffix("dp"))
                   for edge in ("topLeft", "topRight", "bottomLeft", "bottomRight")}
        assert min(corners) <= 10
        assert max(corners) >= 25 or surface == "widget_segment_middle"
        icon = control.find("ImageView")
        assert icon.attrib["style"] == "@style/CaptureWidgetIcon"
        assert ANDROID + "tint" not in icon.attrib, "RemoteViews icons carry their palette in the vector"
        vector = parse("res/drawable/" + field(icon, "src").split("/", 1)[1] + ".xml")
        expected_ink = "widget_accent_ink" if ident == "widget_new_text" else "widget_action_ink"
        assert field(vector, "tint") == "@color/" + expected_ink
        title = control.find("TextView")
        assert field(title, "id") == f"@+id/{ident}_label"
        assert field(title, "text") == f"@string/{label}"
    assert {e.tag for e in layout.iter()} == {"LinearLayout", "TextView", "ImageView"}, base
    for qualifier in QUALIFIERS:
        for theme in ("", "-night"):
            png = ROOT / f"res/drawable{qualifier}{theme}-nodpi/{base}_preview.png"
            with png.open("rb") as f:
                head = f.read(24)
            assert head[:8] == b"\x89PNG\r\n\x1a\n", png
            assert struct.unpack(">II", head[16:24]) == tuple(3 * x for x in dimensions), png

widget = (ROOT / "java/com/enfold/studio/CaptureWidget.kt").read_text()
main = (ROOT / "java/com/enfold/studio/MainActivity.kt").read_text()
for view, label, description, action in ACTIONS:
    call = f"action(R.id.{view}, R.id.{view}_label, R.string.{label}, R.string.{description}, {action}, "
    assert call in " ".join(widget.split()), action
assert "interactive = false" in widget and "if (interactive) setOnClickPendingIntent" in widget
assert "EnfoldAppLanguages.wrap(context)" not in widget
assert "LocaleManager::class.java)?.systemLocales" in widget
assert "EnfoldLanguage.effective(EnfoldLanguage.System" in widget
assert "removeWidgetPreview(provider, category)" in widget
assert "putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, captureViews(context, size, interactive = false))" in widget
assert "requestPinAppWidget(provider, preview, null)" in widget
assert "RemoteViews(layouts)" in widget and "SizeF(size.widthDp.toFloat(), size.minHeightFrom(fallback).toFloat())" in widget
assert "onAppWidgetOptionsChanged" in widget and "legacySizedViews(context, newOptions, size)" in widget
assert "RemoteViews(captureViews(context, landscape), captureViews(context, portrait))" in widget
for mode in ("", "-night"):
    for sdk in (31, 34):
        colors = {e.attrib["name"]: e.text for e in parse(f"res/values{mode}-v{sdk}/widget_colors.xml")}
        for name in ("surface", "action_surface", "accent_surface", "action_ink", "accent_ink"):
            assert colors[f"widget_{name}"].startswith("@android:color/system_")

assert "ActivityResultContracts.PickVisualMedia()" in main
assert "widgetFile.launch(readableDocumentMimeTypes)" in main
assert 'if (uri != null) openAttachment { contentResolver.fileInput(uri, "photo") }' in main
assert 'if (uri != null) openAttachment { contentResolver.fileInput(uri, "file") }' in main
print("Verified 3 private widget providers, 10 labeled controls, 24 localized previews, and single-attachment review routing.")
