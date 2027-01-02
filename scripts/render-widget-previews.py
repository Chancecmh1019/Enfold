#!/usr/bin/env python3
"""Regenerate the native widget silhouettes and legacy launcher previews using Pillow."""
from pathlib import Path
import xml.etree.ElementTree as ET

from PIL import Image, ImageDraw, ImageFont
r=Path(__file__).resolve().parents[1] / "androidApp/src/main/res"
scale=3

font_files = {
    "": "enfold_serif_regular.ttf",
    "-zh-rTW": "enfold_serif_regular.ttf",
    "-ja": "enfold_serif_ja_regular.otf",
    "-ko": "enfold_serif_ko_regular.otf",
}
fonts = {locale: ImageFont.truetype(str(r / "font" / file), 12 * scale)
         for locale, file in font_files.items()}
shapes=[("Text",0),("Camera",1),("Photos",2),("Files",3)]
# Original Enfold silhouettes. Each vertex is rounded by a quadratic segment
# joining two points partway along its neighboring edges. Both outputs use
# these control points, so the legacy artwork does not invent a new silhouette.
silhouettes = {
    "widget_folded_note_shape": (
        "@color/widget_accent_surface",
        ((0.22, 0.04), (0.69, 0.00), (0.98, 0.22), (1.00, 0.68),
         (0.82, 0.98), (0.25, 1.00), (0.02, 0.80), (0.00, 0.32)),
        0.30,
    ),
    "widget_camera_stone_shape": (
        "@color/widget_action_surface",
        ((0.19, 0.08), (0.64, 0.00), (0.94, 0.13), (1.00, 0.50),
         (0.88, 0.88), (0.42, 1.00), (0.05, 0.88), (0.00, 0.46)),
        0.37,
    ),
}


def mix(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def rounded_segments(points, rounding):
    for i, vertex in enumerate(points):
        yield mix(vertex, points[i - 1], rounding), vertex, mix(vertex, points[(i + 1) % len(points)], rounding)


def point_text(point):
    return f"{point[0] * 100:.2f},{point[1] * 100:.2f}"


for name, (color, points, rounding) in silhouettes.items():
    path = []
    for i, (start, vertex, end) in enumerate(rounded_segments(points, rounding)):
        path.append(("L" if i else "M") + point_text(start))
        path.append("Q" + point_text(vertex) + " " + point_text(end))
    path.append("Z")
    (r / "drawable" / f"{name}.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="48dp" android:height="48dp" android:viewportWidth="100" android:viewportHeight="100">\n'
        f'    <path android:fillColor="{color}" android:pathData="{" ".join(path)}" />\n'
        '</vector>\n', encoding="utf-8",
    )

themes={
 "drawable-nodpi":("#F3F4F1","#E2E6E2","#A8D7C1","#1B3025"),
 "drawable-night-nodpi":("#1D221F","#333936","#396352","#E4EFE8"),
}
variant_keys = dict(Text="widget_text_short", Camera="widget_camera_short",
                    Photos="widget_photos_short", Files="widget_files_short")
preview_variants = {}
for locale in fonts:
    labels = {element.get("name"): element.text
              for element in ET.parse(r / f"values{locale}" / "widget_variants.xml").getroot()}
    for folder, colors in themes.items():
        preview_variants[folder.replace("drawable", f"drawable{locale}", 1)] = (locale, labels, colors)
for folder, (locale, labels, (outer, inner, accent, ink)) in preview_variants.items():
    font = fonts[locale]
    (r/folder).mkdir(exist_ok=True)
    for suffix, dimensions, matrix in [
      ("",(118,60),[shapes[:2]]),
      ("_medium",(236,60),[shapes]),
      ("_large",(236,120),[shapes[:2],shapes[2:]]),
    ]:
        width,height=dimensions
        canvas=Image.new("RGBA",(width*scale,height*scale))
        d=ImageDraw.Draw(canvas)
        def box(values): return tuple(round(x*scale) for x in values)
        d.rounded_rectangle(box((0,0,width-0.34,height-0.34)),radius=24*scale,fill=outer)
        gap=4
        inset=6
        tile_h=(height-2*inset-gap*(len(matrix)-1))/len(matrix)
        for i,row in enumerate(matrix):
            weights=[1.12 if icon == 0 else 1.0 for _, icon in row]
            unit=(width-2*inset-gap*(len(row)-1))/sum(weights)
            x=inset
            for (label,icon),weight in zip(row,weights):
                tile_w=unit*weight
                y=inset+i*(tile_h+gap)
                if icon == 0 or (icon == 1 and suffix == ""):
                    shape = "widget_folded_note_shape" if icon == 0 else "widget_camera_stone_shape"
                    _, points, rounding = silhouettes[shape]
                    outline = []
                    for start, vertex, end in rounded_segments(points, rounding):
                        for step in range(17):
                            t = step / 16
                            px, py = mix(mix(start, vertex, t), mix(vertex, end, t), t)
                            outline.append(box((x + px * tile_w, y + py * tile_h)))
                    d.polygon(outline, fill=accent if icon == 0 else inner)
                else:
                    d.rounded_rectangle(box((x,y,x+tile_w,y+tile_h)), radius=18*scale, fill=inner)
                cx=x+tile_w/2; cy=y+tile_h/2-11
                def line(points): d.line([box((cx+x,cy+y)) for x,y in points],fill=ink,width=2*scale)
                if icon==0:
                    d.rounded_rectangle(box((cx-8,cy-8,cx+8,cy+8)),radius=2*scale,outline=ink,width=2*scale)
                    for iy,ex in [(-3,5),(0,5),(3,2)]: line(((-4,iy),(ex,iy)))
                elif icon==1:
                    line(((-9,-4),(-5,-4),(-3,-7),(3,-7),(5,-4),(9,-4),(9,7),(-9,7),(-9,-4)))
                    d.ellipse(box((cx-3.5,cy-2,cx+3.5,cy+5)),outline=ink,width=2*scale)
                elif icon==2:
                    line(((-9,-7),(9,-7),(9,7),(-9,7),(-9,-7)))
                    line(((-8,5),(-3,0),(1,4),(5,1),(9,5)))
                    d.ellipse(box((cx+2,cy-5,cx+5,cy-2)),fill=ink)
                else:
                    line(((-6,-8),(2,-8),(7,-3),(7,8),(-6,8),(-6,-8)))
                    line(((2,-8),(2,-3),(7,-3)))
                    for iy in (1,5): line(((-2,iy),(4,iy)))
                d.text(box((cx,cy+22)),labels[variant_keys[label]],font=font,fill=ink,anchor="mm")
                x += tile_w + gap
        canvas.save(r/folder/f"capture_widget{suffix}_preview.png",optimize=True)
