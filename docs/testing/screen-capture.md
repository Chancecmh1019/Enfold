# Quick screen capture and single-attachment review

The shared review screen has a rounded media preview and one lower control bar
for optional microphone, optional text and Send. Photos, files, Android shares
and screenshot captures use the same review and only enter the library after
Send. Multiple attachments in a single share are rejected explicitly. Review
notes and WAV recordings use existing capture fields and the same transaction
as the attachment; database and archive formats do not change.

## Shortcut compatibility

Hardware claims below refer to published device features, not an Enfold device
test. If the phone's app picker lists the optional **Enfold screen capture**
launcher entry, it can be selected by the owner. Never replace another gesture
or infer support from only the device manufacturer.

| Manufacturer | Checked example and recommended path |
| --- | --- |
| Google Pixel | [Quick Tap](https://support.google.com/pixelphone/answer/7443425?hl=en-au) supports opening an app on Pixel 4a (5G) and later as documented. Set it to the optional entry if listed. [Active Edge](https://support.google.com/pixelphone/answer/12206413?hl=en-au) is a legacy system/Assistant feature; arbitrary app binding is not established. |
| Samsung Galaxy | [Side-button double press](https://www.samsung.com/my/support/mobile-devices/how-to-customise-the-side-button-with-new-features-on-your-galaxy-phone-and-tablet/) can open an app where offered. [RegiStar](https://galaxystore.samsung.com/detail/com.samsung.android.app.galaxyregistry?cntyCd=TWN) documents back tap on selected devices; availability and a direct Enfold binding are not assumed. |
| Nothing / CMF | [Essential Key documentation](https://support.nothing.tech/hc/zh-tw/sections/32977167969041) describes Essential Space actions, not an Enfold-facing API. Use the tile unless your firmware independently offers an app picker. |
| Xiaomi / Redmi / POCO | [Gesture shortcuts](https://www.mi.com/global/support/faq/details/KA-728047/) include back-cover options on some models; the vendor does not establish every model or arbitrary third-party app binding. Use the tile if no app chooser is present. |
| Motorola | [Edge+ guide](https://en-us.support.motorola.com/ci/fattach/get/81157891/1684158682/redirect/1/filename/motorola%2Bedge%2B%2B2023.US%2BRetail.UG.en.US.SSC8D92060-A.pdf#page=19) documents back-tap Quick launch, camera twist and three-finger screenshots. The Edge+ guide does not list an arbitrary app choice, but [razr fold with Android 16](https://help.motorola.com/hc/5536/16/global/en-us/T0943956357.html) and [ThinkPhone with Android 14](https://help.motorola.com/hc/6100/14/global/en-gb/T0943956357.html) explicitly offer an app choice under Quick Launch. Verify the exact phone and firmware. |
| OPPO / OnePlus | [ColorOS 16 Snap Key](https://sgp-sow-cms.oppo.com/oppo-api/officialWebsiteEquipmentUserManual/v1/getFile?id=2009145735005122563#page=34) documents specific supported actions; it does not establish an arbitrary app picker. [Screen-off gestures](https://support.oppo.com/ph/answer/?aid=neu1319) are model/OS dependent. OnePlus Plus Key or Alert Slider is not assumed to support Enfold. |
| realme | [Fingerprint Quick Launch](https://www.realme.com/in/support/kw/doc/2071404) documents editing the target apps on supported realme UI editions. This is a fingerprint gesture, not OEM hardware-key interception, and waking the phone is not proof of capturing the previously visible app. |
| HTC | [HTC U11 life Edge Sense](https://www.htc.com/us/support/htc-u11-life/howto/customize-squeeze-action.html) can assign the squeeze gesture to launch an app; [HTC U11](https://www.htc.com/mm/support/htc-u11/howto/what-is-edge-sense.html) also documents launching installed apps. The optional entry is usable only if it appears in the device chooser. |
| ASUS / ROG | [ZenFone 7 Smart Key](https://www.asus.com/support/faq/1043756/) documents opening apps and shortcuts. [ROG AirTriggers](https://www.asus.com/support/faq/1050619/) document launching specified apps on supported models. Choose the optional entry if listed. |
| HMD / Nokia | [XR21 Quick access buttons](https://www.hmd.com/en_ie/support/hmd-xr21-user-guide/personalize-your-phone?locale=en-IE) can open apps. Only use a non-emergency action if its chooser lists Enfold; never replace emergency contact actions. |
| Fairphone | [Gen. 6/6+](https://support.fairphone.com/hc/en-us/articles/27533345946258-How-to-customize-the-physical-switch-on-your-Fairphone-Gen-6-Gen-6) lists fixed switch functions but no arbitrary app chooser. Use the tile. |
| Sharp AQUOS | The [AQUOS sense6 guide](https://k-tai.sharp.co.jp/support/r/aquos-sense6/manual/index_v2/pdf/SH-RM19_J_syousai.pdf#page=132) documents a camera double-press, not an Enfold binding. Use the tile. |
| Sony Xperia | [Side Sense](https://www.sony.com/electronics/support/articles/SX676901) provides a configurable app menu on some models; no direct Enfold trigger is claimed. |
| vivo / iQOO | [vivo's guide](https://asia-exstatic-vivofs.vivo.com/PSee2l50xoirPK7y/1727431071157/fb56ca15e5ae5423a2189aeb59ec6359.pdf#page=89) describes Smart Motion and Quick action, with device-specific availability; use only an exposed app picker. |
| HONOR / Huawei and other brands | [HONOR MagicOS 10](https://www.honor.com/cn/support/content/zh-cn15887706/) documents a list of quick actions, not an arbitrary app picker. [HONOR screenshots](https://www.honor.com/uk/knowledge/how-to-take-a-screenshot-on-android/) and [Huawei](https://consumer.huawei.com/en/support/content/en-us00919194/) document native screenshot gestures, which are not evidence of arbitrary app binding. Use the tile on supported Android devices, or share a system screenshot. No claim is made for HarmonyOS NEXT, unknown OEM firmware, or phones without Android Quick Settings. |

## Permission and acceptance boundaries

Onboarding and Settings offer the same optional controls. Android 13 or later
can request tile pinning; earlier versions show manual steps. A global custom
cross-app gesture would require privileged input handling or intrusive services;
Enfold instead uses a dedicated built-in Quick Settings tile and does not add
Accessibility, overlays, background sensing, key interception or network access.

[Android MediaProjection](https://developer.android.com/media/grow/media-projection)
requires a fresh system confirmation for each session, not a one-time onboarding
grant. New manifest declarations are FOREGROUND_SERVICE and
FOREGROUND_SERVICE_MEDIA_PROJECTION. The owner approved only these two
additional declarations for this capture branch. Existing microphone access is
unchanged. The internal service is non-exported,
captures one frame, then releases its projection, buffers and foreground mode
before review. No recording before an explicit microphone action. Android
protects secure source surfaces. The review itself is protected by FLAG_SECURE;
use synthetic instrumentation fixtures, not a photographed real user screen,
for UI documentation. Add the Media Projection foreground service declaration
to Play Console before distribution. No Play submission is authorized here.

Verify on a real Pixel and Nothing/Galaxy (or other target OEM): bind a shortcut
where exposed, open another app, start and decline capture, then approve a
second capture; check the preview is of the intended screen, cancel once,
then save once without annotation. Repeat with text and review/discard audio.
Check switching apps, app windows protected by FLAG_SECURE, rotation, keyboard,
200% font, light/dark and tablet width. Confirm no duplicate asset on double tap.
No OEM entry is considered verified without a physical-phone run.

The manufacturer-specific setup presents mutually exclusive quick-entry
options only for the documented app-chooser families: Google, Samsung, ASUS
HTC, Motorola, realme (fingerprint gesture only), and HMD/Nokia XR21 (non-emergency bindings only). Selecting hardware or a gesture disables the Enfold capture tile and enables the
optional launcher alias; selecting the tile reverses those states. The hardware
choice does not configure the OS binding automatically. Other phones default
to the same Quick Settings button, not a remapped power or volume button.


The standard [Power + Volume Down screenshot](https://support.google.com/android/answer/9075928)
remains an Android system action; select Share and then Enfold to open the common
review. An ordinary app has no public cross-OEM query for other shortcut
assignments. The hardware entry is not enabled without an explicit check by
the user in the phone's settings. Only an owner-selected replacement in the
manufacturer's chooser changes an existing configurable assignment. Enfold
cannot perform or verify that replacement and does not filter global keys.
