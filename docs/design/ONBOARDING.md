# First-run layout

The reference is the actual mobile setup source at Mornye revision
`aa3a6c674ecab133d20a797e207d8a997dea9fa7`:

- [Onboarding flow, top controls and footer](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/lib/screens/onboarding/onboarding_flow.dart#L711-L931):
  Back at the left and Skip at the right of the 48-unit top row; the progress
  line sits next to a prominent trailing action with a 64-unit height, pill
  silhouette and forward arrow.
- [Mobile stage layout](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/lib/screens/onboarding/onboarding_stage.dart#L135-L158):
  standard 28-unit text inset and a safe-area-aware fixed footer.
- [Stage typography](https://github.com/mornyeapp/Mornye/blob/aa3a6c674ecab133d20a797e207d8a997dea9fa7/lib/screens/onboarding/onboarding_words.dart#L8-L26):
  short headline and sentence, with a 13-unit title-to-copy gap.

Enfold maps those layout relationships to original Compose code, not Flutter
code or assets. It keeps its Noto Serif type and its Material 3 color roles.
A small native vector still identifies every step. Seven optional framed vignettes
use approved CC0 Open Peeps figures with original Enfold props; Language stays
illustration-free. The art is bounded and static, and controls retain their own
scroll region. See [artwork provenance](OPEN-PEEPS.md). Tablet text stays within
a readable column. The footer stacks
instead of shrinking type at large font scales and on narrow windows. Stage
entry reuses the app's existing reduced-motion-aware transition. Stage order,
optional permissions, models, and the Android document picker remain intact.

The onboarding-only review workflow builds debug APKs without release
credentials. Its Android smoke test visits every stage on separate stock AOSP
phone and tablet profiles, uses Traditional Chinese in light, dark and dark
200% mode, opens and dismisses Android's restore picker, checks Back, and
exercises both permission progression paths. Its screenshots are evidence only
after a run succeeds and the images are reviewed; Play delivery and real-device
hardware are outside this check.
