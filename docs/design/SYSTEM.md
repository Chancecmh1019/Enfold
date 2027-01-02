# Enfold design system

- `design/EnfoldTheme.kt`: shared Material color roles, editorial brand
  fallback and automatic platform dynamic color.
- `design/EnfoldTypography.kt`: bundled Latin and Taiwanese Traditional Chinese
  glyphs in a shared family; never substitute downloadable fonts.
- `design/Editorial.kt`: spacing, connected corners, shape morph and spring.
- `design/AdaptiveGlass.kt`: automatic, bounded navigation-only backdrop capture,
  original shader, display capability and power/contrast fallback.
- `design/Controls.kt`: reusable icon-only controls and their accessible labels
  and tooltips.
- `design/DetailPalette.kt`: local derived colors, contrast checks and fallback
  ink. Do not propagate detail colors into other destinations.
- `EditorialHome.kt`, `EnfoldWall.kt`, `EnfoldDetail.kt` and `EnfoldScreen.kt`:
  consume the theme and shared controls; do not reimplement chrome behavior.

The [Mornye theme guide](https://github.com/mornyeapp/Mornye/blob/main/lib/theme/README.md)
and [its design tests](https://github.com/mornyeapp/Mornye/blob/main/test/design_system_test.dart)
are architectural references for shared roles, bounded exceptions and source
checks. This is original Compose implementation, not a port of their code,
assets or visual identity. The [DESIGN.md specification](https://github.com/google-labs-code/design.md/blob/main/docs/spec.md)
informs the front matter; it is alpha. The repository's Python check does
not depend on a floating npm package and is enforcement for Enfold, not a
general implementation of that specification.

The design check validates selected brand pairs, startup color consistency
and the migrated source scope. A literal scanner cannot establish runtime
contrast for every pair, platform motion settings, or whether a screen feels
coherent. Screenshot inspection and device checks remain separate.

Settings is one directory of full-width destinations grouped by purpose.
Data contains Backup and export, Storage, and Trash. Capture and recognition
contains automatic OCR, the queue, widget and Quick Settings help. Appearance,
Privacy and permissions, and About group related controls. Screen protection
and notification controls stay in Settings. Edit a single item’s privacy from
its detail menu; Settings has no separate affected-items overview. Optional model
routes appear only when the capability can run; developer diagnostics require
a development build. Back from a Settings
subpage keeps the directory scroll state. Entering Settings from another
primary tab always opens the directory at the top. Item-specific organization tools have a separate page
and do not expand the details layout. Trash stays directly reachable. Detail previews keep their original aspect
ratio and use a height-bounded fit so tall originals do not swallow actions.

See [Mornye source correspondence](MORNYE-PARITY.md) for the pinned source
lines, differences in widget engines, and the intentionally retained app
identity. For the interaction correction, Mornye's `_navigateTo` in
[settings_tab.dart](https://github.com/mornyeapp/Mornye/blob/e5de828c6817eed08348026a3b7c891afc301d50/lib/screens/settings/settings_tab.dart#L647-L710)
was the reference for navigation, not an expandable list of unrelated buttons.
Its [album header](https://github.com/mornyeapp/Mornye/blob/e5de828c6817eed08348026a3b7c891afc301d50/lib/widgets/album_detail_header.dart)
keeps art with real content and gives wider layouts a separate composition.
Enfold uses original Compose components, not Dart source or artwork, and
does not use zoom for opening captures.

Use the Enfold three-by-three dot brand mark for the launcher, themed Android
launcher and onboarding. The system launch screen uses the launcher icon.
The red lower-right dot remains in full color; the themed icon follows the
Android palette. Do not substitute the brand mark for navigation or action icons.

The text-capture composer floats above the keyboard, with a scrim, a rounded
input surface, the existing voice entry, an accessible submit arrow and a
separate Cancel action. It uses the existing draft and capture model.

The Inbox and Collections overview use
`design/PrimaryHeader.kt`. Settings uses a compact static heading; its
subpages and Trash align the same title style beside Back. A single accessible title sits low in the open
canvas and shrinks with actual content scroll, not unconsumed finger travel.
Short windows start compact. On scroll, a clipped, borderless frost lets the
body pass visually below the title and protects it from accidental taps;
low-power, high-contrast and unsupported devices get an opaque tonal surface.
Foreground text and controls are not blurred. The Inbox keeps horizontally
scrollable neutral type pills, fixed search and overflow. In selection mode,
batch actions replace only the filter/action slot; the title, card positions,
and scroll padding stay unchanged. Nested pages keep their own
back and title controls.

Order is newest first with a stable
tie-breaker. The wall uses variable-height cards, with locally stored previews
above titles and notes or recognized text; items without local media do not gain
placeholder illustrations or network thumbnails. At large font sizes and very
narrow widths it uses one readable column.

The capture menu groups note, voice and files above camera and gallery on
regular phone widths. Large type and tight windows use a scrollable single
column. The recording panel uses the measured input level and elapsed time;
it does not display a simulated waveform or unimplemented bookmark control.
Saved voice items group playback in one surface and keep original transcript
text visually distinct from the editable correction.

Transition policy: one Settings transition owner stays mounted above the
saved state of each page; all internal rows and nested routes use the same
short slide and fade, reversed on Back, without moving the navigation chrome.
Trash uses the same reveal at the tab host. Reduced motion bypasses the reveal; inbox additions fade in without animated rearrangement or ghost cards;
navigation highlights blend in place. The quick note composer rises a few dp
without moving the keyboard or parent layout. Recording and transcription
reveal only once per state, and the meter follows real microphone samples.
Compose motion uses its system-scaled frame clock, with no artificial delays
in focus, save, or capture. Existing capture-to-detail gestures are unchanged.

When the inbox is shown in a single pane, capture details open in a tall
Material bottom sheet above the still-mounted grid. The close button, swipe
dismissal and system Back share the existing edit-flush close path. The
expanded and split foldable detail layouts still open in their own pane.

The detail action row trades width between the pressed button and its immediate
neighbors, inspired by the reference's connected press handling but implemented
in Compose. At increased font sizes the vertical group does not change layout.
The bottom Add control rotates its asymmetric shell in response to consumed
vertical scroll; its glyph, label, and touch target remain stationary. It does
not spin while idle. Scroll feedback observes consumed content distance, not
finger travel or unconsumed overscroll; dragging against either edge cannot
change the angle. A fling turns the face only while the content moves. The shared button rim is a painted finish, not a claim of
refraction: only controls with a captured backdrop use the navigation lens.

Filled, toned, outlined, text and icon Material buttons use shared app
adapters for the interaction finish. Platform controls and destructive
semantics remain unchanged; power saver, high contrast and unsupported
devices retain the solid Material controls. The finish never blurs text.

Single-pane detail uses a neutral canvas with a fixed close/title/menu row
and one independently scrolling content column. Opening a card no longer
fills it with the selection color. The drag rail and visible header remain
reachable while reading; swiping the content at its top can dismiss the
sheet. Tools live in the overflow, and recognition history stays below the
current text rather than competing with the original and its actions.

Compact navigation has a maximum width for the whole band, including Add,
and centers as one unit. The standard band is 304 dp; it expands at large
type. Add uses a rounded six-sided face with a fixed hit region. Only its
surface rolls with consumed vertical scroll, and the same shape clips the
glass when the hardware backdrop renderer is active.

The compact navigation pill accepts horizontal drags, independent of the
Add control and vertical content scroll. A completed drag crosses at most
one destination; it does not wrap at the ends. Inactive tabs clear their
highlight immediately, so neither a tap nor a swipe briefly lights two tabs.

Detail editing, recognition history, action review, extracted facts and map
handoff share one scrolling detail surface. The only explicit dismissal
control is the fixed X in phone detail; the sheet still handles drag and
system Back. External calendar/map actions require an explicit final button;
map queries are entered by the user rather than guessed from the first line.

Collections has a direct creation field. Settings groups related controls
inline on their destination instead of nesting cards or adding one-control
pages. The About action lives in Settings, not the floating dock. System pickers, authenticated backup confirmation
and permanent deletion confirmation are distinct safety boundaries.

Trash uses a fixed, full-width bottom selection toolbar. Its 40 dp upper
corners follow the sheet shape; the bottom edge stays flush with the window.
The centered action row and its wrapping behavior do not change with the shape.
