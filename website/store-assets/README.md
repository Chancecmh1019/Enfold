# Enfold store asset backup

Archives here belong to the Enfold website and Google Play listing review. They do not contain real user data, the Android signing key, model weights, or account credentials. Nothing in this directory is served by the website or included in the Android app.

- `Enfold-selected-emulator-originals.zip`: 37 unmodified AOSP PNG inputs, including original Android system bars for provenance, with GitHub Actions run identifiers and hashes. SHA-256: `12fab653817c3c4c78fc7e189a7e3bfb914f1b64077848f411327e17906b3cd5`.
- `Enfold-Google-Play-review-kit-actual-icon.zip`: bar-free screenshots, 20 designed phone graphics, shortlists, Play icon and feature graphic, synthetic source illustration, and the Python production and verification sources. SHA-256: `68c5cc5680637fedb52a284fd4c84939f51fc59e6c4703375f7d9f62209ea480`.

For reproduction, extract both archives, copy the selected input ZIPs into the location described in the production kit, and follow its README. The captured application screens are from unsigned Android emulator candidates with fictional fixture data, not a final signed store release. The display assets preserve Enfold navigation but remove the Android status and navigation bars.
