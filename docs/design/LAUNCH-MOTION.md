# Launcher motion

Android keeps ownership of its starting window. The launcher activity removes its
system splash at the first exit callback and paints a brief app-owned handoff
inside the already-mounted destination. Do not use a second activity, add a delay
to the platform readiness check, or replay when Android simply resumes the task.

The one-time first launch starts with the Enfold wordmark, above a luminous green
horizon; a handful of original paper marks rise and arrange themselves into a
small visual constellation. Once the arrangement is readable, concise copy and
a Continue to setup button take the user to the usual language screen. The
sequence stops instead of looping. Skip opening and system Back enter setup early.
With motion disabled, the final opening frame appears without animation. Very
short windows keep the same controls but omit decoration. Rotation retains a
settled welcome, not another entrance. This does not mark onboarding complete.
An explicit replay of the onboarding pages does not replay the one-time artwork.

Subsequent launches use a 440 ms tint, arc, and fade around the existing Enfold
nine-dot brand; a tap can dismiss it immediately. Normal Android motion settings
scale this system handoff; disabled animators omit the return effect entirely.
Widget, Quick Settings, attachment/share and explicit capture entry points do
not opt into either opening. They must stay responsive on a cold process. If a
share created the first activity, the subsequent genuine launcher intent can
still enter the one-time opening without losing the already-saved capture.

The launch motion is an original, offline Compose drawing; it does not include
the reference video, any third-party branding or media, or animation packages.

References:
- [Android splash screen lifecycle](https://developer.android.com/develop/ui/views/launch/splash-screen)
- [Android guidance on avoiding duplicate splash screens](https://developer.android.com/develop/ui/views/launch/splash-screen/migrate)

Verification: the dedicated launch review records the actual app on API 35,
checks the first-run language handoff, launcher reopening, explicit capture and
both first/repeat entry with animators disabled and first run at 200% in dark mode. The recorded files are visual
evidence, not phone or Play Store verification.
