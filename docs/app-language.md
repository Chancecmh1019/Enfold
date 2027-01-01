# Interface language and initial setup

Settings > Appearance and the first screen of initial setup share the same picker. Its five labels are stable endonyms: System default, Taiwan Traditional Chinese, English, Japanese, and Korean. Android 13+ follows its per-app locale service. Android 8–12 stores the choice locally. System default uses the first supported system language, treats all Chinese system locales as Taiwan Traditional Chinese, and falls back to English if there is no supported preference. Saved and imported content is never translated.

Initial setup order: Language, Welcome, Capture and recognition, Permissions and access, Appearance, Smart models, Restore, Inbox. Language comes before all explanations. The permission screen asks only before moving on from its own setup, and can be skipped. Model delivery is optional, and an offline-only APK never offers a Play download. Restore is optional; skipping it or changing language never resets the library. In Settings, open the About sheet from the bottom dock to replay setup.

Interface strings and plural resources are checked for coverage and formatting by `python3 -B scripts/check-app-locales.py`. Separately maintained legal text still falls back to English outside Taiwan Traditional Chinese. Model output quality is independent of interface language.


## Interface register

Use Taiwan Traditional Chinese and address the user as 您 when a pronoun is necessary. Use polite です／ます sentences and してください instructions in Japanese, and the formal 합니다／하십시오 register in Korean. Use clear, professional English without slang, jokes, or forced honorifics. Keep control labels concise and noun- or action-based; sentence-level register applies to explanations, permissions, confirmations, and errors. These rules do not apply to quotes from user content, names, or platform-owned controls.
