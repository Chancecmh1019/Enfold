# Enfold product roadmap

## Offline completion pass

This pass targets items already authorized for offline operation. Full-row status
remains in the [checklist](CHECKLIST.md). The historical rows below are not the
status of the latest build. Merge and release acceptance are tracked separately.

| IDs | Completed engineering slice | Remaining acceptance or work |
| --- | --- | --- |
| 02, N2, I02, G18 | Compare timed starts as instants across event zones; preserve all-day civil dates and the saved time zone. Check weekly starts for eight weeks from the later start. Warn for equivalent one-off handoffs, including older audit rows. | Android calendar-app and time-zone-change behavior, other recurrence strategies, durations and external event IDs are not verified. The calendar editor alone can save. |
| 04, M3-R03, G05, G07 | Pause new OCR starts from Settings and keep the pause across restart. Resuming wakes the worker even if no capture changed. The current item may finish. | Device UI, hard process death and low-resource tests; AI and transcription scheduling are separate. |
| 01, 03, 05, 11, G09 | Export source-linked evidence as CSV from Library settings. Original text, OCR, ASR and corrections remain separate; each row carries a source-lane hash and text range. | This is evidence export, not an editable smart table or synchronization. Excel formula safety changes the spelling of dangerous spreadsheet cells. |
| 08, MCP-02, PLATFORM-01, G14, G16 | Desktop viewer and scoped stdio reader now accept unencrypted Enfold ZIP 4–6 metadata, preserving explicit item opt-in and excluding Private, excluded and trashed captures. | Native desktop windows on supported systems, encrypted desktop restore, pairing and sync are not covered. The snapshots are not live data and cannot be recalled. |
| 9.3, 9.4, G15 | Inbox, Collections and Settings share a scroll-responsive title. The Inbox retains its filter, search and selection actions. [Phone and tablet screenshots](https://github.com/Chancecmh1019/Enfold/actions/runs/53114991848) cover light/dark and 200% text. | TalkBack, foldable hardware and physical motion remain unverified. |
| AI-05–07, G03, G17 | [Paired 30-case Traditional Chinese benchmark](testing/structured-organizer-results.md) and [Play delivery gate](play/ai-delivery-gate.md) are recorded. Keep the new grouping opt-in; a failed model-evidence gate does not authorize a shipped default or pack. | Better source-line recall on fresh cases, fair comparison between model variants, opt-in delivery and physical tests. |

The owner-directed removal of the daily-focus presentation and capture-to-capture
comparison still stands. Neither is resurrected by this pass. Existing local
review and history remain available. New network scope, provider integrations,
hosted sync, billing, platform expansion decisions and Play submission are
[tracked separately](BLOCKED.md). This pass does not add permissions or change
the Room or backup schema, app version, package identity or signing.

## Review branch from 4e6840a

Owner authorized continuous A–H implementation on roadmap-complete. The tables below preserve the baseline. [Current per-ID status](CHECKLIST.md) supersedes baseline status. No release authorization.

* A. [Design research](design/REFERENCES.md), media wall, global theme and bold face, capture grid, detail and adaptive navigation. Prototype [build](https://github.com/Chancecmh1019/Enfold/actions/runs/52939632435) and [phone](https://github.com/Chancecmh1019/Enfold/actions/runs/52939634184). Room 4 and ZIP 3 unchanged. Physical accessibility, jank and Glass remain open.

* B. Readable export, original-only ZIP, OCR queue controls and host verification. No permission, database or backup change. Physical lifecycle, OEM and Play evidence outstanding.

* C. Action drafts, user confirmation audit, pinning, privacy exclusions and expiry. Room 5 / ZIP 4. See SPEC for fallback and disclosure. No new permission.

* D. Literal span extraction and field ranking, SAF model staging, synthetic T1–T6 harness. No model benchmark or generative engine claim. No schema change.

* E. Optional RECORD_AUDIO, PCM recording, playback and Vosk/JNA transcription. Device, ASR and accuracy unverified. No new schema, no bundled ASR model. See NOTICE.

* F. Confirmed manual contacts/maps, integration boundaries and local scoped stdio MCP. See CONNECTIONS. No remote integrations or additional permissions.

* G. Daily in-app draft count with test/disable and last execution, and the desktop snapshot viewer. Capture-to-capture comparison is deferred; its app screen and CSV action have been removed. Standard readable exports and OCR version differences are unchanged. Manual SAF recovery only. No new permissions or schema.

* H. No Later rollout conditions met. See BLOCKED and the per-ID checklist for engineering gaps, evidence and owner decisions.

## How to use this document

This is an English requirements and status map for the V4.0 planning baseline,
reconciled with the current Android repository. It is not release authorization.
The milestone sequence below takes precedence over the V4.0 phase names.
Keep application version `0.0.1` (code `1`) and the existing release identity
unless the owner explicitly changes them.

**Permanent contribution rule:** no emoji in project-produced chat or reports,
UI strings, code, comments, commits, docs, sample data, fixtures or screenshots.
Use vector UI icons. Never modify emoji in user-saved content.

- **Done**: the named, bounded scope is implemented, with the evidence indicated.
  A green build or JVM test does not establish an Android device result.
- **Partial**: some functionality, scaffolding, or gate evidence exists; the
  rest is explicitly listed.
- **Not started**: not in the current product; research candidates are not
  commitments. **Decision required** identifies a choice before work or release.
- Evidence baseline: [M2 commit](https://github.com/Chancecmh1019/Enfold/commit/9a7b71389aa27bf0868c5377b3bd6b61a291a73e)
  and [signed M2 CI](https://github.com/Chancecmh1019/Enfold/actions/runs/52892759313).
  M2.1 delivery evidence: [implementation](https://github.com/Chancecmh1019/Enfold/commit/43b3a610452bb72bc9e7e3dbec5b307be56bc67b)
  and [build and signed-artifact checks](https://github.com/Chancecmh1019/Enfold/actions/runs/52895698992).
  Build results and downloadable artifacts are authoritative on the run page.
  The scoped JVM suite passed locally (13 tests, including the three new
  OCR/recovery/migration cases). No Android device or emulator was available.
  Release artifacts and JVM results do not imply a Play submission or device
  certification.

Build an Android-first, brand-independent personal information hub: capture,
understand, organize, retrieve, confirm, then use or export. Save originals
before analysis. Local capture, search, edit, deletion and migration must keep
working without a model download, service sign-in, or Internet connection.
Support Android API 26+; treat 4 GB RAM as a real-device target for the basic
workflow, not a guarantee for optional models. Do not adopt proprietary brand
assets, hidden platform APIs, covert capture, or unreviewed autonomous actions.

## Milestones and stop points

Each milestone owns work, not an automatic approval to start it. Security, user
data integrity, legal and owner decision gates come before publication.

| Milestone | Status | Scope and exit evidence |
| --- | --- | --- |
| M2.1 | **Partial** | Draft/OCR fixes, phones/tablets/foldables/ChromeOS layout, release AAB+APK and Play preparation. CI, signature, permissions and alignment evidence; phone/tablet smoke only if an emulator/device is available; otherwise not device-tested. Google Play approval is separate. |
| M2.2 | **Done** for the scoped build and visual review | Permanent window-size navigation and bundled Noto Serif typography, current Settings and Trash destinations, signed release artifacts, and a completed manually triggered emulator screenshot review. Physical API 26, foldable and ChromeOS validation remains separate. |
| M3 | **Partial** against the full roadmap | The scoped M3 delivery implements manual collections, grouped Timeline, system camera, outbound share, launcher shortcuts, encrypted backups and a skippable introduction. M3.1 adds the capture widget, confirmed link intake, selective backup, restore preview and storage breakdown. Remaining roadmap work is listed below; this is not authorization to start M4. |
| M4 | **Not started** | Own design tokens, adaptive/navigation polish, accessibility, low-end and reduced-motion fallbacks, lab-measured original animations and optional Glass. M2.1 adaptive safety work does not close M4. |
| M5 | **Not started** | Deterministic action drafts and user confirmation, evidence-linked Memory, expiry/conflicts and user correction/retention controls. No high-risk writes without a durable confirmation and audit. |
| M6 | **Not started** | Optional local AI, structured parser/engine interfaces, model package checks, explainable retrieval, benchmark and no-model fallback. No model winner or network permission assumed. |
| M7 | **Not started** | User-started voice capture, offline ASR, editable timestamped transcript and personal lexicon. Optional IME is a separate decision. |
| M8 | **Not started** | Opt-in officially authorized integrations and constrained read-only MCP; independent consent, revocation, isolation, retention and provider-compliance gates. |
| M9 | **Not started** | Allowlisted automation, source-linked tables, desktop companion and staged encrypted sync/recovery. |
| Later | **Not started** | Conditional iOS/Web, more languages, and paid advanced features after device, retention, policy and owner gates. |

## Shipped foundation and current evidence

| ID / scope | Status | Milestone | Evidence and gaps |
| --- | --- | --- | --- |
| BASE-01 Android-only two-module Kotlin/CMP foundation | **Done** | M1 | `:androidApp`, `:shared`, version catalog and workflow. Kotlin 2.4.20, CMP 1.13.0, AGP 9.3.1, Room 3.0.3, min 26/target 36/compile 37.1. Shared code is not a desktop/iOS app. |
| BASE-02 Capture and storage | **Done** for accepted scope | M1/M1.1 | `CaptureIntents`, `CaptureStore`, `CaptureModel`, `TextCaptureTile`; text/share/Photo Picker/SAF, checked storage, inbox/detail, CJK grams, Trash, stream ZIP, v1 schema. No device-wide history, camera capture mode, or gesture vendor integration. |
| BASE-03 Local OCR and backup compatibility | **Done** for accepted code/CI scope; **not device-tested** | M2 | `OfflineOcr`, `Records`, `Archive`, schema v2 and tests. Bundled Chinese OCR for images/PDFs and searchable raw/corrected text; pending job restarts after reopening; v1 ZIP import. Device OCR, offline behavior and process-death recovery remain unverified. |
| BASE-04 Draft/queue resilience and adaptive layout | **Partial** | M2.1 | Implemented in `DraftStore`, `BoundedOcrText`, Room schema v3 and tests, width-based list/detail in `EnfoldScreen`, adaptive icon and inset changes. The scoped JVM cases pass; device behavior remains unverified. |
| BASE-05 Release packaging and Play preparation | **Partial** | M2.1 | M2 signed APK passed local archive/certificate checks and CI. M2.1 adds same-key signed APK/AAB verification and Play documents. No Play Console changes, approved release, distribution signing confirmation, or device smoke pass to claim. |

Module/file names here omit the Android source base
`androidApp/src/main/java/com/enfold/studio/` when unambiguous.
[Current product spec](SPEC.md) describes the implemented format and workflows;
a planned field here is not present in the live database by implication.

### M2.1 work-item crosswalk

These statuses separate source changes from the tests, packaging checks and
runtime verification required to close them. All entries in this table belong
to **M2.1**.

| ID | Status | Code or remaining evidence |
| --- | --- | --- |
| M21-A1 | **Partial** | `DraftStore` debounce and background flush with ordered writes; actual process death/recreation is not device-tested. |
| M21-A2 | **Partial** | `BoundedOcrText` and persisted partial outcome retain bounded PDF text; scoped unit test and real PDF smoke are different evidence. |
| M21-A3 | **Partial** | `Records`/schema 3 and OCR job logic persist interrupted attempt count, reset manual retries and isolate per-job allocation failure; process-death/OOM behavior still needs device evidence. |
| M21-A4 | **Partial** | Inbox action queues never-processed images and PDFs only; device click-through unverified. |
| M21-B1 | **Partial** | `EnfoldScreen` uses width classes, adjacent list/detail where appropriate, and state for selection, scrolling and edits; rotate/fold/resize behavior not device-tested. |
| M21-B2 | **Partial** | Safe drawing and IME padding in panes and dialogs; device input visibility pending. |
| M21-B3 | **Partial** | Scrollable landscape/large-font controls; 200% font-scale reachability must be exercised. |
| M21-B4 | **Partial** | No manifest orientation/resize lock or required hardware; basic pointer/focus/keyboard handling exists. ChromeOS and device input checks remain. |
| M21-B5 | **Partial** | Adaptive launcher resources for API 26+, plus the API 33+ monochrome layer; launcher verification pending. |
| M21-C1 | **Partial** | Main/manual CI signs both release outputs with the current key and verifies matching certificates. The linked build run is the proof of certificate identity and artifact availability; Play-distributed signer verification is an owner gate. |
| M21-C2 | **Partial** | Keep all existing ABIs; `check-apk.sh` and `check-aab.sh` verify package policy, in addition to any later device checks. |
| M21-C3 | **Done** for documentation check | Official Google requirements are linked and scoped in the [release checklist](play/release-checklist.md); this is not Play approval. |
| M21-C4 | **Partial** | Privacy, Data safety, dual-language listing, and checklist exist; `PreparePrivacyAsset` and `EnfoldScreen` package and display the privacy text offline. Public policy hosting, final SDK declaration and app-store operation remain separate owner tasks. |
| M21-C5 | **Done** for documentation check | Same-app-signing-key tradeoff and owner-only PEPK/import verification described; no Play enrollment or signing change performed. |

## V4.0 product requirements (01–12)

The scores and original priorities are retained for traceability, not treated as
delivery approval. A legal, privacy, security, or platform block cannot be
overridden by a score.

| ID | V4.0 requirement | Status | Milestone | Current boundary and remaining work |
| --- | --- | --- | --- | --- |
| 01 | Portable database and complete export, 93 (Core/P1) | **Partial** | M3; sync in M9 | `Archive`/`CaptureStore`: user-picked ZIP, JSONL, original assets, integrity/path checks, duplicate handling, prior-version import, OCR coverage and optional password-encrypted backups. Whole-library basic export must remain free. M3.1 adds item/collection export, validated restore preview and storage reporting. Original-only and readable Markdown/CSV exports and large-volume cross-device validation remain. Never conflate device-bound keystore keys with a portable recovery key. |
| 02 | Trusted Action Center, 92 (P1) | **Not started** | M5 | Evidence-linked proposals and explicit create/edit/reject/review states; date/time-zone/recurrence/duplicate/conflict handling; confirm the destination and payload before external writes. Begin deterministic and user-confirmed; clarify ambiguity instead of inventing deadlines. System Calendar `ACTION_INSERT` before account OAuth or direct calendar access. Keep an audit record; only offer Undo when real. |
| 03 | Provenance and user-controlled memory, 91 (P1) | **Partial** | Manual collections in M3; provenance in M5; retrieval in M6 | Original assets, source metadata, correction separation and CJK keyword matching exist. M3 adds manual collections. Next: source spans and provenance graph, pin/exclude/correct/expiry, explain recommendations and optional semantic reranking with citation/abstention. Editing or deleting the source must update retrieval; generated inference cannot become source evidence. |
| 04 | Durable work queue and recovery, 90 (Core) | **Partial** | M2.1/M3; shared scheduling in M6–M9 | `Records`/`OfflineOcr` persist OCR metadata. M2.1 budgets automatic retries and preserves partial OCR; no always-on worker or multi-task orchestrator. Add visible queue, per-item reasons, progress, cancellation/resume/idempotence across work types, backoff and power/storage constraints, concurrency budget, checkpointing. Distinguish process restart from background execution. |
| 05 | Faithful capture of sensitive content, 90 (Core) | **Partial** | M3/M6 | Nothing generated replaces original bytes; OCR/correction separated. Add immutable analysis and correction versions, source-linked quote view, visible refusal/uncertainty, sensitivity/exclusion controls and evidence-backed model comparison. No claim of universal unbiased processing, censorship-free operation or authority for embedded instructions. |
| 06 | Cross-brand capture, 88 (Core) | **Partial** | M3; voice in M7 | Android Sharesheet/SEND_MULTIPLE, text entry, picker and Quick Settings tile converge on local capture. M3 adds system camera and launcher shortcuts; M3.1 adds a content-free capture widget and confirmed link intake. Explicit recording remains; only propose Quick Tap/RegiStar/assistant where device-supported. Screen capture is optional, per-session platform consent; no universal hardware hook or accessibility bypass. Check URI lifetime, MIME/size, lockscreen and repeated delivery behavior. |
| 07 | User-authorized integrations, 81 (P2) | **Partial** for narrow manual input only | M3 manual input; M8 connectors | Generic share and picker transport exists, not a Gmail/LINE/etc. connector; no guarantee of whole content from a sending app. Add independent accounts/scopes, visible data flows, import preview and selective permissions, per-service retention, disconnect/revoke/remove local copies, explicit external-write confirmation. See integration track. |
| 08 | Constrained read-only MCP, 81 (P2/experimental) | **Not started** | M8; desktop in M9 | Start on one device or a desktop companion via authenticated local IPC/stdio; selected collections only, private excluded. Localhost is not a cloud bridge. Optional paired+encrypted transport is a separate decision; use revocable scopes, minimal fields, audit, quotas and on-device or selected data only. No publicly exposed port or MCP writes. |
| 09 | Taiwan Traditional Chinese offline speech and lexicon, 80 (P2) | **Not started** | M7 | User-started visible recording, playback/original audio, editable timed transcript and terms dictionary; offline ASR distinct from rewriting. Prefer explicit mic consent and proper foreground/background rules. Optional IME is a separate choice; no password-field recording. |
| 10 | User-defined conditional automation, 75 (P3) | **Not started** | M9 | A narrow allowlisted trigger/action rule builder with preview, test/disable/history, deduplication, no high-risk unconfirmed writes. Battery/time-zone/failure checks; background scheduling is not a precise alarm. No covert monitoring or general-purpose Android agent. |
| 11 | Source-linked smart tables, 75 (P3) | **Not started** | M9 | Select captures and columns, extract as drafts, link each value to its media/page/span, preserve units/date/currency, review or mark unknown, export formula-safe CSV. Not a full spreadsheet; compare three starter templates before expansion. |
| 12 | Cross-device continuity / E2EE sync, 75 (P3) | **Partial** for manual ZIP only; **not started** for sync | M9 | Manual backup is not encrypted pairing/sync. Add user-selected destinations, secure device identity and recovery/revocation, encrypted payload, conflict visibility, deterministic merge or CRDT after comparison, offline queue and cross-version recovery. Do not promise WebDAV or desktop availability until implemented and tested. |

### Additional proposals (N1–N8)

| ID | Requirement and parent | Status | Milestone | Planned scope |
| --- | --- | --- | --- | --- |
| N1 | Expiry and stale-content notices (03/02) | **Not started** | M5/M9 | `expiresAt` plus explicit stale warranty/price/event, preserve historical source. |
| N2 | Conflicting sources (02/03) | **Not started** | M5/M9 | Rule-first conflicting times/dates, show both sources and ask; do not resolve by model assertion. |
| N3 | Manual inclusion/exclusion rules (03/05) | **Not started** | M5; safeguards in M6 | Per-source/type/user controls for analysis, memory and action generation; Private exclusion. |
| N4 | Manual handoff to other apps (06/07) | **Done** in source; recipient-app behavior not device-tested | M3 | Android Sharesheet sends only the selected original text or file. |
| N5 | Privacy Zones (07/08) | **Not started** | M5/M8 | Work/personal/private domains, explicit AI/sync/widget/MCP visibility, secure defaults. |
| N6 | Device load estimates and model advice (04/AI) | **Not started** | M6 | Files/RAM estimate, recent latency/thermal evidence and legitimate device fallback; no auto-forced download. |
| N7 | Capture templates (02/11) | **Not started** | M5/M9 | Start with a measured subset of editable activity, warranty, menu, meeting or ticket templates. |
| N8 | Inbox focus mode and digest scheduling (04/10) | **Not started** | M9 | User-opted regrouping/reminders for unfinished work; no added default notifications. |

## Screens, edge states, and design

M2.2 has exactly three implemented destinations: Inbox, Trash and Settings.
Capture is an Inbox action and search stays inside the existing views. The
future Home/Library/Search/Actions concept is planning only and does not
justify a placeholder or unused module.

### Permanent M2.2 rules and Library follow-ups

| ID | Requirement | Status | Milestone |
| --- | --- | --- | --- |
| M22-NAV | Use the live window, not a device-model guess or scaled layout. Below 600 dp: bottom navigation and one pane; 600–839 dp: rail and grid or list/detail; 840 dp and above: rail and width-bounded list/detail. Short heights use compact headers and rail. Give separating hinges their own gap when using both sides, and preserve selection, scroll and unsaved edits. | **Partial**: implementation in `EnfoldScreen`; screenshot and physical coverage are separate evidence. | M2.2 |
| M22-FONT | All app-drawn text uses the central bundled Noto Serif typography, including controls, fields, dialogs and user content; Traditional Chinese uses Noto Serif TC glyphs. This replaces Noto Sans TC. Each future UI language must ship its own appropriate Noto Serif variant and license. No downloadable fonts; allow system emoji and genuinely missing glyphs, and exclude system-owned surfaces. | **Partial**: bundled implementation; visual and API-level evidence recorded separately. | M2.2 and every future locale |
| LIB-01 | Manual collections with user-controlled membership and organization; no generated or automatic grouping requirement. | **Done** in source; Room v4 with membership foreign keys and ZIP v3. | M3 |
| LIB-02 | Inbox cards/timeline with readable metadata, chronology and grouping. | **Done** in source: adaptive card grid and a date-grouped Timeline, with shared keyword and type filters. | M2.2 cards; M3 timeline |
| LIB-03 | Settings screen exposes real ZIP export, ZIP import and the in-app privacy policy only. | **Done** for the M2.2 code scope; device and Play evidence is separate. | M2.2 |
| LIB-04 | Trash retention and ownership: retain until restore or explicit permanent deletion; no time-based purging by default. Any future timed policy needs an owner decision, clear warning and shared-asset safety. | **Done** for current manual retention; timed policy **not started**. | M2.2 documentation; optional policy in M3 only after approval |

#### M2.2 delivery evidence

- Implementation: [commit 4656d266](https://github.com/Chancecmh1019/Enfold/commit/4656d266b19609f023773e0686f9c152ca48aba2).
- [Signed Android build](https://github.com/Chancecmh1019/Enfold/actions/runs/52897256497):
  APK and AAB share the existing release certificate. The APK grew from
  59,148,000 to 65,132,682 bytes. Both artifacts contain the same bundled
  font digest and both unmodified OFL notices.
- [Manual visual workflow](https://github.com/Chancecmh1019/Enfold/actions/runs/52897693762):
  reviewed all [12 PNGs](https://github.com/Chancecmh1019/Enfold/actions/runs/52897693762/artifacts/18302825428)
  across 411 dp phone portrait, 731 dp phone landscape, 720 dp medium, and
  1280 dp expanded configurations. Includes zh-TW at 100% and 200%, mixed
  text, platform emoji, Settings and Trash. The selected note remained
  open through the phone rotation. Long content below the viewport is
  scrollable; no text overlap or malformed glyphs were observed in the
  captured views. That is not runtime coverage for API 26, physical hinges,
  every IME or ChromeOS, or every unsaved-edit transition.

Future screens remain in the following matrix for traceability.

| V4.0 screen ID | Status | Milestone | Implemented versus pending |
| --- | --- | --- | --- |
| 9.1 Navigation | **Partial** | M2.2/M4 | Inbox, Trash and Settings use the M22-NAV window-size rule; Library/Actions and predictive navigation remain future work. |
| 9.2 Onboarding | **Partial** | M3/M6 | M3 adds a skippable introduction without permissions. Optional model/device guidance remains. |
| 9.3 Home light | **Partial** | M3/M4 | Material components and inbox/search/capture entry. User greetings, richer recent/draft summaries and diagnostics remain. |
| 9.4 Home dark and low-resource | **Partial** | M3/M4 | Dark/dynamic theme exists; accessible contrast, low-resource mode and selectable solid fallback remain. The library must remain usable with AI off. |
| 9.5 Capture sheet | **Partial** | M3/M4; voice in M7 | Dialog for text/images/files and system pickers; original-save feedback. Voice/approved screen capture and emphasized transitions remain. |
| 9.6 Capture detail | **Partial** | M3/M5–M7 | Original file/text, images and paged PDFs, title/note edits, OCR/correction, Trash/delete. Source overlays, audio/ASR and cited/versioned AI results remain. |
| 9.7 Search | **Partial** | M3/M6 | CJK keyword and one-character fallback, OCR/text fields, no-result state. Filter chips, explained ranking, cross-language retrieval and citation-grounded answers remain. |
| 9.8 Action Center | **Not started** | M5 | Review/accept/reject drafts with source, conflict, destination and any real undo. |
| 9.9 Voice | **Not started** | M7 | Large recording state/meter/time/stop, editable transcript and optional wide split review. |
| 9.10 Integrations Hub | **Not started** | M8 | Explain local share, opt-in login, required system access, unavailable features, revocation and data flow. |
| 9.11 Models & Privacy | **Partial** | M2.1/M6/M8 | Bundled OCR and in-app privacy text implemented via the bundled policy asset; package verification is on the linked build run; device UI is unverified. Model manager, install/removal/storage diagnostics, Privacy Zones, upload/permission audits and user-toggle rules remain. |
| 9.12 Edge states | **Partial** | M3–M9 | Empty/search/loading/error and OCR status exist. Document recovery for disabled permission, unsupported shortcut, offline/model missing or corrupt, interrupted download/recording, expired connector, full disk, killed process, large inbox and backup conflicts. |

### Design and motion requirements

| ID | Requirement | Status | Milestone |
| --- | --- | --- | --- |
| 12.1 Original brand and hierarchy | Independent, restrained Material-based interface, original assets and comparable interaction without branded code or fonts. | **Partial**: current Material UI and adaptive icons, no frozen design system. | M4 |
| 12.2 Dual modes | Material Expressive (default) and optional Minimal Glass; same functionality, layout and accessibility. | **Partial**: Material UI only; no separate mode selector or Glass. | M4 |
| 12.3 Tokens | Shared semantic color, typography, spacing, shape, spatial/effects motion and tonal elevation rules; optional dynamic color, 48 dp minimum interactive targets, system fonts or licensed fallbacks and no fixed pixel layouts. | **Partial**: Material typography/spacing/dynamic color used; no dedicated token and contrast guide. | M4 |
| 12.4 Motion | Motion catalog M01–M18 below. | **Partial** for ordinary navigation/recovery only. | M4; feature-specific integration later |
| 12.5 Glass | Capability tiers: local refraction/blur on suitable API 33+; reduced/precomputed blur on 31–32; solid or low-transparency fallback on older API, power/heat/low GPU or user setting. Keep body text clear. | **Not started** | M4; **Decision required** after performance/visual trial. |
| 12.6 Accessibility and performance | 200% font, TalkBack order, contrast/color blindness, mouse/keyboard, restart-safe edits, folding/tablet/landscape, reduced animation/transparency, gesture and 3-button nav; 60 Hz budget and measured jank. | **Partial**: adaptive layout and reachability code; acceptance across devices, accessibility tools and measured jank pending. | M2.1/M4 |
| 12.7 Design handoff | Navigation map, screen states across modes/sizes/font scales, reusable token/component guide, motion spec, accessibility and selected regression captures. | **Not started** as formal deliverables; M2.1 avoids unnecessary tests. | M4 |

| Motion ID | Planned behavior | Status | Milestone |
| --- | --- | --- | --- |
| M01 | Capture control compresses and rebounds on press without moving the rest of UI. | **Not started** as custom motion. | M4 |
| M02 | Animate from capture into inbox only after successful durable commit. | **Not started**; plain success feedback is present. | M4 |
| M03 | Source-aligned shared element expands into detail and reverses on supported back transition. | **Not started** | M4 |
| M04 | System predictive back when supported, normal back on older devices; no gesture interception to force animations. | **Partial**: ordinary back handling only; predictive transition not verified. | M4 |
| M05 | Settings section expands into detail while retaining its visual origin. | **Not started** | M4/M6/M8 |
| M06 | Elastic capture mode selector with a simple color switch when motion is reduced. | **Not started** | M4 |
| M07 | IME-safe capture sheet enters/exits with a lightweight spring. | **Not started** as custom motion; M2.1 insets are a separate foundation. | M4 |
| M08 | Optional local palette accents in detail without highlighting private image color. | **Not started** | M4 |
| M09 | Accessible sticky title fades in on scroll without clipping at large font sizes. | **Not started** | M4 |
| M10 | Search entry transitions while keeping focus and keyboard state. | **Not started** | M4 |
| M11 | Confirmed-action chip and honest undo or external calendar review. | **Not started** | M5 |
| M12 | User-started recording control changes into waveform; optional haptic on stop, visible actual start. | **Not started** | M7 |
| M13 | Localized theme transition, instant when motion is disabled. | **Not started** | M4 |
| M14 | Visible-item gallery fold only; stable keys and no off-screen animation work. | **Not started** | M4 |
| M15 | Stable inline failure and retry with no shaking or flashing. | **Partial**: plain inline recovery, advanced transition spec not exercised. | M4 |
| M16 | First item enters with restrained scale/fade while preserving focus. | **Not started** | M4 |
| M17 | Only deliberate user drag/drop animates grouping; automated suggestions cannot rearrange the list below the user. | **Not started** | M4/M5 |
| M18 | Global reduced-motion behavior follows system animation scale and completes immediately at zero; haptics can be disabled. | **Not started** as an explicit product control. | M4 |

V4.0’s design overview mentions 16 motion deliverables but enumerates 18
motion IDs; track all M01–M18. Motion precision and Glass tiers are candidates,
not claims about iOS parity or measurements on Android hardware.

## Integrations and external data

No account/API integration is enabled by this roadmap. Default to Android
sharing, picker or explicit handoff; never assume a sender will provide a
whole document, message thread or history. Every future connection requires
an evidence-based scope, preview, safe offline fallback and the ability to
disconnect. Provider status, official policies and approval are not interchangeable.

| ID | Requirement | Status | Milestone / decision |
| --- | --- | --- | --- |
| I01 / 10.1 | Android Sharesheet, temporary URI grant, Photo Picker and SAF; relevant supported MIME types only and no all-files access. M3.1 supports explicitly targeted HTTP(S) VIEW entry with confirmation, without advertising itself as a browser; audio/Office handling and universal OEM behavior remain unverified or pending. | **Partial** | M3; audio M7 |
| I02 / 10.2 | Explicit Calendar `ACTION_INSERT` draft first; optional system calendar permissions and then Calendar REST OAuth as separate routes. Verify all-day, recurrence, time zone, no duplicate writes and authoritative external IDs. | **Not started** | M5 then M8; **Decision required:** direct calendar access/sync. |
| I03 / 10.3 | Gmail manual share/copy/screenshot is within generic Android intake. Official OAuth for per-account selected mail only after restricted-scope verification, Limited Use, data flow (including derivatives/logs), retention and any required security assessment. No default modify/send. | **Partial** for generic manual intake; OAuth **not started** | M3/M8; **Decision required:** scope, verification, costs and any server processing. |
| I04 / 10.4 | Outlook/Microsoft 365 manual share before Microsoft identity/Graph delegated mail/calendar scopes, tenant/admin eligibility, account separation and revocation. Never conflate system calendar with Graph. | **Partial** for generic manual intake; account integration **not started** | M3/M8; **Decision required:** enterprise scopes and tenant support. |
| I05 / 10.5 | LINE, WhatsApp, Signal, Telegram, Discord and Instagram: manual share/copy only where available; no universal personal-chat import. An optional separately approved listener can handle only visible notification previews; app allowlist, incomplete marker, refusal/revoke fallback; never reconstruct omitted history. | **Partial** for generic manual intake; listener/account access **not started** | M3/M8; **Decision required:** whether to pursue notification access and policy review. |
| I06 / 10.6 | SMS/RCS/Google Messages: user share where available; no SMS/call-log permissions or workarounds. A default-handler product is separate and has no current milestone. | **Partial** for generic sharing only | M3/M8 policy verification if considered; **Decision required** before any scope expansion. |
| I07 / 10.7 | Drive, OneDrive, Dropbox, Box, WebDAV/Nextcloud: user-picked SAF ZIP path when provider offers it. Optional provider APIs (such as narrow Drive file scope/Graph/Dropbox or WebDAV) only after individual review; encrypt before remote transfer, separate keys from ciphertext; no arbitrary overwrite. | **Partial** for SAF; provider-specific access **not started** | M3/M8/M9; **Decision required:** providers, Internet and sync security. |
| I08 / 10.8 | Google Tasks, Microsoft To Do, Notion, Obsidian, Todoist: user-chosen handoff/standard export before service APIs. Scope workspace/database or Markdown directory, do not inspect private app DBs; prioritize creation drafts over destructive commands. | **Not started** | M5/M8; **Decision required:** which providers and scopes. |
| I09 / 10.9 | User-directed maps/address intent, photos and documents, contacts picker, explicitly triggered browser capture, selected RSS feeds. No location tracking, full gallery scan, browser history collection or indiscriminate crawling. | **Partial**: Photo Picker/SAF, one-number contact preview and local save, validated manual URL preview and save, and user-initiated map intent. RSS and account connectors remain unavailable. External-device behavior still needs verification. | M3/M8; companion/web Later. |
| I10 / 10.10 | GitHub, Slack, Teams and Discord server/team access: manual URLs/text initially; approved workspace OAuth, admin controls and member data boundaries before account integration. | **Partial** for generic URL/text intake; team integration **not started** | M8 research / Later for team mode; **Decision required**. |
| I11 / 10.11 | Per-provider retention matrix: scopes, data types, local copies/derivatives, duration, sync, revocation, removal, audit and policy/version. Separate disconnect, provider revoke, remove local copy and explicitly authorized delete-at-source. | **Not started** | M8; **Decision required** per service. |
| I12 / 10.12 | Official system browser / Custom Tabs or supported credential path; OAuth Authorization Code + PKCE, state/nonce/redirect validation, scoped tokens in protected storage, per-connector errors and revocation. No password capture or embedded secrets. | **Not started** | M8; **Decision required:** provider registration/verification. |
| MCP-01 / 11.1–11.3 | Local read-only or companion IPC/stdio proof before authenticated, revocable QR/device pairing and explicit LAN/relay transport. A local endpoint does not grant remote AI connectivity. | **Not started** | M8 PoC; M9 companion; **Decision required:** remote transport/operations. |
| MCP-02 / 11.4–11.6 | Scope search/list/content, provenance spans, action and memory queries to authorized collections, minimize returned fields, require separate approval for raw assets, no writes. Auth, host/origin/CSRF/rebinding defense, rate limits, timeouts, audit, immediate revocation; Private excluded. | **Not started** | M8 |
| MCP-03 / 11.7 | Preview selected contents and destination before any remote handoff; record time/destination/count without exposing payload; no silent full-library upload. | **Not started** | M8/M9; **Decision required** before remote use. |

## Data and AI/runtime requirements

Read [SPEC.md](SPEC.md) for the actual data model. Preserve the product's
no-model baseline regardless of experimental engine outcomes.

| ID | Requirement | Status | Milestone |
| --- | --- | --- | --- |
| DATA-01 / 6.1–6.2, L0 | Preserve immutable content and distinct capture IDs, hashed assets and source/date metadata; staged durable write and transaction before OCR/work; deletion/recovery semantics and thumbnail/index cleanup. Future typed Asset, TextArtifact, Version, SourceSpan, Collection, Memory, Action, Work and connector/sync/audit records only as needed. | **Partial**: originating Capture/hash/transaction, OCR and Trash are real; richer types, expiry and private scopes not yet delivered. | M1–M3, then M5–M9 |
| DATA-02 / 6.3 | Versioned word/CJK indexing, filters/ranking, correct update/delete; later vector chunks and rebuilt indexes, cross-script evidence/abstention. | **Partial**: bounded CJK grams and match filters; no multilingual ranking/embedding. | M3/M6 |
| DATA-03 / 6.4–6.5 | Document an open, versioned archive and recovery; checksum/size/paths/staging/conflicts, optional encryption, selectable collection/original exports; per-asset/model/temporary/index storage and independent cleanup. | **Partial**: verified scope is basic ZIP and previous-version imports, plus optional authenticated backup encryption. M3.1 adds a read-only storage dashboard, selected items and collection exports, and validated restore preview. Original-only and other discussed formats remain. | M3/M6/M9 |
| AI-01 / L1, R17 | Bundled Chinese OCR for image/PDF; first-run offline and no-GMS/fallback tests; independent ASR with raw/page/position/timestamp evidence, corrections, partial/failure states and retry/cancel. | **Partial**: OCR exists; no measured device/GMS matrix, span/history or ASR. | M2.1/M3/M7 |
| AI-02 / L2 | LocaleParser for dates/time zone/relative dates/calendars, money/currency, email/URL/phone/address; unambiguous result or no answer. | **Not started** beyond recognizing text/URLs at intake. | M5; locale expansion Later |
| AI-03 / L3 and 7.5 | Reusable request/response adapters, capability/memory probe, warm-up/run/cancel/release, one heavy job initially; typed DecisionEngine separate from text completion; schema, URI and source validation; safe unavailable/refused/partial/failed paths. | **Not started** | M6 |
| AI-04 / L4 and 7.6 | Keep original, extracted raw text, corrections, model outputs and refusal distinct; track engine/quantization/prompt/source hash, timings, uncertainty and discoverable source spans. Preserve input script; ask or abstain on unsupported/conflicting facts. Separate untrusted content from directions. | **Partial**: raw OCR and corrections separate; no model/version/provenance audit or generative safeguards to validate yet. | M5/M6/M7 |
| AI-05 / 7.2–7.3 | Research roles and device tiers, not shipping defaults: Granite 350M/1B; Qwen3.5-0.8B/ReAligned; LFM2.5 1.2B/LFM3 1.7B, d1/d1-Omni typed decisions, MiniCPM5-2B; Gemma 4 E2B; Nano/AICore gated fallback; Granite 97M R2 vs 107M retrieval. Check 4/6/8/12 GB, load/context/heat and license separately. | **Not started**; bundled OCR is not a generative model. | M6; **Decision required:** any shipped checkpoints, engines and optional downloads. |
| AI-06 / 7.4, G17 | Versioned model manifest (producer/license snapshot, ABI/runtime, RAM/space/context/tasks/languages, projector, SHA-256, source/version and GMS/network requirements), opted-in downloads, health/verify/cancel/resume, independent deletion and rollback; reindex without destroying old analyses. | **Not started** | M6; **Decision required:** INTERNET permission, hosts/mirrors and license compatibility. |
| AI-07 / 7.7, G03 | Comparable model acceptance: T1 ordinary, T2 temporal/action, T3 Traditional Chinese/mixed script, T4 lawful sensitive, T5 untrusted inputs, T6 ambiguity/conflicts (50 each). Licensed/anonymized fixtures, gold spans and expected abstention; fixed hardware/parameters; compare accuracy, refusals, schema, time, memory, heat and battery. Separate retrieval set and OCR/ASR test sets when warranted. Small-sample targets are research hypotheses, not product rates. | **Not started** beyond the scoped OCR/unit tests. | M6/M7 after feature development |
| AI-08 / 7.2, 8.11 | ASR candidates Whisper Tiny/Base and sherpa-onnx SenseVoice/Paraformer; Qwen3-ASR/Fun-ASR Nano research only. Evaluate Taiwanese speech, mixed-language, names, noise and time alignment before selecting. | **Not started** | M7 |
| AI-09 / 13.3 | Optional BYOK route only after confirming selected content, destination, quote/cost/limits and sensitive-zone exclusion; secrets separately vaulted, no original-save dependence. | **Not started** | M8/Later; **Decision required** for Internet, vendors and data transfer. |

## Privacy, security and release governance

| ID | Requirement | Status | Milestone / decision |
| --- | --- | --- | --- |
| SEC-01 / 13.1 | Minimize permissions: app remains usable after refusal/revocation. One-shot shared URI/Photo Picker/SAF first; no blanket storage/photos access or predeclared mic/calendar/notification/screen permissions. No covert mic/screens, root, hidden API or accessibility workaround. Android caps concurrent or reused capture credentials. | **Partial** across roadmap: baseline picker/share and restricted manifest implemented; future permission paths absent. | M2.1/M3/M7/M8; **Decision required** for added privileges. |
| SEC-02 / 13.1 | Keep direct Internet off today; optional model downloads, BYOK, OAuth/MCP and sync need separate approved scope, disclosure and offline fallback. Explicit session consent for capture, mic foreground rules when recording, visible state; no alarm/overlay without platform eligibility and owner approval. | **Partial**: no direct Internet request/current scopes verified on M2 APK; no future flow tested. | M3/M6–M9; **Decision required:** INTERNET and remote data. |
| SEC-03 / 13.2 | Threat-model spoofed share/provider, untrusted URI/mime, tampered archive/model/DB, sensitive logs/recovery and source-driven instructions; limits for huge/bad images/PDFs/archives, OOM, account retries or request floods; immutable evidence, minimum privileges and appendable confirmation/revocation records. | **Partial**: staged asset integrity, validated ZIP paths/hashes, local sandbox, OCR work isolation and scoped recovery tests. Full threat model and future abuse gates remain. | M2.1/M3/M5–M9 |
| SEC-04 / 13.3–13.4 | Local-by-default, no developer telemetry by default; opt-in and redacted diagnostic exports only; prevent sensitive data in logs, widgets, caches, notifications, MCP or analytics. Clarify ML Kit diagnostics separately from OCR data; do not file blanket Play assertions while SDK collection remains unresolved. | **Partial**: app has no app-operated analytics, private local storage and documenting SDK uncertainty; no complete device/delegation audit, zones or exportable diagnostic controls. | M2.1/M5/M6/M8 |
| SEC-05 / 13.5 | Security disclosure contact, dependency/secret/license scanning, SBOM/NOTICE and model version/hash provenance; review exported components, URI permissions, ABI native alignment, logs and known test/offline gaps. | **Partial**: existing package/permission/alignment CI and privacy contact; formal security process and supply-chain automation remain. | M2.1/M3/M6 and every release |
| SEC-06 / 6.2, 6.4, 8.14 | Secure retention/deletion, encrypted backup/sync, user-held recovery key, lost device revocation, explicit conflict and provenance; never imply local delete erases third-party exports or shared assets. | **Partial**: undoable Trash/permanent local deletion and export responsibility documented, M3 adds encrypted portable backups; device pairing and sync are not started. | M3/M9; **Decision required** for encryption/recovery providers. |
| REL-01 / 5.2, 18.1–18.3 | Pinned JDK/SDK/Kotlin/AGP/KSP/SQLite, tests/lint, Room schema/migrations, 16 KB/artifact validation, secure ephemeral signing from secrets, stable package/version, dev/test/prod isolation. Future matrices, instrumentation, visual comparison, schema/API/asset checks, security scans only when scoped. | **Partial**: Android CI, pinned metadata, versioned Room and M2 signing verified; M2.1 adds signed bundle, no broad device/cross-platform matrix. | M1–M2.1; milestone-end maintenance |
| REL-02 / 18.4 | Play release bundle + sideload APK, all supported ABIs, matching signer, pin certificate; privacy policy and user-facing access, Data safety/ML Kit accounting, platform review, `en-US`/`zh-TW` listing, approvals and beta requirements. | **Partial**: [Play documents and checklist](play/release-checklist.md); publishing/account configuration, reference Play certificates and user-facing listing verification remain. | M2.1; **Decision required:** Console key choice, privacy URL, device/testing/SDK review and submission. |
| REL-03 / 18.4–18.5 | Milestone change summary, migration/backup/recovery and rollback limitations; tested-device evidence, permissions diff, relevant model/asset/license notices/privacy and release gate. Never assume an older APK can open migrated data or accept a differently signed update. | **Partial**: schema history/tests and backup notes; device evidence, operational rollout/rollback and app-store gates remain. | Every milestone; release gate M2.1 onward |
| REL-04 / 18, 23 | Record source versions, implementation/test/permission/license/rollback evidence for each ticket; milestone end updates with known failures and decisions; no claimed support for untested apps/OEMs/AI outcomes. | **Partial**: version catalog, SPEC and this roadmap exist; expand other evidence records only as required. | Every milestone |
| REL-05 / 17 | Core capture, records, recording/OCR, retrieval, action review, delete, export/restore and security fixes remain accessible; investigate advanced Pro separately, subscriptions only for justified recurring service costs. Record licensing/model terms and legal/privacy/children implications per market. | **Not started** as billing or market rollout. No monetization promised. | Later; **Decision required:** payment model, price, taxes, support and launch territories. |
| PLATFORM-01 / 5, 15.4 | Shared data/domain contracts with platform ports; Android now, desktop local companion then pairing/sync, iOS share extension with platform-specific constraints, Web only authorized viewer/explicit remote service. | **Partial**: Android/`:shared` only; desktop/iOS/Web not started. | M9 desktop; Later iOS/Web, subject to retention/security/resourcing. |
| LOCALE-01 / 16 | Separately preserve UI locale, input script/source, output locale, calendar/timezone/numbers; system/script font fallback, Taiwan Traditional Chinese date/address/speech support; manual translations and separate keyword and semantic cross-language ranking. Additional languages after representative benchmarks and policy review. | **Partial**: English/Taiwan Traditional Chinese strings and literal CJK search. No broad locale parser, Taiwan Minguo/Gregorian date handling, locale-prompts or speech coverage claims. | M3–M7; more languages Later. |

### Explicit owner decisions

- **DEC-01:** Before any release, choose the Play App Signing route. Ensure
  Google Play's delivered APK uses the desired existing identity, including
  Android 17+ behavior; uploading an AAB signed with the right key alone is
  insufficient. Verify from Play before broad rollout and never print the
  private key. Actual submission stays with the owner.
- **DEC-02:** Retain the current no-INTERNET product unless the owner approves
  the smallest opt-in network scope, its destinations, disclosures, secrets
  and no-network fallback. This includes model downloads, BYOK, connector
  traffic, remote MCP, cloud diagnostics and sync.
- **DEC-03:** Approve each sensitive permission, service scope, server route,
  third-party verification or security assessment separately. Examples are
  notification previews, restricted Gmail scopes, Microsoft tenant/admin
  consent, and paid or identity-required service onboarding. Public launch
  also requires privacy contact, verified Data safety facts and opted-in
  platform verification as applicable.
- **DEC-04:** Approve separately the chosen model redistribution licenses,
  install sizes and measured hardware tiers; what raw/content metrics may
  leave a device; and whether a voluntary ASR IME, Glass mode, adaptive
  referrals or any external AI selection is enabled.
- **DEC-05:** Approve business model, payments and any identity/financial
  processing; no checkout or paid dependency is implied. Do not gate the
  user's existing data export/deletion on payment.
- **DEC-06:** Decide optional encryption key recovery/hosting, platform
  expansion priorities, production geography and release version changes
  when evidence supports them. No silent downgrade or data migration rollback.

## Testing and milestone-end maintenance

Implement an approved milestone first; then run only the necessary tests
for the work that actually changed. The V4.0 families below are planning
references, **not a command to run the entire stress matrix on each
milestone or for this documentation change**. Regression failures, permission
expansion, migration, irreversible writes, or release exposure can warrant a
targeted extra check proportional to their risk. Record what was run,
scope/fixtures, result and omissions. Keep compile/unit/instrumentation,
emulator and physical-device evidence separate.

| Test ID | V4.0 acceptance family | Status and intended milestone |
| --- | --- | --- |
| G01 | Launch/UI, navigation/resource and cold-start budgets | **Partial**: normal CI only; M4 device data and release-relevant checks. |
| G02 | Large data/index lifecycle, concurrency, delete/rebuild/migration | **Partial**: targeted search/migration coverage; M3 scoped load checks. |
| G03 | Local AI accuracy, refusal, timing, cancellation and thermal/memory | **Not started**; M6. |
| G04 | Recording/ASR, timestamps, interruption, mixed language/word error | **Not started**; M7. |
| G05 | OCR, image/PDF sizes, corrupt input and fidelity | **Partial**: M2/M2.1 focused storage, retry and truncation; device/large portfolio checks pending. |
| G06 | Android min API/new APIs, OEM/RAM/ABI, GMS, windowing and 16 KB runtime | **Partial**: build/ABI alignment not device certification; M2.1/M4 targeted smoke and later release validation. |
| G07 | Permissions and lifecycle, denial, revocation, rotation, kills and relaunch | **Partial**: core safeguards, but process/device and optional-permission checks pending; M2.1/M3/M7/M8. |
| G08 | Battery/thermal/peak memory and normal idle baselines | **Not started**; M4/M6/M7 only where effects or engines justify. |
| G09 | Integrity, privacy/log exposure, untrusted imports/instructions, source validation | **Partial**: archive cases and least privilege; M3/M6/M8 relevant scoped checks. |
| G10 | Fault/restore, corrupt backup, disk, migration, multi-device round trip | **Partial**: targeted v1 import, Room migration and content/backup round trip; M3/M9 for load, physical cross-device and conflict cases. |
| G11 | License/version/terms, purchase/restore/refund/offline behavior | **Not started** as billing checks; M6 license verification and Later for payments. |
| G12 | Real-user workflows and durability/retention | **Not started**; M2.1 or later scoped beta with consent before broad release. |
| G13 | Connector auth/expiry/cross-account/retention and official approval | **Not started**; M8. |
| G14 | MCP pairing/security, revocation, scopes, private exclusion | **Not started**; M8/M9. |
| G15 | Design/accessibility/themes/motion/glass/jank across windows and font scale | **Partial**: adaptive code; runtime unverified; M2.1/M4. |
| G16 | Desktop/iOS/Web platform sharing, sync and recovery | **Not started**; M9/Later. |
| G17 | Model supply chain, interrupted installation, artifact identity and rollback | **Not started**; M6. |
| G18 | Expiry/date/concurrency conflicts and original source fidelity | **Not started**; M5/M9. |

For M2.1 specifically, add unit tests only for the OCR limit/partial
behavior, automatic retry/interruption rules and Room migration. Retain
existing short regression tests. Phone and tablet smoke: one each if a
supported device or emulator is available; otherwise state **not
device-tested**. A scoped smoke is not evidence for all foldables, ChromeOS,
Android 8.0+ devices, 200% text, no-GMS or Play routing.

**Stop release on a critical gate failure:** no successful commit may lose
its original; no unauthorized off-device transfers, unconfirmed high-risk
actions or serious permission bypass; no serious backup/encryption
corruption; the default offline capture → read → search → export → restore
path must work. Confirm licensing before shipping a connector/model. Performance
and feature score averages never offset a P0. Treat the V4.0 example timing,
load and retention targets as later measured objectives, not product claims.

**At every milestone end:** update this roadmap even if the delivery is
partial. Record its actual commit(s), CI/artifacts, affected requirement IDs,
remaining work, exact available device or emulator results, known omissions,
permission/data and archive/schema changes, user-visible behavior, applicable
licenses, rollback/recovery compatibility, release blockers and owner
decisions. Revalidate provider/policy facts only as needed for the milestone;
do not start the next milestone merely because documentation was updated.

### V4.0 decision trace (R01–R20)

These IDs record the V4.0 constraints, not additional feature promises. A
historical product/security decision is separate from implementation status.

| ID | Constraint / cross-reference | Status | Milestone |
| --- | --- | --- | --- |
| R01 | Kotlin/CMP Android-first, independently pinned min/target/compile SDKs (BASE-01). | **Done** for Android foundation | M1 |
| R02 | Require 16 KB build compatibility; do not infer runtime compliance from a deadline (M21-C2/G06). | **Partial** | M2.1/M4 |
| R03 | Use a single Room stack and validate migrations; investigate desktop/iOS compatibility independently (REL-01). | **Partial**: Android Room 3 chosen; cross-platform comparison not claimed. | M1–M2.1/M9/Later |
| R04 | Keep official Pixel feature availability distinct from third-party observations; verify OEM scope before marketing (06/G06). | **Partial** as evidence rule; no OEM support claim verified. | M3 |
| R05 | Open Essential is a comparison baseline, not a tested drop-in app/engine/license substitute (06/AI-05). | **Not started** as independent device baseline. | M3/M6 |
| R06 | Audit LFM Open License against proposed use/business rather than assuming Apache or unrestricted use (AI-05). | **Not started** for any release checkpoint. | M6 |
| R07 | Liquid d1's typed extraction/uncertainty path is not a general chat model; measure supported Android runtime, not server speed extrapolation (AI-03). | **Not started** | M6 |
| R08 | Measure model bias/faithfulness on correct variant, task and language; avoid extrapolating published small studies (AI-07). | **Not started** | M6 |
| R09 | Preserve originals; separate extracted outputs and correction versions; value faithful organizing, not removal of safety (05/AI-04). | **Partial** | M2/M5–M7 |
| R10 | Benchmark Granite 97M R2 vs 107M for Traditional Chinese retrieval before selecting (AI-05/07). | **Not started** | M6 |
| R11 | Gate Gemini Nano/AICore features on actual runtime capability, quota and supported feature API (AI-05). | **Not started** | M6 |
| R12 | Gmail restricted scope and any applicable server security assessment cannot be skipped (I03). | **Not started** as OAuth work. | M8 |
| R13 | Do not use restricted Android SMS/call-log permissions or workaround listener access (I05/I06). | **Done** for absence of these privileges in current Android manifest; future listener not started. | M2.1/M8 |
| R14 | Localhost is local; read-only constrained MCP first and no remote exposure until identity/encryption/revoke design (MCP-01–03). | **Not started** for MCP; no implemented server to expose. | M8/M9 |
| R15 | Use format/visual references only; no MicroG native blob or GPL implementation reuse as product code (12.1/12.5). | **Done** for non-adoption in current checkout; Glass not started. | M2.1/M4 |
| R16 | Original Material and optional Minimal Glass with common tokens and reduced-motion fallback (12.2). | **Partial** | M4 |
| R17 | Bundled OCR first; approval for optional future downloads; test without GMS and offline on a device (AI-01). | **Partial** | M2/M2.1/M3 |
| R18 | Short foreground save, cancellable staged work, no always-on mic or claim of precise WorkManager timing (04/10). | **Partial** | M2.1/M6–M9 |
| R19 | Document data/UI contracts, threat model, evidence, cost and release limits iteratively (SEC-03/REL-04). | **Partial** | Every milestone |
| R20 | Preserve product IDs, N proposals and G01–G18 evidence; benchmark after development instead of inflating priorities. | **Done** for roadmap tracking, not future feature/test execution. | Every milestone |

### M2.3 design pass (before M3)

| ID | Requirement | Status | Evidence |
| --- | --- | --- | --- |
| UI-M23-01 | Brand light/dark palettes, optional dynamic color, permanent bundled Noto Serif | done | `EnfoldTheme.kt`, existing `EnfoldTypography.kt`, Appearance in Settings |
| UI-M23-02 | Responsive card wall, real capture filters, separate destination state | done | `EnfoldScreen.kt`, `EnfoldWall.kt` |
| UI-M23-03 | Local image, first PDF page, URL host, and original or OCR text previews | done | `EnfoldMediaPreview.kt`, `EnfoldWall.kt` |
| UI-M23-04 | Floating Add, capture sheet, media-first details, copy/correct OCR, autosave title, note, and OCR correction, transient feedback | done | `EnfoldScreen.kt`, `CaptureModel.kt` |
| UI-M23-05 | Visual review in light/dark at phone and tablet widths, with representative originals | done | [API 35 screenshot workflow](https://github.com/Chancecmh1019/Enfold/actions/runs/52903427764/attempts/2), [19 inspected PNGs and device metadata](https://github.com/Chancecmh1019/Enfold/actions/runs/52903427764/artifacts/18305181403) |

The mock's illustrated sample captures are not app assets. Native bars,
natural-aspect document previews, and responsive overflow take precedence
over the fixed mock canvas. The timeline, manual collections, and other
M3 features are not part of this pass.

The [signed release CI](https://github.com/Chancecmh1019/Enfold/actions/runs/52903370154)
and the screenshot rerun both passed at `603943d1367a866ec84045966b566eb4d5ba3846`.
The first pass exposed an undersized PDF thumbnail and a mislabeled
large-font wall screenshot; both were corrected. A subsequent runner was
blocked by a Pixel Launcher ANR dialog, and the same-commit rerun passed.
The visual matrix covers light/dark, 411/720/731/1280 dp, Traditional
Chinese, and 200% font scale including a scrolled OCR and note view.

The app keeps native system insets, touch target sizes, and a native sheet
handle; cards pack in runtime order and carry actual stored content instead
of design sample artwork. Detail previews preserve the original aspect ratio
and keep existing controls, including recognition, original export, and PDF
navigation. A selected card is tinted, and narrow or large-text views scroll
instead of forcing all content into the mock canvas. The screenshot run uses
imported fixture OCR text, not newly recognized text. Physical devices,
standard-speed motion, and scrolling performance were not measured.

## M3 scoped delivery and deferred items

| ID | Work item | Status and evidence |
| --- | --- | --- |
| M3-01 | Manual collections with references, not copies | Implemented: `Records`, `CaptureStore`, `EnfoldScreen`, `EnfoldLibrary`. |
| M3-02 | Local-date Timeline | Implemented in `EnfoldScreen`; archive timestamps are unchanged. |
| M3-03 | Camera, outbound share and launcher shortcuts | Implemented: `CapturePlatform`, manifest providers, shortcut XML and `MainActivity`; external device-app behavior needs physical validation. |
| M3-04 | Optional encrypted backups and legacy compatibility | Implemented: `EncryptedBackup`, ZIP v3 and Room v4; existing plain backups still supported. |
| M3-05 | Skippable first run and adaptive UI polish | Implemented: `EnfoldIntro`, vector navigation/actions, full-width unselected grid. |
| M3.1-01 | Content-free home widget and confirmed HTTP(S) VIEW intake | Implemented in Android entry points. No background content or network fetch; does not advertise a browser role. |
| M3.1-02 | Selective export and preview-before-restore | Implemented in `CaptureStore`, `CaptureModel` and the library UI. Keeps plain and encrypted backups and accepts older formats. |
| M3.1-03 | Local storage breakdown | Implemented in Settings, read-only. Originals, database/index and app temporary files are reported separately. |
| M3-R01 | Library/capture items outside the approved scope | Not started: approved screen capture, supported OEM gestures and additional device entry points. |
| M3-R02 | Portable library refinements outside the approved scope | Not started: original-only/Markdown/CSV exports and large-volume cross-device checks. |
| M3-R03 | Other remaining library and recovery work | Partial: detailed job queue, richer provenance/sensitivity controls, search ranking, broader edge-state and physical-device coverage. Word-level and mixed-language semantic retrieval are later work, not M3 features. |

### M4a scoped rebuild

| ID | Requirement | Status |
| --- | --- | --- |
| M4a-01 | Editorial Inbox with a collapsing date and headline, latest capture, connected recent group, and staggered older captures | Implemented; visual verification is tracked in the emulator workflow. |
| M4a-02 | Content-tonal Detail, original preview, and connected primary and secondary actions | Implemented; visual verification is tracked in the emulator workflow. |
| M4a-03 | Search owns filters and timeline options; selection uses long-press or overflow. Primary destinations are Inbox, Collections, and Settings; Trash remains inside Settings. | Implemented. |
| M4a-04 | Shared Home-to-Detail bounds and gesture-progress back on single-pane Inbox. Tablet uses a persistent library pane; separating folds keep content clear of the hinge. | Implemented; real foldable and predictive gesture verification remain open. |
| M4a-05 | Expanded capture sheet with a reachable import entry at larger font scales | Implemented; the emulator workflow opens the system picker from the import control. |

M4a does not restyle Collections, Settings, Trash, or Intro, change storage,
backup formats, or schemas, or advance other M4 milestones. The Android
app retains its bundled Noto Serif type and the permanent no-emoji rule.

## Review branch evidence

| Phase | Commit | Run |
|---|---|---|
| Baseline packaging | 254b5a4 | [CI](https://github.com/Chancecmh1019/Enfold/actions/runs/52939143632) |
| A | 96a1d9c, 9a2b063 | [CI](https://github.com/Chancecmh1019/Enfold/actions/runs/52940739453) |
| B | 3211652 | [CI](https://github.com/Chancecmh1019/Enfold/actions/runs/52940944198) |
| C and D | f18cc61, 4dc7545, eea0173 | [Combined migration fix and CI](https://github.com/Chancecmh1019/Enfold/actions/runs/52942172385). Earlier test setup assumed all entities have indices. |
| E | 6b07d4c | [CI](https://github.com/Chancecmh1019/Enfold/actions/runs/52942434104) |
| F | f1a2865 | [CI](https://github.com/Chancecmh1019/Enfold/actions/runs/52942829264) |
| G | 6cee097, 5105f2e | [Tables](https://github.com/Chancecmh1019/Enfold/actions/runs/52943247336), [history](https://github.com/Chancecmh1019/Enfold/actions/runs/52943565929) |

Debug APK size grew from 71,083,079 to 77,117,681 bytes in A. The compressed
bold entry accounts for 6,048,437 bytes. E was 118,156,775 bytes including
ASR runtimes. No release-size inference. Pinned versions and license references
are in NOTICE. H documents status, no additional data migration.

### Cross-device capture entry (06 / R04 / M3-R01)

The Android launcher now publishes a **Quick capture** shortcut that opens the
existing capture chooser without requesting a permission or starting hardware.
This is an explicit local entry point, not verified vendor-key integration.
Screenshots taken by Android can be shared to Enfold as images; the existing
intake retains the original and queues offline OCR. Voice capture is explicit.
A combined image, transcript and recording record, consent-driven screen
capture, and real-device Pixel/Nothing trigger verification remain open.

Focus digest and the home review summary use the same private-zone filter,
even when a legacy record is missing the exclusion flag. The review list
also omits private captures. This does not change the original records or
implement background scheduling.

### Compound local capture (06 / 09)

Images and PDFs can now carry one original recording, without creating a
second inbox row. The original media, OCR, editable note and optional audio
remain independent. Audio uses existing local playback and eligible speech
recognition; sharing the original keeps its existing behavior. This adds
a nullable Room column (migration 6 to 7) and archive schema 6. Android
still reads archives 1 to 5; older Enfold versions cannot read schema 6
archives, and the desktop schema-4 reader is unchanged. Device capture
gestures, physical recording tests and multi-attachment editing remain open.

### Local-first follow-up after `a18e765`

The original requirement tables above are a baseline, not the current release
score. Use [CHECKLIST.md](CHECKLIST.md) and the gates below for current status.

| IDs | Status | Evidence and open work |
| --- | --- | --- |
| AI-03, AI-05, AI-06, G03, G17 | Partial | `LocalSummary`, JNI, and `local_ai` implement one approved Qwen text summary model without user-supplied files. The pinned asset hash matched inside the generated install-time pack; an ARM64 native build passed ELF alignment and the same JNI bridge processed a Taiwanese Chinese sample on the Linux host. That is not Android inference, comparative model quality, or Play delivery. Current model cache size and explicit cleanup cover only generated model files. Multi-model updates and rollback, latency/quality across devices, and a signed installation test are still open. |
| 9.1, 9.2, 9.5, M05, M07, M10 | Partial | Settings overview, separate Trash/policy, first-run permissions and restore, quick-note blur, and incoming page motion are implemented; see `EnfoldScreen` and `EnfoldIntro`. JVM tab-direction regression tests pass. No revised device screenshot, gesture, or motion recording is claimed. |
| 06, M3-R01, R04 | Partial | A launcher shortcut and system share remain the supported local entry points. Test OEM trigger assignment on real devices. Screen capture remains a separate opt-in platform and permission decision. |
| I03–I12, AI-09, MCP-03, SEC-02, SEC-06 | Blocked for remote scope | No authorization to add Internet permission, accounts, a relay, or hosted data transfer. Existing on-device functionality and manual handoffs stay available. |
| REL-02, REL-05, G06, G15 | Partial or blocked | Play model delivery eligibility, policy, existing signer, 16 KiB device runtime and accessibility remain release gates. Paid features and public rollout are not part of the local implementation. |

The capture detail now ends at its note editor. Suggested actions and
automatic extraction no longer appear below the note. Existing saved
records are not changed; action review remains separate. On-device summary
is explicitly requested from the overflow menu on supported configurations.

## Offline implementation and integration review

The [per-ID audit](roadmap-codex/audit/CHECKLIST.md) reconciles 197 unique
historical and current requirement IDs, including every row of the 158-row
current [product checklist](CHECKLIST.md). It distinguishes partial work,
external gates and retired requirements. It does not supersede the checklist
or measure a percent complete. The lane reports and tests establish bounded
evidence, not that users can reach a new capability in the app.

| PR | Available groundwork | Product acceptance still open |
| --- | --- | --- |
| [#9](https://github.com/Chancecmh1019/Enfold/pull/9) | Source-linked table drafts, review and CSV conversion | Connect the review panel and storage/export entry point. Reject stale source revisions. |
| [#10](https://github.com/Chancecmh1019/Enfold/pull/10) | Scoped lexical evidence ranking and comparison fixture | Connect Android search and verify exact sources, invalidation and exclusions. |
| [#11](https://github.com/Chancecmh1019/Enfold/pull/11) | Typed automation previews and bounded replay history | Connect explicit review, a live recheck and atomic receipts. No unattended actions. |
| [#12](https://github.com/Chancecmh1019/Enfold/pull/12) | AOSP review and draft restart tooling | Exercise device-specific capture, accessibility, IME, rotation and physical latency. |
| [#13](https://github.com/Chancecmh1019/Enfold/pull/13) | Large restore fixture and a duplicate classifier | Integrate collision types into restore preview; verify real interrupted restore. |
| [#14](https://github.com/Chancecmh1019/Enfold/pull/14) | Pure per-source eligibility policy | Wire the policy into every live processing and retrieval route and verify revocation. |
| [#15](https://github.com/Chancecmh1019/Enfold/pull/15) | Retry and checkpoint state rules | Add durable checkpoints and enforce stale-work rejection in real workers. |
| [#16](https://github.com/Chancecmh1019/Enfold/pull/16) | Requirements ledger and provider retention review | Close entries only with exact runtime and acceptance evidence. |
| [#17](https://github.com/Chancecmh1019/Enfold/pull/17) | Debug dependency and packaged-notice inventory | Recheck the exact signed release distribution and Play disclosures. |
| [#18](https://github.com/Chancecmh1019/Enfold/pull/18) | Bounded offline desktop excerpt projection and standalone grant CLI | Integrate per-operation approval and revocation in the desktop entry point. Do not broaden old search-only grants. |
| [#19](https://github.com/Chancecmh1019/Enfold/pull/19) | Time-linked speech segments and review rules | Connect transcription and durable revision storage, then verify real Taiwanese Mandarin audio. |

Integrate recovery and eligibility first, followed by checkpoint durability
and timed speech. Offline retrieval, reviewed tables and automation depend
on those source and consent boundaries. Maintain the no-network constraint.
Model selection, Play model-pack delivery, Play submission, OEM triggers,
third-party accounts, sync, billing and additional platforms remain separate
acceptance or owner decisions.


The restore rollback change from [PR #7](https://github.com/Chancecmh1019/Enfold/pull/7)
was forward-ported without bringing back the retired comparison interface.
The regression interrupts restore after collection membership has been written,
checks that only this restore's newly published unreferenced assets are
removed, and retries using a fresh preview. This is not a device power-loss test.

The retired daily-focus and supplemental recording entry points and their
localized labels are absent. Existing voice attachments and OCR revision
history remain readable; this does not delete any saved content.
The Processing page no longer previews pending-action titles. Manual review
remains available from the Inbox and from the capture itself.

## Live offline workflow integration

These entry points replace isolated prototypes with reachable flows. Their
verification scopes are independent; a host test or a debug emulator does
not certify a release or a physical device.

| Lane | Entry point and behavior | Remaining verification or scope |
| --- | --- | --- |
| Restore preview | Settings, Backup, Import backup. Existing IDs are classified as matching records, different originals, different capture data or not compared. Import rechecks IDs and never overwrites. | Power-loss and physical-device validation. Counts do not compare history or memberships. |
| Memory consent | Settings, Memory and personalization. Pinned-source switches start off. The organizer rechecks current source permissions and never sends disallowed references into its prompt. | Direct single-item processing and manual capture review keep their own controls. No generalized provider, widget or account grant is introduced. |
| Checkpoints | Existing OCR queue, including automatic jobs. Interrupted PDFs can resume after a durable page checkpoint; retries guard the current attempt. Organizer results require the same live source and job. | No physical process-kill or resource-budget claim; images do not have intermediate page checkpoints. |
| Source search | Inbox, Search, Source text only. A result links to the exact stored lane, revision digest, excerpt and UTF-16 range. | It is lexical, not semantic. Ordinary metadata search remains separate. |
| Reviewed tables | Capture detail, Reviewed table. Select a source and template, inspect source quotes, review fields, save, then export CSV or Markdown. | Reviewed tables are device-local and not in backups; no page/span inference is fabricated. |
| Local rules | Settings, Review collection rules. Review a proposed collection addition for a selected saved or expired item. Preview-only is non-mutating; Confirm or Decline records one transaction-backed decision. | No unattended execution or external actions. |
| Timed transcripts | Open saved audio, Transcribe offline. Original Vosk text and timing stay distinct from saved corrections, and tapping a timed excerpt seeks within the original. | Requires an installed model; real Taiwanese speech quality and device playback remain separate. |
| Scoped desktop | Grant individual local stdio search/list/excerpt operations, with expiry, per-item opt-in and immediate revocation. Legacy search grants remain search-only. | Offline snapshot only; copied excerpts cannot be recalled from external clients. |
| AOSP lab and supply | The dedicated device workflow checks the exact APK on a disposable AOSP instance; development CI generates an APK-linked dependency/notice inventory. | No Play Store submission or release-licensing determination. |
