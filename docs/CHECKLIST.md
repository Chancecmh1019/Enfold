# Review checklist

Baseline 4e6840a. The status covers the entire original row. Done requires evidence from a test or a verified run, Partial means incomplete implementation or evidence, Blocked requires a decision, external resource or device. See the latest ROADMAP evidence for separately measured phone/model diagnostics; this checklist does not imply an ASR or device-matrix pass. See [blocked work](BLOCKED.md).

* **A** EditorialHome, EnfoldScreen, EnfoldWall, design/ and fonts. See design/REFERENCES.md. Device performance and accessibility testing remain open.
* **B** Readable, OCR queue and migration suite. Unverified physical lifecycle, OEM, high-volume and Play checks.
* **C** ActionPanel and Review. Local drafts, pin, exclusion, expiry and conflict hints. No calendar result tracking or account access.
* **D** LocalEngine, ModelPanel and LocalSummary. Literal spans and verified files; real model preview with bounded source-linked output. No verified production model or measured semantic ranking.
* **E** Voice and VoicePanel. Recording, playback, Vosk and terms. No actual audio or model run.
* **F** Connections and desktop/enfold.py. Local handoffs and scoped read-only search. No provider credentials or remote access.
* **G** Source evidence CSV and scoped desktop snapshots. Capture comparison and the former daily focus UI remain removed. No automatic sync.
* **H** See BLOCKED.md and release evidence below. Publication and untested device claims remain on hold.

## Data integrity review

- OCR revisions and action audit history: see `HistoryIntegrityTest` and the
  version 6 Room migration. Archive history streams are separate from records.
- Locale proposals: see `LocaleParserIntegrityTest`. A missing year is labelled
  inferred; ambiguous dates or times are not filled automatically.
- Voice: see `VoiceIntegrityTest` for stale review handling, eligibility and
  retained work/drafts with a fake engine. Physical recording, Android rotation
  and native ASR output remain unverified.
- Calendar review: see `ActionReviewIntegrityTest`. Covers strict civil times,
  time-zone and weekly hints, same-instant duplicates and handoff launch order.
  It does not prove that an external app saves an event.
- OCR queue and provenance: see `CaptureStoreTest` for persisted pause,
  resume, source offsets and explicit privacy exclusions.
- Desktop snapshots: `desktop/test_enfold.py` covers ZIP 4–6 scope,
  malformed/unsupported archives and revocation. No real desktop window pass
  or encrypted desktop restore is claimed.
- CI runs the offline checks, six synthetic fixture templates, and desktop
  tests before Gradle. Fixture validation is not a model evaluation.

| ID | Status | Phase | Scope |
|---|---|---|---|
| M2.1 | Partial | B | Draft/OCR fixes, phones/tablets/foldables/ChromeOS layout, release AAB+APK and Play preparation. CI, signature, permissions and alignment evidence; phone/tablet smoke only if an emulator/device is available; otherwise not device-tested. Google Play approval is separate. |
| M3 | Partial | B | The scoped M3 delivery implements manual collections, grouped Timeline, system camera, outbound share, launcher shortcuts, encrypted backups and a skippable introduction. M3.1 adds the capture widget, confirmed link intake, selective backup, restore preview and storage breakdown. Remaining roadmap work is listed below; this is not authorization to start M4. |
| M4 | Partial | A | Own design tokens, adaptive/navigation polish, accessibility, low-end and reduced-motion fallbacks, lab-measured original animations and optional Glass. M2.1 adaptive safety work does not close M4. |
| M5 | Partial | C | Deterministic action drafts and user confirmation, evidence-linked Memory, expiry/conflicts and user correction/retention controls. No high-risk writes without a durable confirmation and audit. |
| M6 | Partial | D | Optional local AI, structured parser/engine interfaces, model package checks, explainable retrieval, benchmark and no-model fallback. No model winner or network permission assumed. |
| M7 | Partial | E | User-started voice capture, offline ASR, editable timestamped transcript and personal lexicon. Optional IME is a separate decision. |
| M8 | Partial | F | Opt-in officially authorized integrations and constrained read-only MCP; independent consent, revocation, isolation, retention and provider-compliance gates. |
| M9 | Partial | G | Allowlisted automation, source-linked tables, desktop companion and staged encrypted sync/recovery. |
| Later | Blocked | H | Conditional iOS/Web, more languages, and paid advanced features after device, retention, policy and owner gates. |
| BASE-04 | Partial | B | Draft/queue resilience and adaptive layout |
| BASE-05 | Partial | B | Release packaging and Play preparation |
| M21-A1 | Partial | B | `DraftStore` debounce and background flush with ordered writes; actual process death/recreation is not device-tested. |
| M21-A2 | Partial | B | `BoundedOcrText` and persisted partial outcome retain bounded PDF text; scoped unit test and real PDF smoke are different evidence. |
| M21-A3 | Partial | B | `Records`/schema 3 and OCR job logic persist interrupted attempt count, reset manual retries and isolate per-job allocation failure; process-death/OOM behavior still needs device evidence. |
| M21-A4 | Partial | B | Inbox action queues never-processed images and PDFs only; device click-through unverified. |
| M21-B1 | Partial | B | `EnfoldScreen` uses width classes, adjacent list/detail where appropriate, and state for selection, scrolling and edits; rotate/fold/resize behavior not device-tested. |
| M21-B2 | Partial | B | Safe drawing and IME padding in panes and dialogs; device input visibility pending. |
| M21-B3 | Partial | B | Scrollable landscape/large-font controls; 200% font-scale reachability must be exercised. |
| M21-B4 | Partial | B | No manifest orientation/resize lock or required hardware; basic pointer/focus/keyboard handling exists. ChromeOS and device input checks remain. |
| M21-B5 | Partial | B | Adaptive launcher resources for API 26+, plus the API 33+ monochrome layer; launcher verification pending. |
| M21-C1 | Blocked | H | Main/manual CI signs both release outputs with the current key and verifies matching certificates. The linked build run is the proof of certificate identity and artifact availability; Play-distributed signer verification is an owner gate. |
| M21-C2 | Partial | B | Keep all existing ABIs; `check-apk.sh` and `check-aab.sh` verify package policy, in addition to any later device checks. |
| M21-C4 | Blocked | H | Privacy, Data safety, dual-language listing, and checklist exist; `PreparePrivacyAsset` and `EnfoldScreen` package and display the privacy text offline. Public policy hosting, final SDK declaration and app-store operation remain separate owner tasks. |
| 01 | Partial | B | Portable database and complete export, 93 (Core/P1) |
| 02 | Partial | C | Trusted Action Center: local drafts, bounded weekly and cross-zone conflict hints, external editor handoff; external launch/save still needs device testing. |
| 03 | Partial | C | Provenance and user-controlled memory, 91 (P1) |
| 04 | Partial | B | Durable OCR queue with persistent pause/resume; multi-engine scheduling and device recovery acceptance remain. |
| 05 | Partial | C | Faithful capture of sensitive content, 90 (Core) |
| 06 | Partial | B | Cross-brand capture, 88 (Core) |
| 07 | Partial | F | User-authorized integrations, 81 (P2) |
| 08 | Partial | F | Constrained read-only MCP, 81 (P2/experimental) |
| 09 | Partial | E | Taiwan Traditional Chinese offline speech and lexicon, 80 (P2) |
| 10 | Partial | G | User-defined conditional automation, 75 (P3) |
| 11 | Partial | G | Source-linked evidence CSV is implemented; editable templates and full source-linked tables remain. |
| 12 | Partial | G | Cross-device continuity / E2EE sync, 75 (P3) |
| N1 | Partial | C | Expiry and stale-content notices (03/02) |
| N2 | Partial | C | Conflicting sources (02/03) |
| N3 | Partial | C | Manual inclusion/exclusion rules (03/05) |
| N5 | Partial | C | Privacy Zones (07/08) |
| N6 | Partial | D | Device load estimates and model advice (04/AI) |
| N7 | Partial | G | Capture templates (02/11) |
| N8 | Partial | G | Inbox focus mode and digest scheduling (04/10) |
| M22-NAV | Partial | A | Use the live window, not a device-model guess or scaled layout. Below 600 dp: bottom navigation and one pane; 600–839 dp: rail and grid or list/detail; 840 dp and above: rail and width-bounded list/detail. Short heights use compact headers and rail. Give separating hinges their own gap when using both sides, and preserve selection, scroll and unsaved edits. |
| M22-FONT | Partial | A | All app-drawn text uses the central bundled Noto Serif typography, including controls, fields, dialogs and user content; Traditional Chinese uses Noto Serif TC glyphs. This replaces Noto Sans TC. Each future UI language must ship its own appropriate Noto Serif variant and license. No downloadable fonts; allow system emoji and genuinely missing glyphs, and exclude system-owned surfaces. |
| 9.1 | Partial | A | Navigation |
| 9.2 | Partial | D | Onboarding |
| 9.3 | Partial | A | Home light |
| 9.4 | Partial | A | Home dark and low-resource |
| 9.5 | Partial | A | Capture sheet |
| 9.6 | Partial | C | Capture detail |
| 9.7 | Partial | D | Search |
| 9.8 | Partial | C | Action Center |
| 9.9 | Partial | E | Voice |
| 9.10 | Partial | F | Integrations Hub |
| 9.11 | Partial | D | Models & Privacy |
| 9.12 | Partial | H | Edge states |
| 12.1 | Partial | A | Original brand and hierarchy |
| 12.2 | Partial | A | Dual modes |
| 12.3 | Partial | A | Tokens |
| 12.4 | Partial | A | Motion |
| 12.5 | Blocked | H | Glass |
| 12.6 | Partial | A | Accessibility and performance |
| 12.7 | Partial | A | Design handoff |
| M01 | Partial | A | Capture control compresses and rebounds on press without moving the rest of UI. |
| M02 | Partial | A | Animate from capture into inbox only after successful durable commit. |
| M03 | Partial | A | Source-aligned shared element expands into detail and reverses on supported back transition. |
| M04 | Partial | A | System predictive back when supported, normal back on older devices; no gesture interception to force animations. |
| M05 | Partial | A | Settings section expands into detail while retaining its visual origin. |
| M06 | Partial | A | Elastic capture mode selector with a simple color switch when motion is reduced. |
| M07 | Partial | A | IME-safe capture sheet enters/exits with a lightweight spring. |
| M08 | Partial | A | Optional local palette accents in detail without highlighting private image color. |
| M09 | Partial | A | Accessible sticky title fades in on scroll without clipping at large font sizes. |
| M10 | Partial | A | Search entry transitions while keeping focus and keyboard state. |
| M11 | Partial | C | Confirmed-action chip and honest undo or external calendar review. |
| M12 | Partial | E | User-started recording control changes into waveform; optional haptic on stop, visible actual start. |
| M13 | Partial | A | Localized theme transition, instant when motion is disabled. |
| M14 | Partial | A | Visible-item gallery fold only; stable keys and no off-screen animation work. |
| M15 | Partial | A | Stable inline failure and retry with no shaking or flashing. |
| M16 | Partial | A | First item enters with restrained scale/fade while preserving focus. |
| M17 | Partial | A | Only deliberate user drag/drop animates grouping; automated suggestions cannot rearrange the list below the user. |
| M18 | Partial | A | Global reduced-motion behavior follows system animation scale and completes immediately at zero; haptics can be disabled. |
| I01 | Partial | F | Android Sharesheet, temporary URI grant, Photo Picker and SAF; relevant supported MIME types only and no all-files access. M3.1 supports explicitly targeted HTTP(S) VIEW entry with confirmation, without advertising itself as a browser; audio/Office handling and universal OEM behavior remain unverified or pending. |
| I02 | Partial | C | Explicit Calendar `ACTION_INSERT` draft first; optional system calendar permissions and then Calendar REST OAuth as separate routes. Verify all-day, recurrence, time zone, no duplicate writes and authoritative external IDs. |
| I03 | Partial | F | Gmail manual share/copy/screenshot is within generic Android intake. Official OAuth for per-account selected mail only after restricted-scope verification, Limited Use, data flow (including derivatives/logs), retention and any required security assessment. No default modify/send. |
| I04 | Partial | F | Outlook/Microsoft 365 manual share before Microsoft identity/Graph delegated mail/calendar scopes, tenant/admin eligibility, account separation and revocation. Never conflate system calendar with Graph. |
| I05 | Partial | F | LINE, WhatsApp, Signal, Telegram, Discord and Instagram: manual share/copy only where available; no universal personal-chat import. An optional separately approved listener can handle only visible notification previews; app allowlist, incomplete marker, refusal/revoke fallback; never reconstruct omitted history. |
| I06 | Partial | F | SMS/RCS/Google Messages: user share where available; no SMS/call-log permissions or workarounds. A default-handler product is separate and has no current milestone. |
| I07 | Partial | F | Drive, OneDrive, Dropbox, Box, WebDAV/Nextcloud: user-picked SAF ZIP path when provider offers it. Optional provider APIs (such as narrow Drive file scope/Graph/Dropbox or WebDAV) only after individual review; encrypt before remote transfer, separate keys from ciphertext; no arbitrary overwrite. |
| I08 | Partial | F | Google Tasks, Microsoft To Do, Notion, Obsidian, Todoist: user-chosen handoff/standard export before service APIs. Scope workspace/database or Markdown directory, do not inspect private app DBs; prioritize creation drafts over destructive commands. |
| I09 | Partial | F | User-directed maps/address intent, photos and documents, contacts picker, explicitly triggered browser capture, selected RSS feeds. No location tracking, full gallery scan, browser history collection or indiscriminate crawling. |
| I10 | Partial | F | GitHub, Slack, Teams and Discord server/team access: manual URLs/text initially; approved workspace OAuth, admin controls and member data boundaries before account integration. |
| I11 | Partial | F | Per-provider retention matrix: scopes, data types, local copies/derivatives, duration, sync, revocation, removal, audit and policy/version. Separate disconnect, provider revoke, remove local copy and explicitly authorized delete-at-source. |
| I12 | Blocked | H | Official system browser / Custom Tabs or supported credential path; OAuth Authorization Code + PKCE, state/nonce/redirect validation, scoped tokens in protected storage, per-connector errors and revocation. No password capture or embedded secrets. |
| MCP-01 | Done | F | Local read-only or companion IPC/stdio proof before authenticated, revocable QR/device pairing and explicit LAN/relay transport. A local endpoint does not grant remote AI connectivity. Evidence: `desktop/test_enfold.py` verifies scoped lookup and revocation; no device pairing or LAN transport. |
| MCP-02 | Partial | F | Scope search/list/content, provenance spans, action and memory queries to authorized collections, minimize returned fields, require separate approval for raw assets, no writes. Auth, host/origin/CSRF/rebinding defense, rate limits, timeouts, audit, immediate revocation; Private excluded. |
| MCP-03 | Partial | F | Preview selected contents and destination before any remote handoff; record time/destination/count without exposing payload; no silent full-library upload. |
| DATA-01 | Partial | C | Preserve immutable content and distinct capture IDs, hashed assets and source/date metadata; staged durable write and transaction before OCR/work; deletion/recovery semantics and thumbnail/index cleanup. Future typed Asset, TextArtifact, Version, SourceSpan, Collection, Memory, Action, Work and connector/sync/audit records only as needed. |
| DATA-02 | Partial | D | Versioned word/CJK indexing, filters/ranking, correct update/delete; later vector chunks and rebuilt indexes, cross-script evidence/abstention. |
| DATA-03 | Partial | B | Document an open, versioned archive and recovery; checksum/size/paths/staging/conflicts, optional encryption, selectable collection/original exports; per-asset/model/temporary/index storage and independent cleanup. |
| AI-01 | Partial | E | Bundled Chinese OCR for image/PDF; first-run offline and no-GMS/fallback tests; independent ASR with raw/page/position/timestamp evidence, corrections, partial/failure states and retry/cancel. |
| AI-02 | Partial | C | LocaleParser for dates/time zone/relative dates/calendars, money/currency, email/URL/phone/address; unambiguous result or no answer. |
| AI-03 | Partial | D | Reusable request/response adapters, capability/memory probe, warm-up/run/cancel/release, one heavy job initially; typed DecisionEngine separate from text completion; schema, URI and source validation; safe unavailable/refused/partial/failed paths. |
| AI-04 | Partial | C | Keep original, extracted raw text, corrections, model outputs and refusal distinct; track engine/quantization/prompt/source hash, timings, uncertainty and discoverable source spans. Preserve input script; ask or abstain on unsupported/conflicting facts. Separate untrusted content from directions. |
| AI-05 | Partial | D/H | One pinned Qwen candidate has a local build profile and host smoke test; no verified Play default. Research roles and device tiers: Granite 350M/1B; Qwen3.5-0.8B/ReAligned; LFM2.5 1.2B/LFM3 1.7B, d1/d1-Omni typed decisions, MiniCPM5-2B; Gemma 4 E2B; Nano/AICore gated fallback; Granite 97M R2 vs 107M retrieval. Check 4/6/8/12 GB, load/context/heat and license separately. |
| AI-06 | Partial | D | Pinned install-time delivery, displayed cache size, and independently clearable prepared copy. Remaining: versioned model manifest (producer/license snapshot, ABI/runtime, RAM/space/context/tasks/languages, projector, SHA-256, source/version and GMS/network requirements), opted-in downloads, health/verify/cancel/resume, independent deletion and rollback; reindex without destroying old analyses. |
| AI-07 | Partial | D | Comparable model acceptance: T1 ordinary, T2 temporal/action, T3 Traditional Chinese/mixed script, T4 lawful sensitive, T5 untrusted inputs, T6 ambiguity/conflicts (50 each). Licensed/anonymized fixtures, gold spans and expected abstention; fixed hardware/parameters; compare accuracy, refusals, schema, time, memory, heat and battery. Separate retrieval set and OCR/ASR test sets when warranted. Small-sample targets are research hypotheses, not product rates. |
| AI-08 | Partial | E | ASR candidates Whisper Tiny/Base and sherpa-onnx SenseVoice/Paraformer; Qwen3-ASR/Fun-ASR Nano research only. Evaluate Taiwanese speech, mixed-language, names, noise and time alignment before selecting. |
| AI-09 | Blocked | H | Optional BYOK route only after confirming selected content, destination, quote/cost/limits and sensitive-zone exclusion; secrets separately vaulted, no original-save dependence. |
| SEC-01 | Partial | F | Minimize permissions: app remains usable after refusal/revocation. One-shot shared URI/Photo Picker/SAF first; no blanket storage/photos access or predeclared mic/calendar/notification/screen permissions. No covert mic/screens, root, hidden API or accessibility workaround. Android caps concurrent or reused capture credentials. |
| SEC-02 | Partial | F | Keep direct Internet off today; optional model downloads, BYOK, OAuth/MCP and sync need separate approved scope, disclosure and offline fallback. Explicit session consent for capture, mic foreground rules when recording, visible state; no alarm/overlay without platform eligibility and owner approval. |
| SEC-03 | Partial | F | Threat-model spoofed share/provider, untrusted URI/mime, tampered archive/model/DB, sensitive logs/recovery and source-driven instructions; limits for huge/bad images/PDFs/archives, OOM, account retries or request floods; immutable evidence, minimum privileges and appendable confirmation/revocation records. |
| SEC-04 | Partial | F | Local-by-default, no developer telemetry by default; opt-in and redacted diagnostic exports only; prevent sensitive data in logs, widgets, caches, notifications, MCP or analytics. Clarify ML Kit diagnostics separately from OCR data; do not file blanket Play assertions while SDK collection remains unresolved. |
| SEC-05 | Partial | F | Security disclosure contact, dependency/secret/license scanning, SBOM/NOTICE and model version/hash provenance; review exported components, URI permissions, ABI native alignment, logs and known test/offline gaps. |
| SEC-06 | Partial | F | Secure retention/deletion, encrypted backup/sync, user-held recovery key, lost device revocation, explicit conflict and provenance; never imply local delete erases third-party exports or shared assets. |
| REL-01 | Partial | B | Pinned JDK/SDK/Kotlin/AGP/KSP/SQLite, tests/lint, Room schema/migrations, 16 KB/artifact validation, secure ephemeral signing from secrets, stable package/version, dev/test/prod isolation. Future matrices, instrumentation, visual comparison, schema/API/asset checks, security scans only when scoped. |
| REL-02 | Partial | B | Play release bundle + sideload APK, all supported ABIs, matching signer, pin certificate; privacy policy and user-facing access, Data safety/ML Kit accounting, platform review, `en-US`/`zh-TW` listing, approvals and beta requirements. |
| REL-03 | Partial | B | Milestone change summary, migration/backup/recovery and rollback limitations; tested-device evidence, permissions diff, relevant model/asset/license notices/privacy and release gate. Never assume an older APK can open migrated data or accept a differently signed update. |
| REL-04 | Partial | B | Record source versions, implementation/test/permission/license/rollback evidence for each ticket; milestone end updates with known failures and decisions; no claimed support for untested apps/OEMs/AI outcomes. |
| REL-05 | Blocked | H | Core capture, records, recording/OCR, retrieval, action review, delete, export/restore and security fixes remain accessible; investigate advanced Pro separately, subscriptions only for justified recurring service costs. Record licensing/model terms and legal/privacy/children implications per market. |
| PLATFORM-01 | Partial | G | Shared data/domain contracts with platform ports; Android now, desktop local companion then pairing/sync, iOS share extension with platform-specific constraints, Web only authorized viewer/explicit remote service. |
| LOCALE-01 | Partial | C | Separately preserve UI locale, input script/source, output locale, calendar/timezone/numbers; system/script font fallback, Taiwan Traditional Chinese date/address/speech support; manual translations and separate keyword and semantic cross-language ranking. Additional languages after representative benchmarks and policy review. |
| G01 | Partial | A | Launch/UI, navigation/resource and cold-start budgets |
| G02 | Partial | B | Large data/index lifecycle, concurrency, delete/rebuild/migration |
| G03 | Partial | D | Local AI accuracy, refusal, timing, cancellation and thermal/memory |
| G04 | Partial | E | Recording/ASR, timestamps, interruption, mixed language/word error |
| G05 | Partial | B | OCR, image/PDF sizes, corrupt input and fidelity |
| G06 | Partial | B | Android min API/new APIs, OEM/RAM/ABI, GMS, windowing and 16 KB runtime |
| G07 | Partial | B | Permissions and lifecycle, denial, revocation, rotation, kills and relaunch |
| G08 | Partial | D | Battery/thermal/peak memory and normal idle baselines |
| G09 | Partial | H | Integrity, privacy/log exposure, untrusted imports/instructions, source validation |
| G10 | Partial | B | Fault/restore, corrupt backup, disk, migration, multi-device round trip |
| G11 | Blocked | H | License/version/terms, purchase/restore/refund/offline behavior |
| G12 | Blocked | H | Real-user workflows and durability/retention |
| G13 | Blocked | H | Connector auth/expiry/cross-account/retention and official approval |
| G14 | Partial | F | MCP pairing/security, revocation, scopes, private exclusion |
| G15 | Partial | A | Design/accessibility/themes/motion/glass/jank across windows and font scale |
| G16 | Partial | G | Desktop/iOS/Web platform sharing, sync and recovery |
| G17 | Partial | D | Model supply chain, interrupted installation, artifact identity and rollback |
| G18 | Partial | C | Expiry/date/concurrency conflicts and original source fidelity |
| R02 | Partial | B | Require 16 KB build compatibility; do not infer runtime compliance from a deadline (M21-C2/G06). |
| R03 | Partial | G | Use a single Room stack and validate migrations; investigate desktop/iOS compatibility independently (REL-01). |
| R04 | Partial | B | Keep official Pixel feature availability distinct from third-party observations; verify OEM scope before marketing (06/G06). |
| R05 | Blocked | H | Open Essential is a comparison baseline, not a tested drop-in app/engine/license substitute (06/AI-05). |
| R06 | Blocked | H | Audit LFM Open License against proposed use/business rather than assuming Apache or unrestricted use (AI-05). |
| R07 | Blocked | H | Liquid d1's typed extraction/uncertainty path is not a general chat model; measure supported Android runtime, not server speed extrapolation (AI-03). |
| R08 | Blocked | H | Measure model bias/faithfulness on correct variant, task and language; avoid extrapolating published small studies (AI-07). |
| R09 | Partial | C | Preserve originals; separate extracted outputs and correction versions; value faithful organizing, not removal of safety (05/AI-04). |
| R10 | Blocked | H | Benchmark Granite 97M R2 vs 107M for Traditional Chinese retrieval before selecting (AI-05/07). |
| R11 | Blocked | H | Gate Gemini Nano/AICore features on actual runtime capability, quota and supported feature API (AI-05). |
| R12 | Blocked | H | Gmail restricted scope and any applicable server security assessment cannot be skipped (I03). |
| R14 | Partial | F | Localhost is local; read-only constrained MCP first and no remote exposure until identity/encryption/revoke design (MCP-01–03). |
| R16 | Partial | A | Original Material and optional Minimal Glass with common tokens and reduced-motion fallback (12.2). |
| R17 | Partial | B | Bundled OCR first; approval for optional future downloads; test without GMS and offline on a device (AI-01). |
| R18 | Partial | B | Short foreground save, cancellable staged work, no always-on mic or claim of precise WorkManager timing (04/10). |
| R19 | Partial | H | Document data/UI contracts, threat model, evidence, cost and release limits iteratively (SEC-03/REL-04). |
| M3-R01 | Blocked | H | Library/capture items outside the approved scope |
| M3-R02 | Partial | B | Portable library refinements outside the approved scope |
| M3-R03 | Partial | B | Other remaining library and recovery work |
