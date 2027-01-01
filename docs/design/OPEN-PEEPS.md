# Open Peeps in first-run setup

The figures are from [Open Peeps by Pablo Stanley](https://www.openpeeps.com/),
which explicitly dedicates the collection to the public domain under
[CC0 1.0 Universal](https://creativecommons.org/publicdomain/zero/1.0/).
The source links below are the individual SVG downloads in its **Grab and go**
gallery. Only those figures were reused. The surrounding color fields,
broken frames and Enfold-specific props are original compositions.

| Scene | Official source |
| --- | --- |
| Welcome: collect notes | [Peep 1](https://cdn.prod.website-files.com/5e51c674258ffe10d286d30a/5e532a2aeba259dc7140a0e2_peep-1.svg) |
| Capture: frame a phone | [Peep 31](https://cdn.prod.website-files.com/5e51c674258ffe10d286d30a/5e5354a47488c290a747829e_peep-31.svg) |
| Permissions: shield and lock | [Peep 37](https://cdn.prod.website-files.com/5e51c674258ffe10d286d30a/5e5355ed4600809f5a8dad51_peep-37.svg) |
| Appearance: sample color cards | [Peep 98](https://cdn.prod.website-files.com/5e51c674258ffe10d286d30a/5e535d14550b766b43f85cf9_peep-98.svg) |
| Smart models: organize a phone document | [Peep 46](https://cdn.prod.website-files.com/5e51c674258ffe10d286d30a/5e53570264109d16a7014c37_peep-46.svg) |
| Restore: return to a saved archive | [Peep 92](https://cdn.prod.website-files.com/5e51c674258ffe10d286d30a/5e535c5dc67e79290b963f98_peep-92.svg) |
| Ready: first card reaches the inbox | [Peep 70](https://cdn.prod.website-files.com/5e51c674258ffe10d286d30a/5e5359d28becbf257453bece_peep-70.svg) |

To reproduce, put the exact SVG downloads (unaltered filenames) in a
directory, then run:

```sh
python3 -B scripts/build-onboarding-peeps.py path/to/official-svgs
```

The generator checks each source SHA-256 before translating its fills, paths
and position into Android vector resources. It uses Python's standard library
only and performs no downloads. It can optionally export standalone SVG
previews with `--preview`. The Android app ships compiled, local vectors.
There is no runtime download, new library, or permission. Peep art is
decorative, not announced by TalkBack, and never animated in a loop. The
language chooser deliberately has no illustration.
