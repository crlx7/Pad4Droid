# Android permissions and why they are used

Only enable features and permissions you need. The Android UI and manufacturer naming may differ.

| Permission / special access | Purpose | Required for basic input? |
| --- | --- | --- |
| Bluetooth / Nearby devices (`BLUETOOTH_CONNECT`) | Access to paired devices and some battery metadata | No for basic USB/gamepad events |
| Notifications (`POST_NOTIFICATIONS`) | Controller monitoring status notification | No |
| Foreground service (`connectedDevice`) | Optional monitor while another application is open | No |
| Usage access (`PACKAGE_USAGE_STATS`, special access) | Determine the foreground app for saved RGB rules | No |
| Accessibility Service (optional) | Window/package detection fallback when usage events fail | No |
| Ignore battery optimizations (optional) | Request more consistent background execution | No |
| Vibration | Optional test/feedback | No |

## Granting Usage Access

Settings → Apps → Special app access → Usage access → Pad4Droid → Allow. Enable the background monitor in the app. This only supports app-specific RGB rules when your device's driver supports light control.

## Accessibility fallback and restricted settings

If the usage-events method fails and you choose to enable the fallback: Android Settings → Accessibility → Pad4Droid. On some Android 13+ devices, a sideloaded application can have 'Restricted settings' blocked. If you trust the APK **and explicitly want this optional function**, open Android Settings → Apps → Pad4Droid → three-dot menu → 'Allow restricted settings' (if offered), then return to Accessibility. Do not bypass warnings for untrusted APKs. Official guidance: https://support.google.com/android/answer/12623953

## Battery optimization

The Android system may offer a permission prompt, a battery screen, or both. The application cannot guarantee an identical popup on every Android skin, nor can it force unrestricted battery access. Always leave the user in control.

## Privacy and security

Accessibility is not required for the controller input monitor. Optional fallback uses app package identity, not message contents or UI text. You may revoke special access at any time. No internet permission is requested in this source.
