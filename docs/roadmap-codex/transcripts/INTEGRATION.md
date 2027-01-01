# Transcript review integration

At VoiceWork.kt edit and clearSavedDraft, keep the current text draft during typing and create one revision only on explicit review. Under the owner's record lock, compare the current voice asset, raw ASR, model, zone and existing correction.

```diff
+ val reviewed = session.edit(current, approvedText, clockMillis) ?: return
+ val revisions = reviewed.history(current) ?: return
```

Use TranscriptReview.open on a fresh eligible capture. Do not infer timestamps for corrected prose. Use timedQuotes only on the raw revision with trusted audio duration. Persist new corrections and history atomically, with migration and archive compatibility tests, before exposing history in VoicePanel. At 64 session entries require a fresh committed session instead of dropping prior entries. Invalidate on revocation or changed voice identity. No playback, disk writes or engine change here.
