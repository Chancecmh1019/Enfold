# Enfold Privacy Policy

Effective for Enfold version 0.0.1. Enfold is published by the maintainers of
[the Enfold project](https://github.com/Chancecmh1019/Enfold).

## Information Enfold handles

Enfold stores the text, links, images, PDFs, and other files you add. It also
stores capture titles, notes, dates, manual collection names and membership,
search indexes, unfinished drafts, extracted text, and your corrections. Enfold uses this information to display, search,
and organize your captures and to let you move or restore them. A selected file
or shared item is copied into the app's private storage. When you take a photo,
Enfold uses the system camera app and does not request camera permission.
Text recognition uses
a model included with the app and processes images and PDF pages on the device.
The app has no account, developer-operated server, ads, or app-operated
analytics, and the standard Play edition does not request Internet access.

## Text recognition and Google

Enfold uses Google's bundled ML Kit Text Recognition. Google says that ML Kit
processes its inputs and outputs on-device and does not send them to its
servers. Google also discloses separate SDK diagnostics and usage metrics,
which may include device and app details, an installation identifier, event
and error codes, processing time, image dimensions, and input or output sizes.
These metrics are distinct from the contents of your files and recognized
text. See [ML Kit Terms & Privacy](https://developers.google.com/ml-kit/terms),
[Google's SDK disclosure](https://developers.google.com/ml-kit/android-data-disclosure),
and the [Google Privacy Policy](https://policies.google.com/privacy).

## Storage, export, retention, and deletion

Local app data is protected by Android's app sandbox. Enfold does not
encrypt its live database. A plain ZIP backup is **not encrypted**. Backups can
include original files, items in Trash, collections, notes and recognized text
and corrections. To protect a backup with a password, choose the encrypted
export option. Enfold cannot recover a lost backup password. Export writes to
the destination you choose, which may include a cloud storage provider. That provider's
privacy practices apply once you choose it; Enfold does not run a backup
or synchronization service.

If you choose Share, Android sends only the content you select to the receiving
app. You can share an original or recognized text; editions with on-device
organization can also share the organized result when you select it. You can
also copy selected content to the system clipboard. The receiver may keep
its own copy. Other captures are not sent automatically.

Captures remain on the device until you delete them. Moving a capture to Trash
keeps it recoverable. To remove it from Enfold, use **Delete forever** in Trash.
If another capture references the same attachment, Enfold retains that copy
until the last reference is removed. Clearing app storage or uninstalling
removes Enfold's local app data. Neither action removes backups you previously
exported or copies kept by other apps; manage those separately.

## Optional local reminders

If you turn on reminders, Enfold stores a reminder time and its item reference
on the device and asks Android to show a local notification. Enfold can restore
future reminders after restart. Notifications use generic wording rather than
including the capture's text. No remote push service is used.

## Privacy contact

Use the [Enfold issue tracker](https://github.com/Chancecmh1019/Enfold/issues)
to contact the maintainers about privacy. It is a public GitHub service; do
not include private captures, backups, identifiers, or other sensitive details.

## Optional screen capture

If you choose Enfold screen capture, Android asks you to approve access for
that session. Enfold takes one frame, immediately stops screen access, and
shows a draft for review. The screenshot, optional text and optional recording
are stored in your library only when you select Send. Enfold does not observe
your hardware keys, monitor your screen in the background, or use an overlay
permission. Optional shortcut setup does not itself grant access to the screen.

## Optional microphone and manual handoff

Enfold requests microphone access only after you explicitly choose to enable it in setup or choose to record. Recording ends when stopped or when you leave the app. Interrupted drafts can remain in private storage
until recovered. Audio, manual terms, reviews, model files and transcripts
stay on this device unless you export or share their contents. Imported
model files and the personal word list are separate from capture backups.
A confirmed calendar handoff opens another app with the displayed fields.

## Optional network use in the sideload edition

The separately distributed sideload edition uses network access for optional model downloads and, if you turn it on, webpage text retrieval. Saving a standalone public link then sends its URL (including query parameters) and ordinary connection data such as your IP address to the target website and permitted HTTPS redirects. Enfold does not send other captures or use website credentials, cookies, or scripts. Copies remain on your device and are not included in capture backups. Do not enable retrieval for sensitive links.
