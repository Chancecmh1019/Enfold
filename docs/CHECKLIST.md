# Enfold · 4e6840a

| ID | 狀態 | 範圍 |
|---|---|---|
| M2.1 | 部分 | Draft/OCR fixes, phones/tablets/foldables/ChromeOS layout, release AAB+APK and Play prepar |
| M3 | 部分 | The scoped M3 delivery implements manual collections, grouped Timeline, system camera, out |
| M4 | 待辦 | Own design tokens, adaptive/navigation polish, accessibility, low-end and reduced-motion f |
| M5 | 待辦 | Deterministic action drafts and user confirmation, evidence-linked Memory, expiry/conflict |
| M6 | 待辦 | Optional local AI, structured parser/engine interfaces, model package checks, explainable  |
| M7 | 待辦 | User-started voice capture, offline ASR, editable timestamped transcript and personal lexi |
| M8 | 待辦 | Opt-in officially authorized integrations and constrained read-only MCP; independent conse |
| M9 | 待辦 | Allowlisted automation, source-linked tables, desktop companion and staged encrypted sync/ |
| Later | 待辦 | Conditional iOS/Web, more languages, and paid advanced features after device, retention, p |
| BASE-04 | 部分 | Implemented in `DraftStore`, `BoundedOcrText`, Room schema v3 and tests, width-based list/ |
| BASE-05 | 部分 | M2 signed APK passed local archive/certificate checks and CI. M2.1 adds same-key signed AP |
| M21-A1 | 部分 | `DraftStore` debounce and background flush with ordered writes; actual process death/recre |
| M21-A2 | 部分 | `BoundedOcrText` and persisted partial outcome retain bounded PDF text; scoped unit test a |
| M21-A3 | 部分 | `Records`/schema 3 and OCR job logic persist interrupted attempt count, reset manual retri |
| M21-A4 | 部分 | Inbox action queues never-processed images and PDFs only; device click-through unverified. |
| M21-B1 | 部分 | `EnfoldScreen` uses width classes, adjacent list/detail where appropriate, and state for s |
| M21-B2 | 部分 | Safe drawing and IME padding in panes and dialogs; device input visibility pending. |
| M21-B3 | 部分 | Scrollable landscape/large-font controls; 200% font-scale reachability must be exercised. |
| M21-B4 | 部分 | No manifest orientation/resize lock or required hardware; basic pointer/focus/keyboard han |
| M21-B5 | 部分 | Adaptive launcher resources for API 26+, plus the API 33+ monochrome layer; launcher verif |
| M21-C1 | 部分 | Main/manual CI signs both release outputs with the current key and verifies matching certi |
| M21-C2 | 部分 | Keep all existing ABIs; `check-apk.sh` and `check-aab.sh` verify package policy, in additi |
| M21-C4 | 部分 | Privacy, Data safety, dual-language listing, and checklist exist; `PreparePrivacyAsset` an |
| 01 | 部分 | Portable database and complete export, 93 (Core/P1) |
| 02 | 待辦 | Trusted Action Center, 92 (P1) |
| 03 | 部分 | Provenance and user-controlled memory, 91 (P1) |
| 04 | 部分 | Durable work queue and recovery, 90 (Core) |
| 05 | 部分 | Faithful capture of sensitive content, 90 (Core) |
| 06 | 部分 | Cross-brand capture, 88 (Core) |
| 07 | 部分 | User-authorized integrations, 81 (P2) |
| 08 | 待辦 | Constrained read-only MCP, 81 (P2/experimental) |
| 09 | 待辦 | Taiwan Traditional Chinese offline speech and lexicon, 80 (P2) |
| 10 | 待辦 | User-defined conditional automation, 75 (P3) |
| 11 | 待辦 | Source-linked smart tables, 75 (P3) |
| 12 | 部分 | Cross-device continuity / E2EE sync, 75 (P3) |
| N1 | 待辦 | Expiry and stale-content notices (03/02) |
| N2 | 待辦 | Conflicting sources (02/03) |
| N3 | 待辦 | Manual inclusion/exclusion rules (03/05) |
| N5 | 待辦 | Privacy Zones (07/08) |
| N6 | 待辦 | Device load estimates and model advice (04/AI) |
| N7 | 待辦 | Capture templates (02/11) |
| N8 | 待辦 | Inbox focus mode and digest scheduling (04/10) |
| M22-NAV | 部分 | Use the live window, not a device-model guess or scaled layout. Below 600 dp: bottom navig |
| M22-FONT | 部分 | All app-drawn text uses the central bundled Noto Serif typography, including controls, fie |
| 9.1 | 部分 | Inbox, Trash and Settings use the M22-NAV window-size rule; Library/Actions and predictive |
| 9.2 | 部分 | M3 adds a skippable introduction without permissions. Optional model/device guidance remai |
| 9.3 | 部分 | Material components and inbox/search/capture entry. User greetings, richer recent/draft su |
| 9.4 | 部分 | Dark/dynamic theme exists; accessible contrast, low-resource mode and selectable solid fal |
| 9.5 | 部分 | Dialog for text/images/files and system pickers; original-save feedback. Voice/approved sc |
| 9.6 | 部分 | Original file/text, images and paged PDFs, title/note edits, OCR/correction, Trash/delete. |
| 9.7 | 部分 | CJK keyword and one-character fallback, OCR/text fields, no-result state. Filter chips, ex |
| 9.8 | 待辦 | Review/accept/reject drafts with source, conflict, destination and any real undo. |
| 9.9 | 待辦 | Large recording state/meter/time/stop, editable transcript and optional wide split review. |
| 9.10 | 待辦 | Explain local share, opt-in login, required system access, unavailable features, revocatio |
| 9.11 | 部分 | Bundled OCR and in-app privacy text implemented via the bundled policy asset; package veri |
| 9.12 | 部分 | Empty/search/loading/error and OCR status exist. Document recovery for disabled permission |
| 12.1 | 部分 | Independent, restrained Material-based interface, original assets and comparable interacti |
| 12.2 | 部分 | Material Expressive (default) and optional Minimal Glass; same functionality, layout and a |
| 12.3 | 部分 | Shared semantic color, typography, spacing, shape, spatial/effects motion and tonal elevat |
| 12.4 | 部分 | Motion catalog M01–M18 below. |
| 12.5 | 待辦 | Capability tiers: local refraction/blur on suitable API 33+; reduced/precomputed blur on 3 |
| 12.6 | 部分 | 200% font, TalkBack order, contrast/color blindness, mouse/keyboard, restart-safe edits, f |
| 12.7 | 待辦 | Navigation map, screen states across modes/sizes/font scales, reusable token/component gui |
| M01 | 待辦 | Capture control compresses and rebounds on press without moving the rest of UI. |
| M02 | 待辦 | Animate from capture into inbox only after successful durable commit. |
| M03 | 待辦 | Source-aligned shared element expands into detail and reverses on supported back transitio |
| M04 | 部分 | System predictive back when supported, normal back on older devices; no gesture intercepti |
| M05 | 待辦 | Settings section expands into detail while retaining its visual origin. |
| M06 | 待辦 | Elastic capture mode selector with a simple color switch when motion is reduced. |
| M07 | 待辦 | IME-safe capture sheet enters/exits with a lightweight spring. |
| M08 | 待辦 | Optional local palette accents in detail without highlighting private image color. |
| M09 | 待辦 | Accessible sticky title fades in on scroll without clipping at large font sizes. |
| M10 | 待辦 | Search entry transitions while keeping focus and keyboard state. |
| M11 | 待辦 | Confirmed-action chip and honest undo or external calendar review. |
| M12 | 待辦 | User-started recording control changes into waveform; optional haptic on stop, visible act |
| M13 | 待辦 | Localized theme transition, instant when motion is disabled. |
| M14 | 待辦 | Visible-item gallery fold only; stable keys and no off-screen animation work. |
| M15 | 部分 | Stable inline failure and retry with no shaking or flashing. |
| M16 | 待辦 | First item enters with restrained scale/fade while preserving focus. |
| M17 | 待辦 | Only deliberate user drag/drop animates grouping; automated suggestions cannot rearrange t |
| M18 | 待辦 | Global reduced-motion behavior follows system animation scale and completes immediately at |
| I01 | 部分 | Android Sharesheet, temporary URI grant, Photo Picker and SAF; relevant supported MIME typ |
| I02 | 待辦 | Explicit Calendar `ACTION_INSERT` draft first; optional system calendar permissions and th |
| I03 | 部分 | Gmail manual share/copy/screenshot is within generic Android intake. Official OAuth for pe |
| I04 | 部分 | Outlook/Microsoft 365 manual share before Microsoft identity/Graph delegated mail/calendar |
| I05 | 部分 | LINE, WhatsApp, Signal, Telegram, Discord and Instagram: manual share/copy only where avai |
| I06 | 部分 | SMS/RCS/Google Messages: user share where available; no SMS/call-log permissions or workar |
| I07 | 部分 | Drive, OneDrive, Dropbox, Box, WebDAV/Nextcloud: user-picked SAF ZIP path when provider of |
| I08 | 待辦 | Google Tasks, Microsoft To Do, Notion, Obsidian, Todoist: user-chosen handoff/standard exp |
| I09 | 部分 | User-directed maps/address intent, photos and documents, contacts picker, explicitly trigg |
| I10 | 部分 | GitHub, Slack, Teams and Discord server/team access: manual URLs/text initially; approved  |
| I11 | 待辦 | Per-provider retention matrix: scopes, data types, local copies/derivatives, duration, syn |
| I12 | 待辦 | Official system browser / Custom Tabs or supported credential path; OAuth Authorization Co |
| MCP-01 | 待辦 | Local read-only or companion IPC/stdio proof before authenticated, revocable QR/device pai |
| MCP-02 | 待辦 | Scope search/list/content, provenance spans, action and memory queries to authorized colle |
| MCP-03 | 待辦 | Preview selected contents and destination before any remote handoff; record time/destinati |
| DATA-01 | 部分 | Preserve immutable content and distinct capture IDs, hashed assets and source/date metadat |
| DATA-02 | 部分 | Versioned word/CJK indexing, filters/ranking, correct update/delete; later vector chunks a |
| DATA-03 | 部分 | Document an open, versioned archive and recovery; checksum/size/paths/staging/conflicts, o |
| AI-01 | 部分 | M2.1/M3/M7 |
| AI-02 | 待辦 | LocaleParser for dates/time zone/relative dates/calendars, money/currency, email/URL/phone |
| AI-03 | 部分 | M6 |
| AI-04 | 部分 | Keep original, extracted raw text, corrections, model outputs and refusal distinct; track  |
| AI-05 | 待辦 | Research roles and device tiers, not shipping defaults: Granite 350M/1B; Qwen3.5-0.8B/ReAl |
| AI-06 | 待辦 | Versioned model manifest (producer/license snapshot, ABI/runtime, RAM/space/context/tasks/ |
| AI-07 | 待辦 | Comparable model acceptance: T1 ordinary, T2 temporal/action, T3 Traditional Chinese/mixed |
| AI-08 | 待辦 | ASR candidates Whisper Tiny/Base and sherpa-onnx SenseVoice/Paraformer; Qwen3-ASR/Fun-ASR  |
| AI-09 | 待辦 | Optional BYOK route only after confirming selected content, destination, quote/cost/limits |
| SEC-01 | 部分 | Minimize permissions: app remains usable after refusal/revocation. One-shot shared URI/Pho |
| SEC-02 | 部分 | Keep direct Internet off today; optional model downloads, BYOK, OAuth/MCP and sync need se |
| SEC-03 | 部分 | Threat-model spoofed share/provider, untrusted URI/mime, tampered archive/model/DB, sensit |
| SEC-04 | 部分 | Local-by-default, no developer telemetry by default; opt-in and redacted diagnostic export |
| SEC-05 | 部分 | Security disclosure contact, dependency/secret/license scanning, SBOM/NOTICE and model ver |
| SEC-06 | 部分 | Secure retention/deletion, encrypted backup/sync, user-held recovery key, lost device revo |
| REL-01 | 部分 | Pinned JDK/SDK/Kotlin/AGP/KSP/SQLite, tests/lint, Room schema/migrations, 16 KB/artifact v |
| REL-02 | 部分 | Play release bundle + sideload APK, all supported ABIs, matching signer, pin certificate;  |
| REL-03 | 部分 | Milestone change summary, migration/backup/recovery and rollback limitations; tested-devic |
| REL-04 | 部分 | Record source versions, implementation/test/permission/license/rollback evidence for each  |
| REL-05 | 待辦 | Core capture, records, recording/OCR, retrieval, action review, delete, export/restore and |
| PLATFORM-01 | 部分 | Shared data/domain contracts with platform ports; Android now, desktop local companion the |
| LOCALE-01 | 部分 | Separately preserve UI locale, input script/source, output locale, calendar/timezone/numbe |
| G01 | 部分 | Launch/UI, navigation/resource and cold-start budgets |
| G02 | 部分 | Large data/index lifecycle, concurrency, delete/rebuild/migration |
| G03 | 待辦 | Local AI accuracy, refusal, timing, cancellation and thermal/memory |
| G04 | 待辦 | Recording/ASR, timestamps, interruption, mixed language/word error |
| G05 | 部分 | OCR, image/PDF sizes, corrupt input and fidelity |
| G06 | 部分 | Android min API/new APIs, OEM/RAM/ABI, GMS, windowing and 16 KB runtime |
| G07 | 部分 | Permissions and lifecycle, denial, revocation, rotation, kills and relaunch |
| G08 | 待辦 | Battery/thermal/peak memory and normal idle baselines |
| G09 | 部分 | Integrity, privacy/log exposure, untrusted imports/instructions, source validation |
| G10 | 部分 | Fault/restore, corrupt backup, disk, migration, multi-device round trip |
| G11 | 待辦 | License/version/terms, purchase/restore/refund/offline behavior |
| G12 | 待辦 | Real-user workflows and durability/retention |
| G13 | 待辦 | Connector auth/expiry/cross-account/retention and official approval |
| G14 | 待辦 | MCP pairing/security, revocation, scopes, private exclusion |
| G15 | 部分 | Design/accessibility/themes/motion/glass/jank across windows and font scale |
| G16 | 待辦 | Desktop/iOS/Web platform sharing, sync and recovery |
| G17 | 待辦 | Model supply chain, interrupted installation, artifact identity and rollback |
| G18 | 待辦 | Expiry/date/concurrency conflicts and original source fidelity |
| R02 | 部分 | Require 16 KB build compatibility; do not infer runtime compliance from a deadline (M21-C2 |
| R03 | 部分 | Use a single Room stack and validate migrations; investigate desktop/iOS compatibility ind |
| R04 | 部分 | Keep official Pixel feature availability distinct from third-party observations; verify OE |
| R05 | 待辦 | Open Essential is a comparison baseline, not a tested drop-in app/engine/license substitut |
| R06 | 待辦 | Audit LFM Open License against proposed use/business rather than assuming Apache or unrest |
| R07 | 待辦 | Liquid d1's typed extraction/uncertainty path is not a general chat model; measure support |
| R08 | 待辦 | Measure model bias/faithfulness on correct variant, task and language; avoid extrapolating |
| R09 | 部分 | Preserve originals; separate extracted outputs and correction versions; value faithful org |
| R10 | 待辦 | Benchmark Granite 97M R2 vs 107M for Traditional Chinese retrieval before selecting (AI-05 |
| R11 | 待辦 | Gate Gemini Nano/AICore features on actual runtime capability, quota and supported feature |
| R12 | 待辦 | Gmail restricted scope and any applicable server security assessment cannot be skipped (I0 |
| R14 | 待辦 | Localhost is local; read-only constrained MCP first and no remote exposure until identity/ |
| R16 | 部分 | Original Material and optional Minimal Glass with common tokens and reduced-motion fallbac |
| R17 | 部分 | Bundled OCR first; approval for optional future downloads; test without GMS and offline on |
| R18 | 部分 | Short foreground save, cancellable staged work, no always-on mic or claim of precise WorkM |
| R19 | 部分 | Document data/UI contracts, threat model, evidence, cost and release limits iteratively (S |
| M3-R01 | 待辦 | Library/capture items outside the approved scope |
| M3-R02 | 待辦 | Portable library refinements outside the approved scope |
| M3-R03 | 部分 | Other remaining library and recovery work |
