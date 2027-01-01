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
