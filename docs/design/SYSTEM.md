# Enfold design system

- `design/EnfoldTheme.kt`: shared Material color roles, editorial brand
  defaults and optional platform dynamic color.
- `design/EnfoldTypography.kt`: bundled Latin and Taiwanese Traditional Chinese
  glyphs in a shared family; never substitute downloadable fonts.
- `design/Editorial.kt`: spacing, connected corners, shape morph and spring.
- `design/AdaptiveGlass.kt`: optional, bounded navigation-only backdrop capture,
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

Settings keeps appearance and backup controls visible, with related offline
processing, library tools and privacy controls in separate disclosures.
Trash stays directly reachable. Detail previews keep their original aspect
ratio and use a height-bounded fit so tall originals do not swallow actions.

See [Mornye source correspondence](MORNYE-PARITY.md) for the pinned source
lines, differences in widget engines, and the intentionally retained app
identity. The compact capture zoom replaces the earlier shared-thumbnail
crossfade on this draft.
