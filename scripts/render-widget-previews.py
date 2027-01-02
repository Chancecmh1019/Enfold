#!/usr/bin/env python3
"""Render legacy launcher previews from the same Enfold widget layout and color resources."""
import argparse
import math
from pathlib import Path
import xml.etree.ElementTree as ET

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1] / "androidApp/src/main/res"
ANDROID = "{http://schemas.android.com/apk/res/android}"
SCALE = 3
CJK = "/usr/share/fonts/opentype/noto/NotoSerifCJK-Regular.ttc"
FONTS = {
    "": ("enfold_serif_regular.ttf", "/usr/share/fonts/truetype/noto/NotoSerif-Regular.ttf", 0),
    "-zh-rTW": ("enfold_serif_regular.ttf", CJK, 3),
    "-ja": ("enfold_serif_ja_regular.otf", CJK, 0),
    "-ko": ("enfold_serif_ko_regular.otf", CJK, 1),
}


def xml(path):
    return ET.parse(ROOT / path).getroot()


def setting(element, name):
    return element.attrib[ANDROID + name]


def dp(value):
    return int(value.removesuffix("dp"))


def dims(zone):
    return tuple(round(x * SCALE) for x in zone)


def outline(draw, x, y, width, height, radii, color):
    """Draw a scalable four-corner layout, keeping the center gap consistent."""
    x0, y0 = x, y
    x1, y1 = x + width - 1 / SCALE, y + height - 1 / SCALE
    limit = min(width, height) / 2
    points = []
    for radius, sx, sy, start in zip(radii, (-1, 1, 1, -1), (-1, -1, 1, 1), (180, 270, 0, 90)):
        r = min(radius, limit)
        cx = x0 + r if sx < 0 else x1 - r
        cy = y0 + r if sy < 0 else y1 - r
        for step in range(13):
            angle = math.radians(start + 90 * step / 12)
            points.append(dims((cx + math.cos(angle) * r, cy + math.sin(angle) * r)))
    draw.polygon(points, fill=color)


def icon(draw, glyph, cx, cy, ink):
    def line(points):
        draw.line([dims((cx + x, cy + y)) for x, y in points], fill=ink, width=5, joint="curve")

    if glyph.endswith("_text"):
        draw.rounded_rectangle(dims((cx - 7, cy - 7, cx + 7, cy + 7)), radius=5, outline=ink, width=5)
        for row, end in [(-3, 4), (0, 4), (3, 1)]:
            line(((-4, row), (end, row)))
    elif glyph.endswith("_camera"):
        line(((-8, -4), (-4, -4), (-2, -6), (2, -6), (4, -4), (8, -4), (8, 6), (-8, 6), (-8, -4)))
        draw.ellipse(dims((cx - 3, cy - 2, cx + 3, cy + 4)), outline=ink, width=5)
    elif glyph.endswith("_photos"):
        line(((-7, -6), (7, -6), (7, 6), (-7, 6), (-7, -6)))
        line(((-7, 4), (-2, -1), (2, 3), (5, 0), (7, 2)))
        draw.ellipse(dims((cx + 2, cy - 4, cx + 4, cy - 2)), fill=ink)
    else:
        line(((-5, -7), (2, -7), (6, -3), (6, 7), (-5, 7), (-5, -7)))
        line(((2, -7), (2, -3), (6, -3)))
        for row in (1, 4):
            line(((-2, row), (3, row)))


def render(base, labels, colors, font):
    spec = xml(f"xml/{base}.xml")
    width, height = (dp(setting(spec, key)) for key in ("minWidth", "minHeight"))
    layout = xml(f"layout/{base}.xml")
    inset = dp(setting(layout, "padding"))
    rows = list(layout)
    gap_y = [dp(row.get(ANDROID + "layout_marginTop", "0dp")) for row in rows]
    row_height = (height - 2 * inset - sum(gap_y)) / len(rows)
    image = Image.new("RGBA", dims((width, height)))
    draw = ImageDraw.Draw(image)
    radius = dp(setting(xml("drawable/widget_surface.xml").find("corners"), "radius"))
    outline(draw, 0, 0, width, height, [radius] * 4, colors["widget_surface"])

    y = inset
    for row, gap in zip(rows, gap_y):
        y += gap
        gutter = [dp(tile.get(ANDROID + "layout_marginStart", "0dp")) for tile in row]
        weights = [float(tile.get(ANDROID + "layout_weight", "1")) for tile in row]
        unit = (width - 2 * inset - sum(gutter)) / sum(weights)
        x = inset
        for tile, increment, weight in zip(row, gutter, weights):
            x += increment
            tile_width = unit * weight
            shape = setting(tile, "background").split("/", 1)[1]
            drawable = xml(f"drawable/{shape}.xml").find("./item/shape")
            corner = drawable.find("corners")
            radii = [dp(setting(corner, k + "Radius")) for k in ("topLeft", "topRight", "bottomRight", "bottomLeft")]
            color = setting(drawable.find("solid"), "color").split("/")[1]
            text = tile.find("TextView")
            ink = text.get(ANDROID + "textColor", "@color/widget_action_ink").split("/")[1]
            glyph = setting(tile.find("ImageView"), "src")
            outline(draw, x, y, tile_width, row_height, radii, colors[color])
            cx, cy = x + tile_width / 2, y + row_height / 2
            icon(draw, glyph, cx, cy - 11, colors[ink])
            draw.text(dims((cx, cy + 11)), labels[setting(text, "text").split("/")[1]],
                      font=font, fill=colors[ink], anchor="mm")
            x += tile_width
        y += row_height
    return image


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--system-noto", action="store_true", help="Use the distribution Noto fonts instead of bundled fonts")
    args = parser.parse_args()
    for locale, (bundled, system, index) in FONTS.items():
        font = ImageFont.truetype(system if args.system_noto else str(ROOT / "font" / bundled), 12 * SCALE,
                                  index=index if args.system_noto else 0)
        labels = {e.attrib["name"]: e.text for e in xml(f"values{locale}/widget_variants.xml")}
        for theme in ("", "-night"):
            colors = {e.attrib["name"]: e.text for e in xml("values-night/widget_colors.xml" if theme else "values/widget.xml")
                      if e.tag == "color"}
            folder = ROOT / f"drawable{locale}{theme}-nodpi"
            for name in ("capture_widget", "capture_widget_medium", "capture_widget_large"):
                render(name, labels, colors, font).save(folder / f"{name}_preview.png", optimize=True)


if __name__ == "__main__":
    main()
