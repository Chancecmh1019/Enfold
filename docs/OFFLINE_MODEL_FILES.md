# Offline model files

In Settings, choose a file with the system picker. Enter the publisher, model,
version and license for your own records, and a SHA-256 checksum obtained from
a separately verified source. The original byte stream is copied to an app
private staging directory. A checksum failure, cancellation before publishing,
or duplicate does not replace an existing package. No model is downloaded.

Existing version 1 manifests are unchanged. Settings checks the manifest's
version, offline flag, checksum identifier and declared length against the
local files. Broken records are still listed for removal, not offered to the
transcriber. Choose **Verify installed file** to re-read and hash the payload.
This can detect same-size damage that a file listing cannot. Transcription runs
the same verification before opening a ZIP. Removing a model affects only its
package in app-private storage, not captures or other packages.

A matching checksum does not establish the license, the trustworthiness of
the publisher, or whether the model fits memory or speaks a supported
language. Voice still requires a compatible Vosk ZIP; arbitrary files are not
new inference backends. On-device import and recognition with a real model
require separate manual verification.
