# Installation

## Official APK

Download one signed edition from the [official downloads directory](../downloads/). Verify the APK checksum and certificate fingerprint listed there. Source code is publicly available for inspection and local builds, and neither APK requests the INTERNET permission. These facts do not guarantee that a binary is safe or that Google has approved it.

**Keep Play Protect enabled.** A sideloaded application may receive additional scrutiny or be flagged. If Play Protect blocks the installation, stop and share the exact warning with the project (without personal data); suspected false positives can be submitted for official review. See [Google Play Protect help](https://support.google.com/googleplay/answer/2812853). Do not grant unrelated permissions or download modified APKs from third-party sites.

If Android requests permission to install apps from your browser or file manager, grant it only to the trusted installer you are using for this official APK and revoke it after installation. This is separate from Play Protect.

Android 8.0+ (API 26+) is supported as a baseline. The availability of controller light, touchpad, battery and audio features varies by Android version and device driver.

## Update from PadStudio beta

Pad4Droid deliberately retains package ID `br.com.padstudio`. An update is possible **only when signed with the same certificate** as the beta installation. A locally generated debug APK has a different signature and cannot update that installation. Preserve the release keystore privately. If uninstalling an old version, back up any important profiles first; Android app data may be deleted.

## Connect a controller

- **Bluetooth:** pair in Android Bluetooth settings first, then open Pad4Droid.
- **USB/OTG:** use a data-capable cable and compatible USB host/OTG adapter. USB-C is possible when the phone, cable and controller support USB input.
- A recognized gamepad does not automatically expose battery, RGB light, touchpad or audio capabilities.

To test, open the input monitor, press buttons and move sticks. For lighting, try **Steady** first. Read troubleshooting before testing animations that may cause firmware/driver instability.
