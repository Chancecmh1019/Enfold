#!/usr/bin/env python3
"""Regenerate the legacy launcher previews using Pillow. The local app font is the only asset input."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
r=Path(__file__).resolve().parents[1] / "androidApp/src/main/res"
scale=3
font=ImageFont.truetype(str(r/"font/enfold_serif_regular.ttf"),12*scale)
shapes=[("Text",0),("Camera",1),("Photos",2),("Files",3)]
themes={
 "drawable-nodpi":("#F3F4F1","#D4E9DF","#A8D7C1","#184B3B"),
 "drawable-night-nodpi":("#1D221F","#27473B","#396352","#D2F0E2"),
}
localized = {"Text": "文字", "Camera": "拍照", "Photos": "照片", "Files": "檔案"}
for folder, colors in list(themes.items()):
    themes[folder.replace("drawable", "drawable-zh-rTW", 1)] = colors
for folder,(outer,inner,accent,ink) in themes.items():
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
        d.rounded_rectangle(box((0,0,width-0.34,height-0.34)),radius=20*scale,fill=outer)
        gap=4
        tile_h=(height-gap*(len(matrix)+1))/len(matrix)
        for i,row in enumerate(matrix):
            tile_w=(width-gap*(len(row)+1))/len(row)
            for j,(label,icon) in enumerate(row):
                x=gap+j*(tile_w+gap); y=gap+i*(tile_h+gap)
                d.rounded_rectangle(box((x,y,x+tile_w,y+tile_h)),radius=12*scale,fill=accent if icon == 0 else inner)
                cx=x+tile_w/2; cy=y+tile_h/2-8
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
                d.text(box((cx,cy+17)),localized[label] if "-zh-rTW-" in folder else label,font=font,fill=ink,anchor="mm")
        canvas.save(r/folder/f"capture_widget{suffix}_preview.png",optimize=True)
