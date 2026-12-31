# Enfold contribution guide

Before changing app UI, read DESIGN.md and docs/design/SYSTEM.md. Use the
shared Compose design package and semantic roles; keep app-drawn text on the
bundled Noto Serif stack. Prefer shared controls to per-screen overlays,
drag handles, glass or hard-coded brand colors. Icon-only controls need both
a localized accessible name and a discoverable tooltip. Never add emoji to
project-authored content or alter user content.

Run `python3 -B scripts/check-design.py` after UI changes. Then use the
emulator screenshot workflow and inspect the applicable scope. Keep verified,
unverified and planned work separate in reports. Do not assume permission
to merge, change signing, add permissions/dependencies or publish a release.
