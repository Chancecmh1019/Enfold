# Transcript review integration

The voice panel can start an offline transcription using the existing bundled or
installed local Mandarin package. Confirmed Vosk segments appear while decoding
a saved recording. This is not live microphone transcription, and a canceled or
interrupted preview is not a saved transcript. A completed result is committed
only while the same recording remains eligible for transcription. The scheduled
organizer uses the same timed Vosk decoder.

Original recognition is stored separately from the corrected text. Seek controls
are shown only for a verified PCM WAV whose length contains the recognized
intervals. Corrections are plain text and do not inherit inferred timings. A
stale review is refused; its draft can be copied or discarded instead of silently
overwriting a newer correction. Accepted corrections and the latest version are
committed together. The version log uses typed entries in the existing review
audit table and is transported by the existing archive format. No schema change
is required. Earlier unrecorded edits cannot be reconstructed.

Manual acceptance on both a phone and a tablet: with a consented local recording
and a ready model, start offline recognition, observe preview segments, test
cancellation and restart, and tap two original segments to verify seek positions
against what is heard. Save two corrections, reopen, and check that the raw
recognition and WAV are unchanged and both versions are visible. Test a
second-window edit and privacy revocation, then export and restore a test backup.
