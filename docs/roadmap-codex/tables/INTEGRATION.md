# Proposed wiring only

At androidApp/src/main/java/com/enfold/studio/EnfoldScreen.kt, inside ReadablePanel after the existing Readable.entries loop, keep the source evidence chooser intact. Dot owns navigation and selection. Proposed content in a bounded review destination after explicit template and lane selection:

```diff
+ val initial = remember(selection, template, lane) {
+     selection.mapNotNull { TableRow.draft(it, lane, template) }
+ }
+ var rows by remember(initial) { mutableStateOf(initial) }
+ TableReviewPanel(rows, liveById::get, { i, v ->
+     rows = rows.toMutableList().also { it[i] = v }
+ }, ::openVerifiedRange, ::requestNewDocument)
```

Use the roadmap.tables package. Pass immutable, bounded selections and a reactive ID map. Show lane, capture and template in the selector. Use the caller's page and span metadata where available. For large inputs compute drafts off the UI thread. Each selected lane has its own row. Only labeled lines and unambiguous ISO dates are recognized. A missing quote stays unknown until edited. A correction keeps its navigation anchor but exports no quote range. Treat the CSV as plaintext. Markdown contains reviewed text and must be viewed with network loading disabled.

Revalidate Citation.resolve on the latest record before highlighting [start,end). After CreateDocument returns, under the same lock as CaptureStore.readable, reload the selected IDs and call renderReviewed(rows, format, current::get) before opening any output. Abort on null or cancellation. Never overwrite without the existing confirmation. Test rotation, keyboard and 200% scrolling, changed source during chooser, Private transition before write, and both export formats on synthetic captures. No write or navigation is wired here.

## Live integration

Detail -> Reviewed table opens an editor for one capture, one source lane, and
one template. Confirm or reject suggested cells, or enter user corrections.
Source buttons show the exact live quote and UTF-16 offsets. Saving a reviewed
table changes only its private, device-local review file. Unsaved edits are held
in the screen's ViewModel, not in that file. Reopening an older saved table after
changing the source explains that saving the replacement will supersede it.

The format chooser exports a saved review as CSV or Markdown. Once it returns,
CaptureStore re-reads the capture and review under the capture lock and opens the
output stream only if the review revision, source revision, access and accepted
quote ranges still match. A rejection does not write a replacement file; the
Android document provider may already have created an empty document. Captures
excluded, trashed, private or expired are not exported through this flow.

This entry point uses text already stored on the capture (original, recognition,
and human correction lanes). Page and span metadata remain optional: this entry
point does not infer them from excerpts without an exact range map. Saved tables
are device-local and are not yet included in the portable library archive.
