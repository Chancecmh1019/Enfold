# Model delivery gate

Play for On-device AI is a beta delivery channel, not an inference engine.
The [Android guidance](https://developer.android.com/google/play/on-device-ai)
specifies AGP 8.8+, a compressed 1.5 GB limit per AI pack, mobile-data
confirmation above 200 MB, and direct filesystem access through
`AiPackManager.getPackLocation(...).assetsPath()` after completion.
The repository already pins AGP 9.3.1. Check RAM targeting on the final
version and device tier instead of inferring model compatibility from AGP
alone.

Only a separately approved delivery variant should initialize the Play
client, when a user enables organizing. Manage progress, byte count,
cancellation, retry and removal without touching captures. Model-only
asset packs must not contain native executables. Resolve and verify the
expected model filename inside the returned asset path, use it directly
and coordinate removal with any active inference session. No extra model
copy in the Play path. A sideloaded APK must not assume the Play client:
use Android's local document picker and accept only a pinned size and
SHA-256 digest into app-private model storage. Model selection is not
frozen.

Before keeping any SDK dependency, merge the manifest in an isolated build
and compare permissions and foreground service types with the existing
release APK. Report the exact INTERNET, network, foreground service and
dataSync differences (if present), plus any Play Console declaration; do
not retain a new permission without approval. Local simulation cannot
verify the Play Store mobile-data consent flow. Real delivery needs an
internal Play test.

Read the [AI-generated content policy](https://support.google.com/googleplay/android-developer/answer/13985936)
and [scope guidance](https://support.google.com/googleplay/android-developer/answer/14094294)
before release. That guidance describes a narrow summarization exclusion;
do not assume a product with title generation, organizing and multiple
other functions is automatically excluded. If reporting is required for
the final UX, resolve a user-initiated, privacy-preserving in-app reporting
path without breaking the offline requirement; do not auto-upload captures
or transcripts.

Status: design and official references only. The organizer quality gate
and reviewed renderings come first. No SDK dependency, on-demand pack,
manifest permission, Play Console setting, or public release was changed.
