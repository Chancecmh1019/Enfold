# Owner wiring proposal

In androidApp/src/main/java/com/enfold/studio/CaptureStore.kt, near beginNextOcr, evaluate the new contract only for future multi-engine jobs, preserving current OCR ticket and retry behavior. Use the existing owner lock and atomic database transaction.

```diff
+ val next = current.claim(clockMillis, budget)
+ if (next != current) persistClaimAndReserveSlot(next)
```

Use one key per capture revision and engine. Derive remaining slots under the same lock. Persist progress only with a durable engine checkpoint, checking generation, live consent and revision before accepting work. On process recovery treat a lost active lease as interrupted once. Do not pass private input or persist inference text here. Cancel invalid jobs and release slots on all terminal transitions. Test two workers racing for the final slot, crash during progress commit, changed permissions and late results after restart. This is a state transition library. No queue database, worker, scheduler, UI or power API is installed.
