# Widget and capture settings review

The launcher's previous picker showed a generic app tile because the widget
provided neither a layout preview nor a legacy preview image. Android 12+
uses the same action layout for the picker and the placed widget, with
static English/Taiwan Traditional Chinese light/dark fallbacks for older
launchers. Android 15+ also receives a generated preview without click
intents. Preview support depends on the launcher.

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

Settings splits Recognition from Widgets and shortcuts. Shortcut setup can
open Android's confirmation for adding a widget or the text Quick Settings
tile. Without compatible platform support it shows manual steps instead.
Storage lists measured library usage and device space separately. The two
CSV shortcuts have been removed from visible Backup settings; encrypted
backup and restore remain primary, and the Markdown/originals exports
remain available. No storage or archive format changed.

Device acceptance still needs picker and placed-widget screenshots on a
launcher, binding each supported size, tapping each action, and checking
readability at normal and maximum large text on phone and tablet. Do not
claim installed-widget correctness from the preview PNGs alone.
