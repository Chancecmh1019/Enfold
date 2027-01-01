# Owner gates and unverified work

| ID | Boundary | Needed to proceed |
|---|---|---|
| DEC-01, BASE-05, M21-C1/C4, REL-02 | Local unsigned build work is allowed; no signing change or Play submission on this branch. | Review and merge first. Verify Play-delivered signer, URL, SDK disclosures and testing track. |
| M3-R01, I05–06, SEC-01 | No screen capture, notification reader, SMS, accessibility hooks or vendor shortcut assumptions. | Keep these off. Test supported manual gestures on actual devices. |
| DEC-02/03, I03–04, I07–12, AI-09, R12, G13 | No Internet, accounts, provider APIs, BYOK or hosted services. | Follow CONNECTIONS.md only after individual provider, consent and network approval. |
| 12.2, 12.5, R16 | Glass needs performance and accessibility trial before enabling. | Approve a measured device trial. Current surfaces stay solid. |
| DEC-04, AI-05/07/08, R05–08, R10–11, G03/04/08/17 | One pinned Qwen text model is approved; device and ASR acceptance remain open. | Use the build-owned text model pack; provide device access and consented ASR evaluation material separately. See EVALUATION.md. No IME. |
| DEC-05, REL-05, G11 | Billing and monetization remain off. | Specify markets, entitlement policy and test accounts before commerce work. |
| DEC-06, 12, SEC-06, MCP-03, G14/16 | No remote pairing, automatic sync, hosted recovery or external AI. | Stay with user-chosen encrypted SAF backups and scoped local snapshots unless separately approved. |
| Later, PLATFORM-01, LOCALE-01, G12 | iOS, Web, extra languages and retention study lack acceptance evidence. | Confirm staffing, consented retention findings, target platforms, language benchmarks and font licenses. |
| BASE-04, M21-A1–B5, G01–02, G05–07, G09–10, G15 | No physical device, lifecycle stress, TalkBack, ChromeOS, hinge or large cross-device proof. | Test a provisioned lab matrix before release. |

## Engineering still open

Partial work is not an owner blocker. Remaining work includes multi-job checkpointing and power constraints, full drag grouping and motion measurement, granular per-source defaults, robust cross-zone recurrence and conflict resolution, semantic retrieval, generative adapters, package resume/health/rollback, model comparison, broader ASR formats and edit history, additional MCP queries, automated source-linked template editing and a broader automation builder. The desktop viewer is a local snapshot reader. Selected exports and the desktop scope are plaintext. Removing a capture cannot revoke a file already exported.
