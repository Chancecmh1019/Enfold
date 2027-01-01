#!/usr/bin/env python3
"""Convert pinned Open Peeps SVGs and original scenery to offline Android vectors."""

import argparse
import hashlib
from pathlib import Path
import re
from xml.etree import ElementTree as ET

ANDROID = "http://schemas.android.com/apk/res/android"
SVG = "http://www.w3.org/2000/svg"
ROOT = Path(__file__).resolve().parents[1]
WIDTH, HEIGHT = 344, 136
SOURCES = {
    "welcome": ("5e532a2aeba259dc7140a0e2_peep-1.svg", "e13aab7eadf45db5feb55d50f1812baf7de88f34b34580ed47055185a3d12f39"),
    "capture": ("5e5354a47488c290a747829e_peep-31.svg", "928827406eda27580031406b2b2f9e1c3ef6b8ed67dcdbb551ad35eed285a503"),
    "permissions": ("5e5355ed4600809f5a8dad51_peep-37.svg", "b0043fdd7c6d83d0b01399b5557a16cf34efb6f9ebc85ddc2f153e6e28c6bee3"),
    "appearance": ("5e535d14550b766b43f85cf9_peep-98.svg", "59ea109be235d403a5665c80384c4fa315a1297f414a7faba2c5b26f6cbb6bb2"),
    "models": ("5e53570264109d16a7014c37_peep-46.svg", "ee843e95d1d35c1404836602c472526cc5e841147657b8bec3c0e5d54eb4602a"),
    "restore": ("5e535c5dc67e79290b963f98_peep-92.svg", "9c74f3ca77d9e113a0d0c75d0c45b45a2d6f21c98582026423fb36b48a76841b"),
    "ready": ("5e5359d28becbf257453bece_peep-70.svg", "4174c76c4c2eb4e7e21185251c86d5cdddf5cb2538711161855ba50fa3206377"),
}
# Each stage has a loose silhouette, plus short uninterrupted frame segments.
BACKDROPS = {
    "welcome": ("M56,82 C50,55 74,35 108,35 C138,35 149,42 174,37 C206,29 268,44 283,68 C293,85 281,110 255,114 L96,114 C75,114 59,104 56,82 Z",
                "M65,66 V43 Q65,33 77,33 H92 M260,88 V106 Q260,115 249,115 H233"),
    "capture": ("M63,74 C67,52 93,42 125,40 C161,38 170,29 208,36 C247,43 277,61 276,84 C274,103 254,114 227,115 H107 C82,115 58,103 63,74 Z",
                "M70,67 V50 Q70,43 80,43 H94 M266,91 V107 Q266,113 255,113 H239"),
    "permissions": ("M63,77 C67,57 89,45 111,37 C142,27 174,42 194,38 C226,31 260,46 276,69 C288,88 270,113 243,114 H111 C82,114 58,101 63,77 Z",
                    "M76,66 V44 Q76,34 86,34 H106 M259,88 V107 Q259,114 247,114 H230"),
    "appearance": ("M61,78 C63,58 79,50 105,48 C140,45 156,26 192,34 C238,44 269,50 281,76 C292,101 269,115 245,115 H106 C83,116 59,101 61,78 Z",
                   "M72,74 V51 Q72,42 84,42 H104 M274,88 V106 Q274,115 263,115 H248"),
    "models": ("M53,79 C55,55 81,43 106,43 C133,43 155,35 189,36 C226,37 271,48 286,72 C304,102 280,114 254,114 H97 C72,114 50,104 53,79 Z",
               "M66,69 V47 Q66,37 78,37 H98 M276,88 V106 Q276,114 264,114 H239"),
    "restore": ("M65,76 C70,53 89,46 120,42 C149,38 168,39 191,39 C223,38 255,47 274,70 C293,94 278,114 251,115 H104 C81,115 59,104 65,76 Z",
                "M75,66 V45 Q75,36 86,36 H103 M268,88 V108 Q268,115 257,115 H238"),
    "ready": ("M60,77 C63,55 85,42 116,44 C149,46 170,33 195,37 C229,40 262,53 278,76 C292,97 274,114 250,115 H103 C72,115 56,102 60,77 Z",
              "M67,70 V48 Q67,39 78,39 H95 M270,91 V108 Q270,115 259,115 H242"),
}
# Scale is uniform; a negative X mirrors the character toward its prop.
FIGURES = {
    "welcome": (75, 2, .42, 1),
    "capture": (254, 0, .42, -1),
    "permissions": (75, 2, .42, 1),
    "appearance": (256, 9, .41, -1),
    "models": (65, 5, .41, 1),
    "restore": (77, 0, .42, 1),
    "ready": (252, 1, .42, -1),
}
LIGHT = {
    "ink": "#263131", "paper": "#FAF7ED", "frame": "#6C7875", "soft": "#CBD9CF",
    "welcome": "#DCE6DB", "capture": "#DBE4EC", "permissions": "#E9DED2",
    "appearance": "#E7DFEA", "models": "#DAE4E4", "restore": "#E8E1CE", "ready": "#DDE7D8",
}
DARK = {
    "ink": "#D7E0DA", "paper": "#292D2C", "frame": "#7D8C87", "soft": "#435752",
    "figure_ink": "#67776F", "figure_paper": "#D0D3C8",
    "welcome": "#34443A", "capture": "#35424D", "permissions": "#51443A",
    "appearance": "#473B4D", "models": "#32494A", "restore": "#4C4635", "ready": "#3A4A36",
}
# Original Enfold props. Paths use the same unscaled coordinate space.
PROPS = {
    "welcome": [
        ("M188,50 L220,44 Q224,43 226,48 L232,73 L199,82 Z", "soft", "ink"),
        ("M180,58 L214,55 Q218,54 219,58 L224,85 L190,90 Z", "paper", "ink"),
        ("M177,74 H230 L234,98 Q234,102 230,102 H174 Q170,102 170,98 L175,77 Q175,74 177,74 Z", "paper", "ink"),
        ("M171,89 H190 L194,94 H207 L212,89 H233", "none", "ink"),
        ("M187,65 L209,63", "none", "frame"),
    ],
    "capture": [
        ("M108,46 Q108,42 113,42 H134 Q139,42 139,46 V100 Q139,105 135,105 H113 Q108,105 108,100 Z", "paper", "ink"),
        ("M113,57 H134 V89 H113 Z", "soft", "none"),
        ("M116,68 V61 H121 M126,61 H132 V68 M116,78 V85 H121 M126,85 H132 V78", "none", "ink"),
        ("M121,48 H126 M121,98 H126 M99,58 L93,53 M99,72 H92 M148,56 L154,51", "none", "frame"),
        ("M122,72 L125,75 L129,69", "none", "frame"),
    ],
    "permissions": [
        ("M209,44 Q222,50 232,51 V70 Q231,89 209,101 Q187,90 186,70 V51 Q198,49 209,44 Z", "paper", "ink"),
        ("M203,66 V62 Q203,57 209,57 Q215,57 215,62 V66 M200,66 H218 V81 H200 Z", "soft", "ink"),
        ("M209,72 V76 M240,61 H245 M241,76 L245,78", "none", "frame"),
    ],
    "appearance": [
        ("M107,91 L86,60 L104,50 L124,83 Z", "soft", "ink"),
        ("M111,57 L129,51 L140,88 L119,94 Z", "paper", "ink"),
        ("M107,65 H145 V98 H107 Z", "paper", "ink"),
        ("M112,70 H140 V84 H112 Z", "soft", "none"),
        ("M114,91 H127 M133,91 H138", "none", "frame"),
    ],
    "models": [
        ("M212,49 Q212,45 216,45 H237 Q241,45 241,49 V101 Q241,105 237,105 H216 Q212,105 212,101 Z", "paper", "ink"),
        ("M216,57 H237 V91 H216 Z", "soft", "none"),
        ("M220,65 H232 M220,71 H232 M220,78 H228 M220,84 H233 M223,98 H230", "none", "ink"),
        ("M247,61 H257 M247,70 H252 M192,53 L197,49 L202,53 M197,49 V59", "none", "frame"),
    ],
    "restore": [
        ("M179,73 H230 V99 Q230,102 227,102 H182 Q179,102 179,99 Z", "paper", "ink"),
        ("M176,65 H233 V74 H176 Z", "soft", "ink"),
        ("M197,83 H212", "none", "ink"),
        ("M196,52 C202,43 218,41 227,50 C231,54 233,58 233,62 M225,58 L233,62 L237,55", "none", "ink"),
        ("M188,47 L185,44 M187,55 L181,55", "none", "frame"),
    ],
    "ready": [
        ("M106,54 L137,50 Q141,50 142,55 L145,78 L111,83 Z", "paper", "ink"),
        ("M121,63 L126,68 L133,59", "none", "ink"),
        ("M103,77 H145 L153,98 H99 Z", "soft", "ink"),
        ("M99,91 H116 L120,95 H132 L136,91 H151", "none", "ink"),
        ("M145,50 L150,45 M151,59 L159,57 M102,47 L98,42", "none", "frame"),
    ],
}


def artwork(path, expected):
    data = path.read_bytes()
    if hashlib.sha256(data).hexdigest() != expected:
        raise ValueError(f"Hash mismatch for {path.name}")
    root = ET.fromstring(data)
    if root.get("viewBox") != "0 0 240 324":
        raise ValueError(f"Unexpected viewport: {path.name}")
    paths = []

    def walk(element, x=0.0, y=0.0, fill="none", fill_rule="nonzero"):
        kind = element.tag.split("}")[-1]
        if kind not in {"svg", "g", "path", "title", "desc"}:
            raise ValueError(f"Unexpected SVG element: {kind}")
        fill = element.get("fill", fill)
        fill_rule = element.get("fill-rule", fill_rule)
        transform = element.get("transform")
        if transform:
            values = re.fullmatch(r"translate\((-?[\d.]+), ?(-?[\d.]+)\)", transform)
            if values is None:
                raise ValueError(f"Unexpected transformation: {transform}")
            x, y = x + float(values[1]), y + float(values[2])
        if kind == "path":
            if fill not in {"#000000", "#FFFFFF"} or fill_rule not in {"evenodd", "nonzero"}:
                raise ValueError(f"Unexpected artwork paint in {path.name}")
            paths.append((element.attrib["d"], "ink" if fill == "#000000" else "paper", x, y, fill_rule))
        for node in element:
            walk(node, x, y, fill, fill_rule)

    walk(root)
    return paths


def path_node(parent, path, fill, stroke, preview, rule="nonzero"):
    if preview:
        return ET.SubElement(parent, "path", {"d": path, "fill": fill, "fill-rule": rule, "stroke": stroke,
                                                "stroke-width": "1.65", "stroke-linejoin": "round",
                                                "stroke-linecap": "round"})
    values = {"pathData": path, "fillColor": "#00000000" if fill == "none" else fill,
              "fillType": "evenOdd" if rule == "evenodd" else "nonZero"}
    if stroke != "none":
        values.update(strokeColor=stroke, strokeWidth="1.65", strokeLineJoin="round", strokeLineCap="round")
    return ET.SubElement(parent, "path", {"android:" + k: v for k, v in values.items()})


def group(parent, x, y, preview, sx=1, sy=1):
    if preview:
        return ET.SubElement(parent, "g", {"transform": f"translate({x:.6f} {y:.6f}) scale({sx} {sy})"})
    return ET.SubElement(parent, "group", {"android:translateX": f"{x:.6f}", "android:translateY": f"{y:.6f}",
                                          "android:scaleX": str(sx), "android:scaleY": str(sy)})


def scene(stage, paths, palette, preview=False):
    if preview:
        node = ET.Element("svg", {"xmlns": SVG, "width": str(WIDTH), "height": str(HEIGHT),
                                   "viewBox": f"0 0 {WIDTH} {HEIGHT}"})
    else:
        node = ET.Element("vector", {"xmlns:android": ANDROID, "android:width": f"{WIDTH}dp",
                                      "android:height": f"{HEIGHT}dp", "android:viewportWidth": str(WIDTH),
                                      "android:viewportHeight": str(HEIGHT)})
        node.append(ET.Comment(" Generated by scripts/build-onboarding-peeps.py; source and CC0 in docs/design/OPEN-PEEPS.md. "))
    field, frame = BACKDROPS[stage]
    path_node(node, field, palette[stage], "none", preview)
    path_node(node, frame, "none", palette["frame"], preview)
    x, y, scale, direction = FIGURES[stage]
    figure = group(node, x, y, preview, scale * direction, scale)
    for path, fill, local_x, local_y, rule in paths:
        path_node(group(figure, local_x, local_y, preview), path, palette.get(f"figure_{fill}", palette[fill]), "none", preview, rule)
    for path, fill, stroke in PROPS[stage]:
        path_node(node, path, palette.get(fill, fill), palette.get(stroke, stroke), preview)
    ET.indent(node, space="    ")
    return ET.tostring(node, encoding="unicode", xml_declaration=False) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("sources", type=Path, help="Directory containing the seven exact official SVG downloads")
    parser.add_argument("--output", type=Path, default=ROOT / "androidApp/src/main/res/drawable")
    parser.add_argument("--preview", type=Path, help="Optional SVG contact-sheet inputs for development review")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    if args.preview:
        args.preview.mkdir(parents=True, exist_ok=True)
    for stage, (name, expected) in SOURCES.items():
        paths = artwork(args.sources / name, expected)
        for suffix, palette in [("light", LIGHT), ("dark", DARK)]:
            basename = f"onboarding_peep_{stage}_{suffix}"
            (args.output / f"{basename}.xml").write_text(scene(stage, paths, palette), encoding="utf-8")
            if args.preview:
                (args.preview / f"{basename}.svg").write_text(scene(stage, paths, palette, preview=True), encoding="utf-8")


if __name__ == "__main__":
    main()
