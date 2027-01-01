# Readable document capture

General file capture offers PDF, UTF-8 plain text and Markdown. The Android
document picker filters by MIME type; a shared attachment is checked by the
same document rules before it can become a capture. Photos and existing audio
sharing also check that Android can read the image dimensions or find an
audio track without video. Package files, archives,
other unsupported formats, unreadable PDFs and invalid text are rejected.
Backups still use their separate import flow; existing records and originals
are not rewritten.

The app copies content into its bounded staging area, verifies it there, and
only then publishes the file and commits the record. PDF verification checks
that the renderer can open the first page, not that every page contains text.
The offline OCR queue reads the saved PDF page by page. Scans without legible
text can return no result. User-visible OCR failure does not delete a saved
original. TXT and Markdown are shown and indexed by their actual contents; the
original bytes remain available.

Verification: host tests cover type resolution and byte checks. Android unit
tests cover failed staged verification and Markdown content search. The AOSP
release smoke uses a generated PDF via the real DocumentsUI picker and checks
for a search result matched on text recognized from the PDF. A test definition is not a passing run.

Platform references: [document picker MIME types](https://developer.android.com/training/data-storage/shared/documents-files)
and [PDF renderer and descriptor ownership](https://developer.android.com/reference/android/graphics/pdf/PdfRenderer).
