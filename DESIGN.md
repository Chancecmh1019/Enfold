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
  canvas-dark: "#0C0E0F"
  paper-dark: "#1A1D1F"
  ink-dark: "#ECEFF0"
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

The inbox is a reading surface, not a toolbar. A dated, collapsible heading
opens onto the latest capture, at most three connected recent entries, and
a mosaic of earlier captures. An item belongs to one group only. Give the
leading item a quiet tint; let previews, not ornaments, fill the rest.
Search owns filters and layout choices. Selection stays in overflow or on
long press. Empty and busy states never masquerade as sample content.

On phones use one adaptive pane; on wider devices keep the rail and do not
reserve detail space before a selection. Bound wide reading surfaces, avoid
running through a separating hinge, and simplify at 200% font scale. Detail
may use local, contrast-checked content color; it cannot change the theme
of the inbox. A dominant action and adjacent secondary actions replace
competing banners. The capture sheet keeps capture actions in one scroll region. Backup import
stays in Settings and restore confirmation opens as a scrollable bottom sheet.

## Color, type, and surfaces

Compose's semantic roles are the shared API across the current teal-and-neutral
palette and optional Android dynamic color. Both support light and dark.
Tokens in this file describe the brand defaults; the Android equivalents
are dp and sp. All app text uses the bundled Noto Serif family with Taiwanese
Traditional Chinese coverage. Respect system font scaling, missing-glyph
fallback and unchanged user content. Use vector icons.

Content, editable fields and detail backgrounds are always opaque. Navigation
chrome is the only initial candidate for frosted or refractive treatment.
Flat is the default. See `@docs/design/GLASS.md` for the optional, phone-only
inbox experiment. Retain a solid fallback, contrast, touch targets and text
clarity; test real device frame
times and low-power behavior before enabling it. Do not label a tint or a
generic blur as Liquid Glass.

## Lifecycle and motion

Use the OS-owned Android splash and a startup surface that matches the brand
canvas. Do not insert a second splash route; existing onboarding remains
separate. Dynamic wallpaper color may differ from the native startup surface.
Read `@docs/design/MORNYE-PARITY.md` before changing reference-derived
controls and motion. On compact phones, zoom the detail page from the selected
capture; retain system Back, the finger-driven gesture, and reduced motion.
Do not add a default bounce to ordinary rows. Glass controls have a separate
spring and bounded deformation. Do not override Android animation scale.

## Review

Before shipping, inspect Home, Detail and the capture sheet on independent phone
and tablet profiles, in light and dark at 100% and 200% font scale; also check
landscape, keyboard reachability and TalkBack when available. Check hierarchy,
contrast, visible focus and scroll reachability rather than treating a build
or static token scan as visual evidence. See `@docs/design/SYSTEM.md`.
