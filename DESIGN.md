---
name: Enfold
description: An offline-first personal inbox with a quiet editorial hierarchy.
colors:
  canvas-light: "#F7F3EF"
  paper-light: "#FFFDFC"
  ink-light: "#241C19"
  primary-light: "#993B28"
  on-primary-light: "#FFFFFF"
  feature-light: "#F9DAD1"
  on-feature-light: "#41190F"
  canvas-dark: "#131110"
  paper-dark: "#24201E"
  ink-dark: "#F9EDE7"
  primary-dark: "#FFB4A3"
  on-primary-dark: "#521C12"
  feature-dark: "#712C1F"
  on-feature-dark: "#FFDAD1"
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
  card: 20px
  connected-outer: 28px
  connected-inner: 6px
  sheet: 32px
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
competing banners. The capture sheet keeps all actions in the same scroll
region, including backup import.

## Color, type, and surfaces

Compose's semantic roles are the shared API across the original warm-paper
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
