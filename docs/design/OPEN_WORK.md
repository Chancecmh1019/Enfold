# Open work at the editorial design review

This is a scope inventory, not a release checklist or approval to start other
milestones. The signed `main` branch does not ship the broader work in
[draft PR #1](https://github.com/Chancecmh1019/Enfold/pull/1). The
[integrity draft](https://github.com/Chancecmh1019/Enfold/pull/2) addresses
history, voice lifecycle and action correctness; its host checks are not
proof of equivalent behavior on physical devices. The roadmap's individual
requirements remain in [CHECKLIST.md](../CHECKLIST.md) and [BLOCKED.md](../BLOCKED.md).

| Area | Implemented or staged | Still open |
| --- | --- | --- |
| Design | Brand and optional dynamic color, serif type, adaptive panes; editorial Home and shared controls in design review. | Complete remaining screens, manual layout/motion/a11y review across devices, low-power checks; no frosted/refractive glass. |
| Data/recovery | Local capture, OCR, search, collections and ZIP; integrity draft separates histories and retains older ZIP imports. | Real large-library and outage tests, physical lifecycle/OEM validation, Android ZIP 5 support in the desktop reader, shared durable job orchestration. |
| Actions and memory | Rule-driven action drafts, review, expiry, exclusions and external intent handoff on the review branches. | Cross-zone and recurring events, authoritative external write result, stronger provenance, semantic retrieval and user-controlled memory policies. |
| AI | Offline OCR and deterministic extraction; candidate model file staging via Android's document picker and a supplied SHA-256. | Executable generation and embedding runtimes, license-checked model catalog, model compatibility/benchmarks (especially Taiwanese Traditional Chinese), install health and rollback. |
| Voice | Optional local recording/playback and Vosk adapter staged in review. | Real device recording/transcription, licensed zh-TW ASR package and quality checks, timestamped editing; IME is a separate decision. |
| Integrations/MCP | Manual shares and system handoffs; local scoped desktop proof. | Account connectors, complete revocation/retention, approved pairing/remote scopes; no hosted integrations today. |
| Automation/tables/desktop/sync | In-app digest, narrow source-linked CSV and local snapshot viewer in review. | Rule builder, editable source-linked tables, full desktop companion, encrypted sync, conflict resolution, recovery and revoked-device handling. |
| Release | Existing build/signing infrastructure and Play documents. | Play testing and distribution, physical API 26/large-screen/accessibility checks, then conditional iOS/web/new locales and paid work. |

## Model delivery recommendation

Bundle no generative weights by default and never require a model to capture,
retrieve, export or restore originals. Keep bundled OCR and the deterministic
path as offline defaults. Offer a single recommended optional model only after
licensing, RAM, storage, latency and accuracy checks. Do not choose one from
a benchmark conducted elsewhere and label it supported.

- For Play installs, evaluate [Play for On-device AI](https://developer.android.com/google/play/on-device-ai)
  on-demand AI packs in an internal test track. The user initiates installation
  from Settings; Google Play delivers the model. This is beta, not verified
  for Enfold or for an APK installed outside Play. Verify actual merged
  permissions before adoption.
- For sideloads and offline use, keep [Android's document picker](https://developer.android.com/training/data-storage/shared/documents-files).
  Import from a user-selected local file or available document provider. This
  is not an Enfold download and requires no Enfold Internet permission.
- A direct in-app download across distribution channels would require separate
  owner approval for an Internet-enabled variant. If approved, request only
  a fixed model artifact from an approved URL over HTTPS, with visible size,
  license, storage/RAM estimate, progress, cancellation and Wi-Fi policy.
  Verify a trusted, versioned manifest and SHA-256 before atomic installation.
  Support removal, retry and rollback without exposing any captured content.
