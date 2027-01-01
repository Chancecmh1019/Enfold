# Frozen lexical experiment v1

Synthetic texts by ID, in order of increasing creation time. All are personal original text. Fixture IDs and labels are fixed before scoring. No generator, embeddings or model calls.

| ID | Text |
|---|---|
| a | 車票 台北 AX7 已確認 |
| b | 車票 台北 AX7 已取消 |
| c | 牙醫 通知 |
| d | PDF 報名 截止 |
| e | 請勿付款 |
| f | AX7 車票 台南 |
| g | 車票 台中 |
| h | 車票 台東 |
| i | 車票 宜蘭 |
| j | 車票 花蓮 |
| k | 車票 高雄 |
| l | 會議紀錄 Gamma |
| m | 會議草稿 Gamma |

Dev queries and labels: short 牙 (c), short 車票 (a,b,f,g,h,i,j,k), mixed ax7 台北 (a,b), mixed 報名 PDF (d), conflict 台北 AX7 (a,b), quote 請勿付款 (e), refusal 付款完成 (none), unrelated 潛水 (none).
Sealed holdout: short 會議 (l,m), mixed gamma 紀錄 (l), unrelated 展覽 (none). Report once without calibration.

Compare CaptureStore.list on its in-memory test adapter against deterministic exact-first all-term ranking. Both see identical texts and order. Rank exact phrase first, then smaller covering span, newer creation and descending ID. Retain both conflicting records. Return source matches only, never infer an answer. Measure macro recall and precision (fixed denominator five) on answerable queries, empty results on negatives, lowest group mean recall or negative accuracy with alphabetical tie break, and mean elapsed JVM microseconds over 20 repetitions after one warmup per query. No thresholds or mobile speed interpretation.

Regression cases: scope and expiry, changed snapshot and deletion, short CJK and supplementary offsets, stable ties, literal refusal, near duplicates, bounds and correction separation.
