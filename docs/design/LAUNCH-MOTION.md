# Launcher motion

Android owns its starting window. Enfold removes the platform splash at its
first exit callback and draws an in-place cover over the already-mounted
destination. There is no second activity, forced platform wait or replay on
a hot task resume.

On the first genuine launcher visit, the Enfold wordmark and authentic app
icon share the same scene above a dark, stationary horizon. The clear lens
starts low at the left, travels across the surface to the right, rebounds once,
then rises and contracts at the center. Original paper fragments fan upward
from that focal point and leave the copy on an unobstructed reading surface.
Continue to setup is visible, stationary and tappable throughout. It can
interrupt the sequence immediately, sweeping a circular rim upward to
dissolve the cover into the existing language screen. System Back enters
setup directly. The larger Start capsule uses the same stationary backdrop
capture, refraction, frost and contrast safeguards as the floating dock.
It samples the artwork alone; the semibold Noto Serif label remains sharp.
When glass is unavailable, motion is disabled or battery saving is enabled,
the action uses the same solid tonal control finish. The larger label may
wrap at increased font sizes without shortening the active surface. Keyboard
focus gives the capsule a visible outline.

An original two-layer Blender lighting study informed the persistent body,
circular lens and directional diffuse highlight. The higher-density fine
relief uses a single bounded procedural bitmap generated once per palette.
Inside the circular glass clip and the horizon overlap, a second sample of
that bitmap is magnified and the local highlight is displaced. Uncovered
sections of the lens remain nearly clear; there is no filled disk behind copy.
Neither film nor premade art is packaged. The room between the bright edge and
the reading area keeps the copy clear. These are layered vector gradients
and painted highlights, not optical refraction. The authentic adaptive app
icon appears unwarped at the center after the lens contracts.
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
mode at 200 percent with keyboard focus and Enter, the visible glass/solid
difference under battery saver, first genuine launcher visit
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
