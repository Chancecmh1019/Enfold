# Launcher motion

Android owns its starting window. Enfold removes the platform splash at its
first exit callback and draws an in-place cover over the already-mounted
destination. There is no second activity, forced platform wait or replay on
a hot task resume.

On the first genuine launcher visit, the Enfold wordmark and authentic app
icon sit above a dark, softly lit horizon. The lower transparent lens
rises automatically, reveals a fan of paper shapes and three brief phrases,
then returns to its original position. Continue to setup is visible and
tappable immediately and does not move through the reveal. It interrupts the
drawing at its current position, sweeps a circular rim upward, and dissolves
the cover into the existing language screen. System Back enters setup directly.

An original two-layer Blender lighting study informed the persistent body,
circular lens and directional diffuse highlight. The higher-density fine
relief is stationary within the body and uses a single bounded procedural
bitmap generated once per palette; neither film nor premade art is packaged. The room between the bright edge and
the reading area keeps the copy clear. These are layered vector gradients
and painted highlights, not optical refraction. The authentic adaptive app
icon is fixed in size and position, fading gently only during the reveal.
On Android 12 and later, the illustration follows the installed Android
wallpaper when device coloring is enabled. Otherwise it uses the Enfold
palette. Very short windows and disabled system animation go directly to a
static Enter control. Rotation keeps a settled opening without replay and
does not mark onboarding complete. Replaying onboarding does not replay
the first-launch artwork.

Subsequent launches use the existing 440 ms tint, arc and fade. Tapping can
dismiss it immediately; disabled animators omit it. Widget, Quick Settings,
attachment/share and explicit capture entry points skip both openings. When
share created the first activity, the later genuine launcher visit still
starts the first opening without discarding the saved capture.

References:
- [Material 3 dynamic colors](https://developer.android.com/develop/ui/compose/designsystems/material3#dynamic_color)
- [Android splash screen lifecycle](https://developer.android.com/develop/ui/views/launch/splash-screen)
- [Android guidance on avoiding duplicate splash screens](https://developer.android.com/develop/ui/views/launch/splash-screen/migrate)

The API 35 launch review retains the phone layout at 720 × 1600 to limit
software-renderer pressure. It checks the CTA during the visible introductory
phrases and after the scene has settled, verifies the actual language screen
after tapping, normal reopening, direct capture, animators disabled, dark
mode at 200 percent, first genuine launcher visit
after a successful share, and profile-dependent wallpaper/brand contrast.
Functional stills and palette comparison are saved before guest
[Android Debug Bridge recording](https://developer.android.com/tools/adb#screenrecord)
captures the actual first automatic reveal and tap and the normal return. These checks
are not phone or Google Play verification.

## Release verification and physical-device follow-up

The launch recording workflow uses the Android Emulator software ANGLE backend
(`swangle`) and preserves automatic verification for release integration.
Earlier SwiftShader runs have reported HOME readiness failures before Enfold
starts and separate emulator/ADB disconnects. Those attempts were not functional
passes. The software ANGLE proof exercises responsive early and settled entry,
the shorter repeat launch, reduced motion, direct capture and the warm
share-to-launch handoff; it records the first and repeat transitions at normal
speed. Android compilation, unit tests, lint, APK checks, and signed sideload
checks are unchanged.

A physical phone remains a separate check for visual fidelity, motion timing
and GPU behavior. On a phone, verify first launch, immediate Continue, the
transition into language selection, the shorter repeat launch, reduced motion,
and entry from sharing without replaying the opening.
