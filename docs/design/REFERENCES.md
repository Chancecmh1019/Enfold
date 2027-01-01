# Enfold design references

Research checkout keys below apply to every line citation. Line numbers refer to the exact revisions, including copyright headers. Sparse clones live outside Enfold. Where checkout failed, read the corresponding raw files at that revision. No third-party screenshots, code, fonts, vectors or branding from these examples are distributed with Enfold.

* OE · [X0D4N/Open-Essential](https://github.com/X0D4N/Open-Essential/tree/b6ff737e4a9e55675f229a856a5b3b6fcf4e6bf3) MIT. Paths relative to src/main/java/com/craft/capturespace/ui unless specified.
* AD · [android/androidify](https://github.com/android/androidify/tree/5ac278e5b7bfdc800229bffe0a4a93606a0f0d15) Apache 2.0. Paths relative to core/theme/src/main/java/com/android/developers/androidify/theme. Visual check of art/androidify_banner.webp.
* R and J · [android/compose-samples](https://github.com/android/compose-samples/tree/924e1b5587f54f1a8b48c39aee0f30c2f503f97d) Apache 2.0. R is Reply/app/src/main/java/com/example/reply/ui, J is Jetsnack/app/src/main/java/com/example/jetsnack/ui.
* M · [mornyeapp/Mornye](https://github.com/mornyeapp/Mornye/tree/e5de828c6817eed08348026a3b7c891afc301d50) LGPL 3.0. lib/theme/README.md 1–33, assets/readme/library-light.webp. Concepts only.

## Inbox

OE assets/library.jpg shows two independent lanes and full-width media inside each tile (目測). HomeScreen.kt 194–236 uses a horizontally scrolling filter row, staggered grid, 12 dp side insets, 8/16 dp top/bottom, 10 dp gaps and 27/33 sp headline. Components.kt 238–244 divides screen width minus 24 by 160, clamped to 2–6. EditorialHome.kt uses actual pane width and lazy stable IDs, a collapsing date and no full-span featured row. Keep filters inside Search.

## Cards

OE Components.kt 218–230, 336–405 and Theme.kt 45–51,105–113 use 20 dp radius, 240 dp cropped image, 150 dp link preview, 170 dp document slot, 14/12 dp padding, 15 sp title (3 lines), 14 sp body, 12 sp source. The optional aspect mode clamps to 0.45–1.8. M app_tokens.dart 55–65 centralizes radii 6–28 and gaps 4/8/12/16/24. EnfoldWall.kt and EnfoldMediaPreview.kt use decoded dimensions capped at 3:4–16:9 and top crop. Omit duplicate titles, network previews and fixed image heights. Use real Noto Serif weight.

## Capture sheet

OE assets/capture.jpg and ../capture/CaptureActivity.kt 149–195 group three equal actions above two, sheet radius 28 dp, padding 20 dp, gaps 10 dp, tile radius 18 dp, vertical padding 18 dp, 26 dp icon and 13 sp text separated by 8 dp. EnfoldScreen.kt keeps only supported actions, larger glyphs and a separate import row, scrollable with large text. No screen capture.

## Navigation

OE HomeScreen.kt 109–140 caps the bar at 560 dp, uses a 52 dp capsule with 4 dp inset, 8 dp gaps, 16 dp tab and 22 dp search icons, 14 sp label. AD components/HorizontalToolbar.kt 33–71 uses experimental expanded floating toolbar, 2 dp border and 8 dp gaps between toggles. Keep stable Material surfaces and selection semantics in EnfoldScreen.kt, 24 dp icons, minimum 48 dp target, separate Add. No experimental toolbar dependency.

## Detail

OE DetailScreen.kt 82–100 uses fit, width fill, 20 dp rounding for image and 360 dp cap for link media. J snackdetail/SnackDetail.kt 119–128,155–175 and Jetsnack/screenshots/screenshots.png show a 300 to 150 dp image, 24 dp margins and 20 to 0 dp bounds corners. M cover_palette.dart 169–178,408–425 samples at 112 px with fit and source-specific caching. EnfoldDetail.kt keeps the entire original rectangular, followed by attributed recognition and editable notes. No circular mask. Limit palette effects to DetailPalette.kt and avoid sampling private content.

## Tablet

R ReplyApp.kt 43–85, navigation/ReplyNavigationComponents.kt 77–103 and Reply/screenshots/compact_medium_large_displays.png switch single/dual panes by size and posture. The drawer requires expanded width and 1200 dp. EnfoldScreen.kt retains the existing 600/840 dp rail and split rules, avoids the hinge, adds lanes in wide windows, no permanent drawer.

## Transitions

AD Motion.kt 28–32 uses slowSpatialSpec, SharedElementsConfig.kt 69–143 separately has tween(600), overlay clipping and remeasurement. J components/Snacks.kt 200–245 pairs a 120 dp image with an image-specific key separate from text. M app_motion.dart 445–470 distinguishes 250/350/500 ms spatial responses, 150/250 ms effects and a 350 ms spring with bounce 0.15. In Editorial.kt and EnfoldScreen.kt bind the shared key to the media, use Compose springs and preserve predictive back cancellation. Skip custom shape morphs and bypass the scene at zero animator scale.

## Phone light comparison, pass one

[Prototype 96a1d9c](https://github.com/Chancecmh1019/Enfold/actions/runs/52939634184) compared side-by-side with OE library.jpg and the M4a phone. Synthetic ticket, poster and messages instead of project art. The reference is dark and scrolled, so this is a hierarchy comparison, not a pixel match.

1. The date/title band still consumes more vertical space than the reference filter strip. Reduce the top inset and collapse the date on scroll, retaining the Inbox heading.
2. Captions and source lines on warm beige look less distinct than the high-contrast reference. Separate paper-white cards from a warmer canvas, use a true bold face and increase metadata size. Keep narrower card gaps.
3. The bottom controls look small next to Add. Give icons 24 dp, labels Material labelLarge, and increase vertical padding while keeping a separate capture button.

[Debug resolution](https://github.com/Chancecmh1019/Enfold/actions/runs/52939143632) reports AndroidX Material 3 1.5.0 through Compose 1.13.0. No dependency upgrade or Expressive-only calls. Stable Surface, Icon and selection semantics allow multiline labels.

## Handoff

Inbox opens a full-width staggered grid, Search owns filters, and a selected
source opens in place on narrow screens or beside the grid on wider ones.
Collections own membership. Settings leads to Trash, queue, recovery, models,
connections, daily focus and action review. Use 8/12/16/24 dp spacing, 20 dp
cards, a 32 dp sheet, minimum 48 dp controls, 24 dp destination icons and
32 dp capture glyphs. Material surface roles and Noto Serif come from design/.
The press spring shrinks to 96 percent. Zero animator scale bypasses the
shared scene. M02/14/16 use lazy item animation. M06/07 rely on press and
Material sheet behavior. M10 has focus handling without a dedicated morph.
M12 displays live amplitude. M17 drag grouping and Glass are absent.
Test clipping at 200 percent, directional focus, TalkBack and frame pacing on
target devices before release.

### Settings hierarchy for the performance redesign

The owner's two current screenshots confirm that the repeated full-width
tiles give memory, models, privacy text, licenses and Trash the same visual
weight. About already opens privacy and third-party notices; keep that route
and remove both duplicate entries from Settings (including the policy shortcut
inside Privacy and connections). Do not remove actionable per-item privacy.

At M's pinned revision, `settings_tab.dart:915–985` gives search and the profile
row distinct roles, then spaces groups rather than making every destination
a full-size tile. `settings_tab.dart:1378–1406` gives individual categories
small icon backgrounds, 24 px on phone and 20 px on desktop. The row
implementation in `lib/widgets/settings_category_row.dart` separates a
title-only row from the subtitle case. Use the hierarchy, not its assets.

Enfold wireframe: one larger status surface for on-device AI, showing
availability and the most useful next action; compact linked rows beneath
Library, Capture, On-device AI and About/Diagnostics; allow an explanatory
row to grow only when needed, with reading-width bounds on tablet. The existing
About sheet is the single entry point for policy and notices. At 200% font size
all rows may wrap, without a fixed-height text box or duplicate destinations.
Implement and compare screenshots after the measurement and performance steps;
this entry is planning, not visual validation.

## Settings overview

Mornye `settings_tab.dart` 915–982 gives a distinct, taller profile entry
room above compact category groups; 1378–1406 gives categories their own
small icon tile. Its `settings_category_row.dart` keeps the icon and chevron
beside the text, rather than making each category a promotional tile.
Enfold uses one taller on-device model entry and smaller connected rows in
three named groups. The overview stays one column on phones and switches
to two bounded columns only with enough space and normal text size.
Enfold does not copy Mornye's profile, icon artwork, layout code or colors.
Privacy policy and licenses are reachable from About only. Personal terms
are edited in Settings using the existing on-device preference; a voice
item keeps the saved terms as transcript insertion shortcuts, not an
editor for global settings and not an automatic recognition dictionary.

### Capture titles

Cards and details use the organizer's existing generated title when the
stored title is blank or still matches its initial first line or filename.
Only a genuinely pending job shows “Generating title”; unavailable work
leaves the heading blank. A distinct user title always takes precedence.
The title is a display projection, not an overwrite of the stored title
or attachment name. Derived titles do not change backup contents or the
search index. Visible components subscribe only to their own title updates.

### Inbox scroll edge

[Apple's Liquid Glass adoption guide](https://developer.apple.com/documentation/TechnologyOverviews/adopting-liquid-glass)
separates scroll-edge legibility from the material of floating controls.
Enfold uses a blurred and shaded backdrop on the pinned header, without
the button-like reflective rim. Interactive controls remain distinct and
the body retains its original text scale.
