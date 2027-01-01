# Release capability checks

The app decides whether to show an on-device model action from installed
assets, not from the presence of a library or a build-flavor label. Text
organization requires a usable checkpoint, supported device and loadable
native backend. Speech requires the bundled or already prepared pinned speech
package; the bundled archive is size-checked when building the optional
profile and checksum-verified when preparing it. Speech-only preview builds
do not expose text organization.

A release without model assets does not offer organization actions,
model-failure banners or generating-title placeholders. Existing organization
results are still readable and editable without the model. Existing speech
text remains editable without the recognizer when that capture allows it.
Recording, playback, source data, and bundled OCR remain independent of the
optional checkpoints. Private, excluded and trashed captures never acquire
organization or transcript editing from a capability flag.

Debug and preview builds may expose synthetic OCR diagnostics. Model testing
additionally requires a usable model, and the structured-organization
experiment additionally requires a preview build. Neither developer surface
is advertised in a normal release. Nothing adds an internet permission,
changes package/version/signing information, or removes user data.

Run the focused policy tests with
`./gradlew :androidApp:testDebugUnitTest --tests '*ReleaseCapabilityPolicyTest'`.
An Android UI check must separately open a release build without weights and
an available model preview to confirm that Settings and detail gates reflect
the actual packages.
