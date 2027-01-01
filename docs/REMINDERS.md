# Local capture reminders

Reminders are off by default. The first-run permissions step and Settings >
Privacy and permissions use the same setting and Android permission. The small
clock on a capture's source and time card opens a sheet for a one-time reminder.
Choose a date and time, use the 30-minute shortcut, or submit a direct request
such as `remind me in 2 hours` or `2 小時後提醒我`. A recognized request is
persisted on submission without a second confirmation. The on-device organizer
has a Request a reminder action that opens the same editor; typed instructions
go to a deliberately restricted parser, not to the model. For Japanese, use
`2時間後に通知してください`; for Korean, use `2시간 후에 알려 주세요`.
The date/time picker is available in every supported language. No general chat
or model-driven automation is involved. Neither capture text nor OCR, transcripts,
model output, imports, or shared intents can submit commands. Ambiguous,
nonexistent and repeated local clock times are rejected instead of guessed.
Absolute times are stored as instants at scheduling time; changing time zones
does not move an existing reminder.

A capture has at most one pending reminder. Editing replaces the time without
creating a duplicate; trashing, permanent deletion or manual cancel removes
the job. Restoring a capture does not restore its reminder. The local ledger
uses an atomic app-private file, with no Room migration or backup format change.
It is device-specific and not in an exported archive. Disabling reminders or
Android notifications retains the queue until notifications are allowed.
Scheduling is limited to 2,048 pending jobs and a horizon of 366 days; when
full the app reports that scheduling failed instead of dropping an older job.

Android 13+ uses the standard
[notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission).
The app also uses the normal `RECEIVE_BOOT_COMPLETED` permission to re-arm
its alarm after reboot and unlock. The receiver is not exported. The queue
uses one [inexact alarm](https://developer.android.com/develop/background-work/services/alarms),
not exact-alarm special access. Delivery may be late under Android idle,
battery saver or manufacturer restrictions. Force-stop may prevent delivery
until the app is reopened. The app rechecks notification access when resumed;
pending work can then resume. Notifications contain no capture content and
open the inbox. Recurrence and calendar writes are not implemented.

## Verification

The host JVM tests cover 800 unique requests submitted by eight concurrent
writers (each submitted twice), restoration from the persisted snapshot, the
2,048-job limit, editing/canceling at capacity, paused-queue recovery, storage
write failure, four-language command parsing and daylight-saving ambiguities.
The offline check verifies the permission scope, receiver visibility and that
the only direct command-parser call is the reminder editor. These tests are
not evidence of Android notification delivery, exact timing or OEM behavior.

Device checks: fresh install defaults off; first-run grant, deny and revoke
then grant again in Settings; 30-minute reminder with the app open, backgrounded,
screen locked and battery saver; reboot and unlock before a reminder is due;
edit then cancel; trash then restore; and submit OCR text containing equivalent
commands without creating a reminder. Confirm no capture content in a delivered
notification. These device checks have not been run.
