# First-run guide design and review

The guide replaces four interchangeable icon plates with six adaptive
stages: Welcome, Capture, Permissions, Appearance, Restore, and Ready.
Artwork has its own generous panel alongside the copy on a wide screen.
On smaller displays, the reading area scrolls below the fixed progress bar
and above the fixed primary action. Typography uses the existing serif family
and text reflows at large scales.

Each panel uses original rounded forms. Only the illustrations rotate,
slowly and without moving buttons or text. When Android disables animation,
they remain still. The layout follows Enfold's theme and motion contract;
no design assets are copied from a reference app.

The guide edits real automatic image OCR, theme, dynamic colors, glass and
screen-protection preferences. The backup page uses the existing preview
and restore pipeline. The permissions page requests only microphone from
Android; before consent, Skip advances without it and Next is not shown.
After consent, Next replaces Skip. Photos, camera, files and contacts remain
system-mediated; setup does not request their broad permissions.

The zh-TW copy uses formal language and a line break after each sentence.
The empty Inbox message also breaks at its period. Empty Search keeps its
functional filters and has explanatory text only, not a duplicate capture
button.

The release emulator workflow checks both the Skip and explicit microphone
grant paths, traverses all six pages, and captures the empty Search state.
A synthetic Android permission dialog test is not physical microphone or
launcher verification.


The optional model-delivery branch adds a seventh stage. It explains included
recognizers and the three approved-for-review text checkpoint choices.
The release-emulator test deliberately uses the ordinary offline profile, so
it exercises Skip and the truthful no-Play fallback, not a Play download.
