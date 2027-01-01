# Interface language and initial setup

Settings > Appearance and the first screen of initial setup share the same picker. Its five labels are stable endonyms: System default, Taiwan Traditional Chinese, English, Japanese, and Korean. Android 13+ follows its per-app locale service. Android 8–12 stores the choice locally. System default uses the first supported system language, treats all Chinese system locales as Taiwan Traditional Chinese, and falls back to English if there is no supported preference. Saved and imported content is never translated.

Initial setup order: Language, Welcome, Capture and recognition, Permissions and access, Appearance, Smart models, Restore, Inbox. Language comes before all explanations. The permission screen asks only before moving on from its own setup, and can be skipped. Model delivery is optional, and an offline-only APK never offers a Play download. Restore is optional; skipping it or changing language never resets the library. Replay setup remains under Settings > About.

Interface strings and plural resources are checked for coverage and formatting by `python3 -B scripts/check-app-locales.py`. Separately maintained legal text still falls back to English outside Taiwan Traditional Chinese. Model output quality is independent of interface language.
