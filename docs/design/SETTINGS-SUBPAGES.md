# Settings subpage visual specification

Source reviewed: Mornye `aa3a6c674ecab133d20a797e207d8a997dea9fa7`, specifically
[settings_group.dart](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/lib/widgets/settings_group.dart#L721-L901),
[settings_tab.dart](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/lib/screens/settings/settings_tab.dart#L1105-L1185),
[backup_restore_page.dart](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/lib/screens/settings/backup_restore_page.dart#L227-L251),
[cache_management_page.dart](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/lib/screens/settings/cache_management_page.dart#L636-L688),
[appearance_settings_page.dart](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/lib/screens/settings/appearance_settings_page.dart#L234-L319),
and [app_settings_page.dart](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/lib/screens/settings/app_settings_page.dart#L38-L125).

Adapt the reference's layout rather than its assets or styling code:

- A short heading precedes each group. Small leading icons identify actions
  or values; use a trailing chevron only for an available action and a trailing
  switch for a Boolean control. Action rows expand for longer labels and large
  fonts while retaining Android touch targets.
- Related rows connect with small gaps and larger outside corners.
  The main backup action has a stronger role than plaintext export. Restore is
  separate. Keep the plaintext warning, preflight counts and conflict details.
- Storage presents one primary value with secondary breakdown rows instead of
  decoration. Large text stacks labels and values where space is constrained.
- Recognition retains its queue counts, filters and per-item actions. Privacy
  retains real permission states, screen protection and per-item editing.
  Keep shortcut support and existing capability gates; preserve model sizes,
  license names, and download states. About remains a bottom-dock sheet.

Enfold retains its serif, brand colors, Android accessibility behavior and
original vectors. No Flutter widget code or reference artwork is used.
Screenshots and assistive-technology checks are needed before claiming
visual parity or confirming screen behavior.

## Compact preference controls

Appearance keeps its introduction and one connected group. Theme and app
language each show only their active value and open a scrollable radio-choice
dialog. Device colors and glass use trailing switches; enabling glass still
means automatic on supported windows, with the existing solid fallback. The
first-run language choice remains visible and unchanged. On phones that expose a
compatible capture shortcut, Permissions uses the same compact chooser for its
launch method while retaining the explicit hardware setup confirmation. List
filters, destructive confirmations and model information are not preferences
and stay visible in their existing flows.

Settings uses the shared edge-to-edge dock and the regular bottom content inset,
like Inbox and Collections. The last row can scroll clear of that dock; the
glass itself does not pass taps to obscured rows. Settings subpages use the
shared pinned frosted header and replace its title slot with one accessible
Back button and title. The top material never activates content behind it.
