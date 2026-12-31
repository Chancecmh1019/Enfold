# Delivery and acceptance matrix

PRs #1–#6 were merged into main at `88989d26b09488bf647c073f30946abb15a9cf2e`.
The merged Git tree matches `cd5222720cf3cd5434cc309127ac1fa9208b5ff8`, the
snapshot reviewed in the phone/tablet emulator workflow. Main adoption is
not Play publication or proof of upgrade on a physical device.

This table separates implementable offline slices from future work and
owner-controlled acceptance. See [manual device acceptance](MANUAL_DEVICE_ACCEPTANCE.md)
for steps, fixtures, and pass/fail points. Record evidence rather than
marking a settings row or a synthetic fixture as a feature passing in use.

| Area | Progress in the merged baseline and offline follow-up | Still open |
| --- | --- | --- |
| App UI | First launch, appearance choices, restore entry, settings groups, inbox/detail controls and compact route are present. Existing phone/tablet screenshots cover 200% type, dark and light. | Polish remaining screens and states. Verify real foldables, ChromeOS, keyboard and TalkBack. Card-source motion applies only to the matching compact inbox route; no claim of full Mornye optical or cross-platform parity. |
| Capture and recovery | Local capture/save, OCR, selective restore preview, Room 6 and ZIP 5 already exist. The offline follow-up adds a device-executed AOSP OCR smoke scenario. | Large physical libraries, low space/interruption, OEM grants and camera. Desktop snapshot reader still cannot read ZIP 5. Screen capture and vendor shortcuts need scope/design before implementation. |
| Retrieval, memory and privacy | Local indexes, provenance hints, opt-out and revision history. | Semantic retrieval, typed provenance throughout, configurable per-source retention and full privacy-zone boundaries. |
| Actions | Rule drafts and explicit Android calendar handoff. Local overlap decisions now account for source time zones and DST ambiguity. | Authoritative calendar-save result, actual event duration, recurring-event expansion and device receiver behavior. No access to account calendars in this branch. |
| On-device intelligence | OCR and deterministic extraction. The model-file follow-up distinguishes unverified metadata, mismatched content and validated local files. | Executable generation/embedding engine, curated licensed model catalog/benchmarks, installer fallback/rollback, and any network delivery. |
| Voice | Local capture/playback and existing Vosk adapter. File validation checks precede model loading. | Verified zh-TW model and accuracy, timestamped correction UI, interruptions/rotation on real hardware, optional IME decision. |
| Integrations | User-initiated external intents, generic Sharesheet and scoped local MCP prototype. | Provider-specific authentication, retention/revocation and remote pairing/security. Explicitly approve each service and its permissions before enabling it. |
| Automation, tables, desktop and sync | Local summaries, narrow CSV and desktop snapshot viewer. The daily foreground digest can filter drafts, expirations or recognition failures without revealing private items. | General automation editor, persistent editable source-linked tables, a full desktop companion, encrypted multi-device sync/recovery and conflict handling. No background alarm is implied by the digest. |
| Distribution and approvals | Main adoption, existing signed APK/AAB workflow and emulator CI. | Play Console with the owner's authorized account, certificate compatibility, release declarations and hands-on acceptance. No iOS/Web launch, billing or provider authorization claimed. |
