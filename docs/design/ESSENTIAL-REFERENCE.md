# Capture-first Material 3 Expressive design

## Source review

- [Open Essential, b6ff737](https://github.com/X0D4N/Open-Essential/tree/b6ff737e4a9e55675f229a856a5b3b6fcf4e6bf3) (MIT): the source was cloned. Its `HomeScreen.kt` `CaptureBar` offers a text path and separate camera and voice actions. Its library groups captures and collections and opens a record as a separate destination. We borrow the direct action order, not the device shortcuts, source code, reverse-engineered resources, brand, networking, or AI.
- [Mornye, e5de828](https://github.com/mornyeapp/Mornye/tree/e5de828c6817eed08348026a3b7c891afc301d50): its theme guide and settings implementation support one semantic theme contract, separate content and control surfaces, and independently routed settings pages. Its Flutter code, symbols, and media are not incorporated.
- [Android Material 3](https://developer.android.com/jetpack/androidx/releases/compose-material3) and [adaptive layout guidance](https://developer.android.com/codelabs/adaptive-material-guidance): keep content responsive and controls semantically grouped. The Android build already resolves Material 3 1.5.0 through Compose Multiplatform 1.13.0. Enfold uses the expressive theme with its standard motion scheme, Noto Serif, and existing semantic tokens; no dependency upgrade is needed.

## Enfold scope

One visible quick-capture group: open the draft directly, open the system
camera explicitly, or open the voice-note sheet. The existing Add menu keeps
the other import choices. The inbox remains a stable newest-first timeline.
Settings and details remain separate destinations. Glass is limited to
compact navigation, and its opaque fallback keeps its own distinct surface.
Large text puts the capture actions into two rows. Neither onboarding nor
quick capture grants permissions, generates suggestions, or fetches data.
