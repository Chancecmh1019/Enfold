# Widget and capture settings review

The launcher's previous picker showed a generic app tile because the widget
provided neither a layout preview nor a legacy preview image. Android 12+
uses the same action layout for the picker and the placed widget, with
static light/dark fallbacks in all four supported interface languages for older launchers. Android 15+ also receives a generated preview without click
intents. Preview support depends on the launcher. The picker and placed
widget use the device language, independently of the in-app override. The
first refresh replaces any old per-app-language preview. Android 12+ uses
wallpaper-derived system colors, with Material surface/ink pairs on Android
14+; older launchers retain light and dark static fallbacks. Icons and their
labels are centered together inside each touch target.

| Widget | Target grid | Actions |
| --- | --- | --- |
| Compact | 2 by 1 | Text, Camera |
| Wide | 4 by 1 | Text, Camera, Photos, Files |
| Large | 4 by 2 | Text, Camera, Photos, Files |

The tile has no app logo or app-name header. Picker labels still identify
the widget variants. It never shows captures, notes, or attachments. Text
and icons retain labels, interaction targets, tonal contrast, and app-bundled
Noto Serif where the launcher supports resource fonts. The implementations
are original, guided by Android's [widget picker guidance](https://developer.android.com/design/ui/mobile/guides/widgets/discovery-promotion),
[sizing](https://developer.android.com/design/ui/mobile/guides/widgets/sizing),
and [quality checklist](https://developer.android.com/docs/quality-guidelines/widget-quality).

## Rounded polygon treatment

Compact pairs a folded-note silhouette with an offset camera stone. Wide
and Large repeat the folded-note silhouette only on the first action, so
their four capture targets remain easy to distinguish. Rounded polygon
points are original to Enfold. One generator produces the runtime vectors
and samples their same curves for the legacy preview images. The action labels, hit areas, and positions do not change.

[Mornye's Android widget configuration at aa3a6c6](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/android/app/src/main/kotlin/com/zarz/mornye/PlayerWidgetConfigurationActivity.kt#L426)
provided a reference for juxtaposing different silhouettes, not assets or
code. Its configuration swatch transition is separate from the hosted
widget.

The upstream native [controls layout](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/android/app/src/main/res/layout/widget_player_controls.xml)
and [palette implementation](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/android/app/src/main/kotlin/com/zarz/mornye/PlayerWidgetProvider.kt)
inform the prominent first action, tonal secondary buttons, and the system
corner-radius resource. Enfold uses its own capture layouts and resources; it
does not distribute the LGPL player implementation or the player's assets.

Enfold does not automatically rotate or morph its static action tiles.
The launcher renders RemoteViews, and Android's
[periodic update guidance](https://developer.android.com/develop/ui/views/appwidgets/advanced#update-periodically)
specifies a minimum 30-minute interval for provider updates. That cadence
does not provide a reliable continuous animation across launchers. Keeping
updates disabled also avoids waking the app for a cosmetic change.

Settings splits Recognition from Widgets and shortcuts. Shortcut setup can
open Android's confirmation for adding a widget or the text Quick Settings
tile. Without compatible platform support it shows manual steps instead.
Storage lists measured library usage and device space separately. The two
CSV shortcuts have been removed from visible Backup settings; encrypted
backup and restore remain primary, and the Markdown/originals exports
remain available. No storage or archive format changed. The file and photo widgets use the same single-item pickers and validated review/send path as in-app capture; selecting a file does not save it without review.

Run `python3 -B scripts/check-widget-contract.py` to check provider visibility,
picker/placement layout parity, action-only accessible controls, all 24 legacy
PNG dimensions and source-level picker routes. The static check does not
execute the launcher or tap actions.

Device acceptance still needs picker and placed-widget screenshots on a
launcher, binding each supported size, tapping each action, and checking
readability at normal and maximum large text on phone and tablet. Do not
claim installed-widget correctness from the preview PNGs alone.
