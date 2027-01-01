# Local rule contracts

At androidApp/src/main/java/com/enfold/studio/CaptureModel.kt, near activeCaptures(), supply a committed revision and stable event ID from the owner of the save transaction. Deliver only an explicitly selected foreground event. A proposed call site for a review controller:

```diff
+ val live = Live(row, savedRevision)
+ val event = live.event(savedEventId, Signal.Saved)
+ val result = session.preview(draft, event, live, today, test = testing)
```

Edit immutable drafts with copy. Show target, signal, reason and complete proposal. A disabled rule is available for test preview only. Test previews cannot confirm. For stale items use the saved local expiration date and an event key stable across retries. The first stale day is the day after the recorded expiry.

Serialize review. Keep the actual returned Preview in trusted controller state. Never accept one from imported content. Reload the rule, revision and current record under the existing transaction before decide. Use a temporary RuleSession copy and persist its history with a local approved effect only for Confirmed. Store Vetoed without applying. Discard the temporary copy if the transaction fails. Retry creates no receipt. Purge receipts on revocation and deletion. A 128-receipt window needs a durable unique event guard for older replays. Test process death between preview and decision, rollback, replay after restart and simultaneous revocation before enabling. No persistence, background work or app entry point is added here.
