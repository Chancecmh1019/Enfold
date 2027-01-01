---
name: Enfold
description: An offline-first personal inbox with a quiet editorial hierarchy.
colors:
  canvas-light: "#F2F4F5"
  paper-light: "#FFFFFF"
  ink-light: "#14181A"
  primary-light: "#0B6B58"
  on-primary-light: "#FFFFFF"
  feature-light: "#CDEDE2"
  on-feature-light: "#00201A"
  canvas-dark: "#1B1B1B"
  paper-dark: "#232323"
  ink-dark: "#E8E8E8"
  primary-dark: "#7FDBC2"
  on-primary-dark: "#00382D"
  feature-dark: "#0F4F42"
  on-feature-dark: "#CDEDE2"
typography:
  headline:
    fontFamily: Noto Serif
    fontSize: 34px
    fontWeight: 700
  body:
    fontFamily: Noto Serif
    fontSize: 15px
    fontWeight: 400
rounded:
  card: 28px
  connected-outer: 28px
  connected-inner: 6px
  sheet: 40px
spacing:
  tiny: 4px
  small: 8px
  medium: 12px
  large: 16px
  section: 24px
components:
  feature-card:
    backgroundColor: "{colors.feature-light}"
    textColor: "{colors.on-feature-light}"
    typography: "{typography.headline}"
    rounded: "{rounded.sheet}"
---

## Hierarchy

The inbox is a chronological reading surface. Use a stable newest-first list,
grouped by date, with a visible type and time on every row. A capture appears
once and retains the same visual treatment; do not promote the newest item to
an oversized card. Use one whole-row tap to open; use long press for selection
or the visible overflow action. Inbox, Collections and Settings open with a left-aligned title set into the
canvas. A large title settles into a compact header as the body actually
scrolls on Inbox and Collections. Settings uses a compact heading from the
start; its subpages share one pinned title and Back row above the scrolling
content. Use a borderless, rounded lower edge with a frosted backdrop on
supported devices, or an opaque tonal surface otherwise. The Inbox utility
row stays reachable under the title; selection takes its place. Collections
uses the same fixed selection row and card indicators. Long press selects the
card instead of opening an anchored menu; system Back or Cancel clears selection.

On phones use one adaptive pane; on wider devices keep the rail and do not
reserve detail space before a selection. Bound wide reading surfaces, avoid
running through a separating hinge, and simplify at 200% font scale. Detail
may use local, contrast-checked content color; it cannot change the theme
of the inbox. A dominant action and adjacent secondary actions replace
competing banners. The capture sheet keeps capture actions in one scroll region. Backup import
stays in Settings and restore confirmation opens as a scrollable bottom sheet.

## Color, type, and surfaces

Compose's semantic roles are the shared API across the current teal-and-neutral
palette and optional Android dynamic color. Both support light and dark. Dark content uses neutral backgrounds, with wallpaper color reserved for accents.
Tokens in this file describe the brand defaults; the Android equivalents
are dp and sp. All app text uses the bundled Noto Serif family with Taiwanese
Traditional Chinese coverage. Respect system font scaling, missing-glyph
fallback and unchanged user content. Use vector icons.

Content, editable fields and detail backgrounds are always opaque. Navigation
chrome is the only initial candidate for frosted or refractive treatment.
Device color and navigation glass start in automatic mode and can be turned
off in Settings. Theme defaults to following Android; Light and Dark are
explicit overrides. Settings and Trash reserve dock space rather than
putting their last control under the floating navigation.
Keep a solid navigation fallback when the device cannot render glass, flags low RAM,
uses battery saving, or requests increased contrast. System wallpaper color is used
where Android supports it; otherwise use the brand palette. Material renders only
under the compact navigation controls, not through the foreground icons, the list
or the detail surface. Real device optical and performance checks remain required. Do not label a tint or a
generic blur as Liquid Glass.

## Form actions

Place explicit Save or apply actions at the trailing edge at the end of a form.
Put Cancel or another secondary choice before the primary action. Stacked lines
at large font scales still align to the trailing edge. Keep existing autosave
flows, native pickers, capture send buttons, and distinct full-width
confirmation or export actions in their established positions.

## Lifecycle and motion

Use the OS-owned Android splash and a startup surface that matches the brand
canvas. Do not insert a second splash activity. The in-place launcher handoff
uses the Enfold mark and a short green arc; first launch adds a one-time original
illustration before the existing language-first onboarding. Direct capture skips
the handoff. See `@docs/design/LAUNCH-MOTION.md`. Dynamic wallpaper color may
differ from the native startup surface.
Read `@docs/design/MORNYE-PARITY.md` before changing reference-derived
controls and motion. Open the selected capture without a zoom or page slide. Keep navigation
selection stationary and tap-driven. Inside Collections, slide content left to
open a collection and right to return, without moving the dock or replaying the
tab transition. Returning from Inbox or Settings always opens the Collections
directory instead of the previously open collection. Use the short visible “Add” label inside a collection, with a
descriptive accessible name. Use platform sheet motion and block a
busy sheet from dismissing rather than hiding and reopening it. Glass is stationary and automatic on eligible windows. Do not override Android animation scale.

## Review

Before shipping, inspect Home, Detail and the capture sheet on independent phone
and tablet profiles, in light and dark at 100% and 200% font scale; also check
landscape, keyboard reachability and TalkBack when available. Check hierarchy,
contrast, visible focus and scroll reachability rather than treating a build
or static token scan as visual evidence. See `@docs/design/SYSTEM.md`.
