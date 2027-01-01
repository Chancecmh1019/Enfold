# Launcher motion

Android keeps ownership of its starting window. The launcher activity removes its
system splash at the first exit callback and paints a brief app-owned handoff
inside the already-mounted destination. Do not use a second activity, add a delay
to the platform readiness check, or replay when Android simply resumes the task.

The one-time first launch starts with the Enfold wordmark over a dark,
persistent material horizon. An original two-layer Blender lighting study
informed the revised choreography: a circular clear lens rises from the left,
crests near 0.88 s, moves right as the broader diffuse light crosses the body,
and recedes by 2.13 s. The bright edge is thin and the material has fixed,
fine-grained shading rather than traveling dots. The settled crest stays below
the reading area. The artwork is drawn from Material color roles at runtime
using Compose paths and gradients; no Blender output is packaged. The final
fragment reveal and setup controls use the existing timing. Original paper
fragments spill out on staggered arcs and settle above both the
reading area and the current Enfold adaptive launcher icon. Its foreground and
background are drawn from the actual app resource, not reconstructed or tinted;
the icon is stationary in both scenes and only changes opacity. These are layered vector gradients
and painted highlights, not a claim of optical refraction. Once the arrangement is readable, concise copy and
a Continue to setup button take the user to the usual language screen. The
sequence stops instead of looping. Skip opening and system Back enter setup early;
an upward swipe advances directly to the fragment reveal. The return handoff and
the full scene both use the existing Material 3 palette. With device colors enabled
on Android 12+, the arc, lens, paper and accents use wallpaper roles; disabling that
setting uses Enfold's brand tones. The return canvas still reflects the native
starting-window color rather than flashing a different background.
With motion disabled, the final opening frame appears without animation. Very
short windows keep the same controls but omit decoration. Rotation retains a
settled welcome, not another entrance. This does not mark onboarding complete.
An explicit replay of the onboarding pages does not replay the one-time artwork.

Subsequent launches use a 440 ms tint, arc, and fade around the same adaptive icon; a tap can dismiss it immediately. Normal Android motion settings
scale this system handoff; disabled animators omit the return effect entirely.
Widget, Quick Settings, attachment/share and explicit capture entry points do
not opt into either opening. They must stay responsive on a cold process. If a
share created the first activity, the subsequent genuine launcher intent can
still enter the one-time opening without losing the already-saved capture.

The launch motion is an original, offline Compose drawing; it does not include
the reference video, any third-party branding or media, or animation packages.

References:
- [Material 3 dynamic colors](https://developer.android.com/develop/ui/compose/designsystems/material3#dynamic_color)
- [Android splash screen lifecycle](https://developer.android.com/develop/ui/views/launch/splash-screen)
- [Android guidance on avoiding duplicate splash screens](https://developer.android.com/develop/ui/views/launch/splash-screen/migrate)

Verification: the dedicated launch review records the actual app on API 35,
checks the first-run language handoff, launcher reopening, explicit capture and
both first/repeat entry with animators disabled, first run at 200% in dark mode,
and the wallpaper-versus-brand horizon on the same emulator. The recorded files are visual
evidence, not phone or Play Store verification. Once functional checks and still frames are saved, the review
records actual first and repeat launches using the
[emulator host display recorder](https://developer.android.com/studio/run/emulator-record-screen),
rather than using a guest video encoder that can stall the virtual device.
