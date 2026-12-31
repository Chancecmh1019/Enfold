# Adaptive navigation glass

Primary reference: Mornye at [e5de828](https://github.com/mornyeapp/Mornye/tree/e5de828c6817eed08348026a3b7c891afc301d50).
The clean source checkout was inspected, not built. Mornye pins
`liquid_glass_widgets 1.32.1`. Its pinned package archive was checked against the
SHA-256 in the lockfile. Its Flutter/Impeller renderer and reusable components
are not a Compose dependency.

| Reference behavior | Enfold implementation or remaining work |
| --- | --- |
| Semantic theme roles and original controls | Keep the Enfold palette, fonts, vectors and shared Compose primitives. |
| Bounded rest lens; distinct frosted and opaque paths | Sample the drawing layer beneath compact bottom navigation. Sample a padded capsule with original Android AGSL on supported phones, keep foreground text separate, and use a bounded blur on API 31–32. Fall back if shader creation fails. |
| Lightweight rendering while chrome moves | The navigation capsule and its icons keep their size and position; they do not morph or switch destinations during a drag. |
| Capability and accessibility policy | Automatic on eligible compact windows. Fall back on older Android, software rendering, low-memory devices, battery saver and elevated contrast. Animator-disabled mode uses blur, not the lens. Rail layouts, separating folds, detail without navigation and system screens do not gain glass. The compact opaque fallback uses an elevated tonal container with a subtle outline, separate from the page background. |
| Grouped popup, tab-switch lenses, mini-player and shared routes | Not equivalent. No music-specific components or arbitrary Flutter routes in Enfold. Other controls, live lens morphing, system animation coverage and visual/performance parity remain open. |

[Chrome policy](https://github.com/mornyeapp/Mornye/blob/e5de828c6817eed08348026a3b7c891afc301d50/lib/widgets/mornye_chrome.dart)
and [visual tests](https://github.com/mornyeapp/Mornye/blob/e5de828c6817eed08348026a3b7c891afc301d50/integration_test/mornye_liquid_glass_test.dart)
informed the separation of foreground, bounded backdrop and performance
tiers. No reference shader, layout, assets, code, or presets were ingested into
Enfold. The compositor uses a transient render layer, not screen capture or
files, and does not change the capture store or permissions.

Use the emulator workflow to compare automatic, scrolled and battery-saver
states. A tier label is not proof of optical displacement. Actual-device
frame timing, text contrast above varying content and displacement versus
flat and frosted materials are still acceptance requirements.

## First launch

Mornye separates first-time setup from the main shell. Enfold's welcome
offers direct entry to the inbox, a first note, and backup restore before
the inbox. Device color and glass use the same automatic policy on first
launch and later. The welcome does not request an account or permissions.
Existing users are not asked to repeat it. The welcome illustration is
original vector drawing, not borrowed artwork or a second system splash.
