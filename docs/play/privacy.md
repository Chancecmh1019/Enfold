# Enfold Privacy Policy

Read the current policy on [Enfold's official website](https://enfoldone-official.pages.dev/privacy/).
The localized policy pages are available in [English](https://enfoldone-official.pages.dev/en/privacy/),
[Traditional Chinese](https://enfoldone-official.pages.dev/zh-TW/privacy/),
[Japanese](https://enfoldone-official.pages.dev/ja/privacy/), and
[Korean](https://enfoldone-official.pages.dev/ko/privacy/).

## Release procedure

The canonical policy is `website/privacy.json` on the `site/enfold-official`
branch. Copy the published revision byte-for-byte to
`androidApp/src/main/assets/privacy.json` whenever the policy changes. Do not
retranslate or edit the Android copy independently. This snapshot matches
website revision `2db31590bf564274780b1adcca1a90c1da4a15c3`.

Run `python3 scripts/check-privacy-parity.py` before releasing Android to
compare the bundled text and links with all four public pages. To verify
before hosting, pass `--site-directory /path/to/website/dist` and
`--canonical-json /path/to/website/privacy.json`. The APK and AAB guards also
check that the packaged asset matches the reviewed source exactly.

In Android, open Settings, open About from the bottom navigation, then select
Privacy Policy. The document renders offline using the app language; the
optional official-site button opens the corresponding public policy in a
browser.
