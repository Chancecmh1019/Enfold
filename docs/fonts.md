# Offline typography

`androidApp/src/main/res/font/enfold_serif_regular.ttf` is a statically
instanced, merged TrueType resource derived from Noto Serif and Noto Serif TC.
The derived font is named **Enfold Serif**. It uses the Noto Serif glyph on
overlapping code points, and otherwise uses the Noto Serif TC glyph. This
gives an English/Traditional Chinese run the same bundled source glyphs on
API 26–28 as on later Android versions, without relying on Android 29's custom
fallback builder or inferring script from the UI locale.

The unmodified SIL Open Font License 1.1 notices are packaged alongside the
app under `assets/font-licenses/`. Neither upstream notice includes a
specific Reserved Font Name declaration. The derivative uses a distinct
family name regardless and is distributed under the same OFL.

## Pinned inputs and derivative

Google Fonts tree:
[`d50d12f162efc7bde4ce60f64b03949c56c9f317`](https://github.com/google/fonts/tree/d50d12f162efc7bde4ce60f64b03949c56c9f317).
The exact input file paths and SHA-256 digests are:

| Input | SHA-256 |
| --- | --- |
| `ofl/notoserif/NotoSerif[wdth,wght].ttf` | `4d8e6761424656867019081a1a01336f3cb086982682698714054fc33f782713` |
| `ofl/notoseriftc/NotoSerifTC[wght].ttf` | `0077e18f57c6908f4a000969880940bdb0dad057c0e8d98b49dc364c3d1b09c6` |
| [Unicode 17.0 emoji-data.txt](https://www.unicode.org/Public/17.0.0/ucd/emoji/emoji-data.txt) | `2cb2bb9455cda83e8481541ecf5b6dfda66a3bb89efa3fa7c5297eccf607b72b` |

The derivative was prepared with FontTools 4.61.1: instantiate each variable
font at weight 400 (and width 100 for Noto Serif), retain the primary cmap
from Noto Serif, retain only the remaining source cmap from Noto Serif TC,
exclude Unicode Emoji mappings except the ASCII keycap stems, remove hinting
and unused vertical/variation metadata, merge the two static faces, and
rename the resulting family. No subset based on app strings is used.
Ordinary text, imported material and editable fields share one family.
System font fallback remains available for emoji, unmapped glyphs and the
keycap sequences. The app does not ship or replace a color emoji font.

There are 23,108 mapped code points (2,959 primary and 20,149 source fallback).
The second face, enfold_serif_bold.ttf, uses the same pinned inputs, width 100
and weight 700. FontTools 4.61.1 selects the regular cmap (Latin first), removes
hinting, instantiates and merges. Both faces have identical 23,108 code points.
The bold face is 10,092,856 bytes, SHA-256
e8b8430fe59ba0c5deaf8817610a8ae9bccf869b22a041ff542617bf1dc019b2.
Synthesis is disabled. The regular output file is 10,215,904 bytes and has
SHA-256
`6fe6deefbf547e0a500486d9cc44cc1cc8fe4fccd3efb289a453023ddd01271d`.
APK and AAB packaging sizes should be measured on the built artifacts.

## Japanese and Korean interface families

These four offline OTF files are unmodified region-specific Noto Serif faces
from [Noto CJK Serif 2.003](https://github.com/notofonts/noto-cjk/releases/tag/Serif2.003)
at commit `9b0f1436e455d902de067a2501422e5dc71ad16b`. The upstream OFL notice
is packaged as `assets/font-licenses/NotoSerifJP-KR-OFL.txt`. The existing
Enfold Serif remains the default, including for Taiwan Traditional Chinese.

| Upstream face under `Serif/SubsetOTF/` | SHA-256 |
| --- | --- |
| `JP/NotoSerifJP-Regular.otf` | `2c9a12dbd4f2408c4610c7ee84a108b62d7236c3775baed618c64d9cb44b2f04` |
| `JP/NotoSerifJP-Bold.otf` | `1e03488a0d5e819f07fcd74f54703a7961ba466d3ae900f8a2a730541e6d4543` |
| `KR/NotoSerifKR-Regular.otf` | `5ea012e15cb7eacc1f680aee1703f3b164791b1443ea3e52b65080cca5d179cf` |
| `KR/NotoSerifKR-Bold.otf` | `263408609ef416d597718ea91055379867d3e7086fa32f049996995d4e715e55` |
