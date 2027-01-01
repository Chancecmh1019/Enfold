# Enfold website

Public site: https://enfoldone-official.pages.dev/  
Privacy Policy: https://enfoldone-official.pages.dev/privacy/

This static website is separate from the Android build. The locale selector honors browser language on unlocalized routes, defaults to English for unsupported languages, and stores manual locale selections in the browser. Each policy translation is a normal, directly addressable HTML page. The site has no account creation, analytics scripts, external fonts, or forms.

## Build and deploy

Run `python3 build.py` from this directory. This regenerates the HTML from `copy.json` and `privacy.json`; CSS, JavaScript, and images are in `dist/assets`. Deploy the contents of `dist/` (not its parent) to the existing Cloudflare Pages project `enfoldone-official`. The project uses Direct Upload; deploying the site does not build or publish an Android app. Keep `_headers` in the deployment.

## Assets and references

The cover illustration is original vector artwork. The mark is derived from the Android launcher foreground vector and background color at commit `d73bb81`; only the viewport is cropped for the web. The legacy store-mark SVG is not used. The product tour uses Android emulator screenshots with fictional data; OS status and navigation bars were removed without altering the app UI. Current evidence: [release verification](https://github.com/Chancecmh1019/Enfold/actions/runs/53183107167), [collection directory return](https://github.com/Chancecmh1019/Enfold/actions/runs/53184417662), and [adaptive release evidence](https://github.com/Chancecmh1019/Enfold/pull/33). These are not screenshots of a final signed store bundle.

[Tirus: Voice Notes & Tasks](https://www.awwwards.com/sites/tirus-voice-notes-tasks) in the Awwwards Mobile & Apps category was reviewed as the closest reference for its product-led tour and separately reachable policy. Tirus does not supply a licensed template here; Enfold uses its own implementation rather than copying the page.

Glass is limited to controls; the content surfaces are opaque. Reduced-motion and increased-contrast CSS provide alternate treatments. No third-party site HTML, CSS, JavaScript, or artwork is included.

The public policy must stay aligned with the actual release, including the handling of on-device recognition and SDK disclosures. Verify final App Bundle behavior and the owner-managed privacy contact before submitting the Google Play Data safety form. [Google Play privacy requirements](https://support.google.com/googleplay/android-developer/answer/10144311).
