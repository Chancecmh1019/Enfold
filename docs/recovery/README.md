# Enfold source recovery

The first recovery commit preserves the exact file tree obtained by applying the
archived 226609f patch series to 780b65c. Its tree SHA is
`df09e06c01c1b3ad136f5cef099050acbe6ab686`. This is not the source tree of the
later ff79b67 APK. The shipped APK is not a substitute for a source backup.

- `realigned-opencc.mbox` is the preserved experimental source patch series.
  It has an intermediate base that was not present on GitHub. Do not apply it
  wholesale to this branch. It is not the production model choice.
- `dock-shape.patch` is retained as a record of the standalone restore patch
  for the earlier experimental dock. The recovered application code implements
  the rounded six-sided face directly.
- Rebuilt: one rounded six-sided dock face, rapid tab-switch rotation, About
  sheet, collection selection and duplicate prevention, hold-to-record, playback
  progress, and read-only source date/action excerpts. Literal Markdown tables
  and indented outlines are shown only when the source contains that structure.
- OpenCC4J normalization is limited to new Mandarin drafts and transcripts. Raw
  input and existing user edits are not normalized.
- ReAligned is an opt-in ARM64 preview profile. No model is downloaded by the
  installed app. Prepare it with `bash scripts/prepare-local-ai.sh --realigned`
  and build with
  `./gradlew -PenfoldReAlignedTest=true :androidApp:assemblePreview`.
- Also rebuilt: pinned inbox filters with a scroll-under backdrop, and an opt-in
  organizer draft with a grammar-constrained title/category and verbatim
  evidence chosen by index. Source outlines are presented as an indented
  hierarchy, not the original mind-map graphic.
- Not restored: the exact ff79b67 build tree and Google Play on-demand speech
  assets. Neither the rebuilt model profile nor these visual changes have been
  tested on a device. This is not a release.


Keep signing keys, model weights, user captures, and APKs out of Git. Do not
release a test build until its source commit is present on the remote and a
fresh checkout can be verified against that commit. Keep release signing on main.

To include offline Mandarin recognition in the non-debuggable preview:

```sh
bash scripts/prepare-test-speech.sh
bash scripts/prepare-local-ai.sh --realigned
./gradlew -PenfoldSpeechTest=true -PenfoldReAlignedTest=true :androidApp:assemblePreview
```

The speech asset is fetched from the official Vosk model list, hash checked at
build preparation and checked again when staged. This does not restore Google
Play's prior on-demand speech pack or enable the INTERNET permission.
