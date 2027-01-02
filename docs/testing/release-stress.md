# Release resilience stress coverage

The JVM suite ingests 256 real file-backed Markdown captures through the store from eight concurrent callers, moves and restores a quarter of them, attempts 8,192 membership insertions against four collections, exports and imports twice, and compares every original plus its library relationships and Trash state. It runs against the production store and archive using in-memory record stand-ins, not SQLite.

The API 35 AOSP release job uses a disposable signing key and starts the actual app with Wi-Fi and cellular disabled. It shares 36 distinct synthetic UTF-8 notes in three bursts, force-stops and reopens the process three times, exports through the Android document picker, and compares the complete archive records and IDs. No private capture is used or uploaded. The result artifact records counts and elapsed harness time, not model latency.

This is not a performance target or a claim about low-memory process eviction, simultaneous camera and audio, physical devices, OEM policies, or Google Play install behavior. The existing release settings, widget, and sideload workflows remain separate.
