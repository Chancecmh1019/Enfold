# Proposed wiring only

In androidApp/src/main/java/com/enfold/studio/CaptureModel.kt, beside query(value: String), expose a separate, read-only suggestion contract using the roadmap.retrieval package:

```diff
+ internal fun lexicalSuggestions(rows: List<Capture>, scope: Scope, today: LocalDate, query: String) =
+     retrieve(rows, scope, today, query)
```

Supply a bounded, immutable candidate selection on a worker. Cap at 128 records, 8192 UTF-16 units per lane, 128 per query and eight terms. Oversize lanes are skipped. Exact phrases win, then the spread of first term occurrences. Matches never cross lanes. No synonym expansion, script conversion, model, attachment reads or claims of exhaustive retrieval. The existing search remains primary. Work and personal are separate. Only the active correction is searchable for OCR or ASR.

Cancel older requests and discard their results on any change of revision, day, scope or query. Recompute before displaying or following a hit. Never persist results. Show the original matched ranges and the reason. Never infer an answer or resolve conflicting captures. Test rapid query changes with simultaneous source deletion and expiry across midnight in both scopes.

## Frozen JVM results

The synthetic protocol is in ACCEPTANCE.md. The development subset has six positive and two negative queries. The holdout has two positive and one negative. Exact comparisons use CaptureStore.list with CaptureStoreTest.MemoryRecords. Latencies include in-memory fixture access and timing-loop equality checks. This is a small host experiment on authored examples.

| Set | Search | Recall@5 | Precision@5 | No-answer | Worst group | Mean host us |
|---|---|---:|---:|---:|---|---:|
| Dev | Existing | 0.6042 | 0.30 | 2/2 | mixed 0 | 31.17 |
| Dev | Rerank | 0.9375 | 0.40 | 2/2 | short 0.8125 | 136.13 |
| Holdout | Existing | 0.50 | 0.20 | 1/1 | mixed 0 | 16.52 |
| Holdout | Rerank | 1.00 | 0.30 | 1/1 | mixed 1 (tie) | 55.99 |

The reranker spent more host time. No holdout tuning or phone inference. A five-result cap cannot recover all eight ticket matches.
