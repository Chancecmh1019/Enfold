# Duplicate preview proposal

In androidApp/src/main/java/com/enfold/studio/CaptureStore.kt, stageRestoreLocked at Archive.read onRecord, keep the existing duplicate count and skip behavior. Proposed in-memory counters only:

```diff
  if (records.exists(row.id)) duplicates++
+ val local = records.find(row.id)
+ val category = classifyRestore(row, local)
+ collisions[category] = (collisions[category] ?: 0L) + 1
```

Use the roadmap.recovery import. If exists is true but find does not return the row, classify as Restricted. Display aggregate counts on RestorePreview only after all verification succeeds. Never show restricted field values. Recheck under the existing commit lock. Keep every duplicate local record unchanged. SameRecord compares capture fields ignoring transient OCR tickets, state and attempts. It says nothing about separately stored audit, history or collection membership. Test a second edit between preview and confirmation and two physical-device round trips. The tests here use independent temporary roots and the existing in-memory Records test adapter.
