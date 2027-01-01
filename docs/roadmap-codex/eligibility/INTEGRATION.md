# Proposed privacy boundary

In androidApp/src/main/java/com/enfold/studio/OrganizerMemory.kt before building OrganizerReference candidates, and CaptureModel.kt before user-requested analyses or proposals, use the roadmap.eligibility contract:

```diff
+ if (eligibility(current, activeZone, purpose, today, explicitRules) != Verdict.Allowed) return@filter false
```

Apply inside the existing candidate filter only. Repeat the check against current data before presenting a result. Preserve all stronger existing guards and item-specific desktop approval. No default rule is implicit. Never synthesize grants from imported text, transfer grants across zones or rely on this check alone for MCP scope. Keep widgets content-free. UI consent and persistence require Dot review. Test a simultaneous policy revocation, Private transition and process recreation before wiring.
