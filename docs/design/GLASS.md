# Adaptive navigation glass: scoped experiment

Primary reference: Mornye at [e5de828](https://github.com/mornyeapp/Mornye/tree/e5de828c6817eed08348026a3b7c891afc301d50).
The clean source checkout was inspected, not built. Mornye pins
`liquid_glass_widgets 1.32.1`. Its pinned package archive was checked against the
SHA-256 in the lockfile. Its Flutter/Impeller renderer and reusable components
are not a Compose dependency.

| Reference behavior | Enfold implementation or remaining work |
| --- | --- |
| Semantic theme roles and original controls | Keep the Enfold palette, fonts, vectors and shared Compose primitives. |
| Bounded rest lens; distinct frosted and opaque paths | Capture only the Enfold inbox drawing layer. Sample a padded capsule with original Android AGSL on supported phones, keep foreground text separate, and use a bounded blur on API 31–32. Fall back if shader creation fails. |
| Lightweight rendering while chrome moves | Use the shared press spring. Transition to the frosted path while the navigation capsule changes shape; return to the lens after it settles. |
| Capability and accessibility policy | Opt in from Appearance. Fall back on old Android, software renderers, low-memory devices, power saver and elevated system contrast. Animator-disabled mode avoids the lens. Tablets, folds, detail, other screens and system surfaces do not gain glass. |
| Grouped popup, tab-switch lenses, mini-player and shared routes | Not equivalent. No music-specific components or arbitrary Flutter routes in Enfold. Other controls, live lens morphing, system animation coverage and visual/performance parity remain open. |

[Chrome policy](https://github.com/mornyeapp/Mornye/blob/e5de828c6817eed08348026a3b7c891afc301d50/lib/widgets/mornye_chrome.dart)
and [visual tests](https://github.com/mornyeapp/Mornye/blob/e5de828c6817eed08348026a3b7c891afc301d50/integration_test/mornye_liquid_glass_test.dart)
informed the separation of foreground, bounded backdrop and performance
tiers. No reference shader, layout, assets, code, or presets were ingested into
Enfold. The compositor uses a transient render layer, not screen capture or
files, and does not change the capture store or permissions.

Use the emulator workflow to compare flat, enabled, scrolled and battery
saver screenshots. This is not a device performance benchmark or equivalence
test. Before default enablement, add a pixel probe for displacement versus
flat and frosted, verify foreground sharpness, and measure frame timing on
physical devices with divergent GPUs.

## First launch

Mornye separates first-time setup and its tutorial from the main shell, and
treats the appearance preview as state that is committed explicitly. Enfold's
full-screen welcome likewise renders before the inbox on a fresh launch.
The first screen introduces capture, leads to real appearance choices,
and exposes backup restore through the same validated import and preview
as Settings. Setup can be skipped, does not request an account or permission,
and never returns after completion. Existing users are not forced to repeat
it. The welcome illustration is original vector drawing, not borrowed artwork
or a second operating-system splash.
