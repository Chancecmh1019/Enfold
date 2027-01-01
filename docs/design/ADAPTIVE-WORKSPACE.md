# Android large-screen workspace

The layout follows actual available window dimensions, not a model name, using
Android's [adaptive window size classes](https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes)
and the [adaptive quality checklist](https://developer.android.com/docs/quality-guidelines/adaptive-app-quality/tier-2).

- Compact portrait keeps the current phone chrome and card treatment. A medium
  width uses the rail where both the rail and content can fit. Expanded width
  opens the selected capture alongside the list; compact-height windows keep one
  pane even if they are wide.
- The workspace is bounded to 1,440 dp for list/detail and 1,160 dp for the
  unselected overview. Card columns are computed from the measured content budget
  after the rail, detail pane and divider, including a larger reading target when
  the system font is enlarged. Selecting an item never adds rows to the library.
- The Settings index can use two grouped columns on a wide, tall viewport.
  Detail settings remain 680 dp wide on the rail layout; the existing Open Peeps
  strips are omitted in compact-height or large-font windows. Focus outlines are
  explicit on rail destinations. The phone dock and Settings actions are unchanged.
- Capture selection and scroll state still belong to the existing screen and
  saveable route holders. A layout change chooses a sheet or side pane for the
  same item; it does not create another item or rewrite data.

The branch-scoped review uses a dedicated Pixel C AOSP emulator and live display
viewport overrides as an Android window-size proxy. They do not stand in for
native ChromeOS, foldable hinge hardware, external mouse hardware or TalkBack.
