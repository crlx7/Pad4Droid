# Pad4Droid 🎮

<p align="center"><img src="assets/logo/pad4droid-logo-512.png" alt="Pad4Droid app icon" width="180"></p>
<p align="center"><strong>Controller diagnostics, lighting profiles, and local automation for Android</strong></p>
<p align="center"><a href="https://github.com/crlx7/Pad4Droid/actions/workflows/android.yml"><img src="https://github.com/crlx7/Pad4Droid/actions/workflows/android.yml/badge.svg" alt="Android build status"></a> <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0--only-blue" alt="GPL-3.0-only"></a> <a href="https://discord.gg/WKmWVVVbkM"><img src="https://img.shields.io/badge/Discord-community-5865F2" alt="Discord"></a></p>

> [!IMPORTANT]
> Pad4Droid 1.0 is an early, experimental Android project. Controller compatibility varies widely by firmware and Android vendor. The app is independent of Sony, Microsoft, Nintendo, 8BitDo, GameSir, Flydigi, and other manufacturers.

## What it does

- Detects supported Android gamepads connected through Bluetooth or USB/OTG; suggests PlayStation, Xbox, Nintendo, and generic controller families.
- Shows raw button input, analog sticks, trigger values, input-event delivery time and available battery information.
- Offers profiles for dead zones, button labels, mappings, a touchpad monitor and controller-specific options. **These profiles do not globally remap buttons in other games.**
- Applies RGB light settings and animation presets **only when the Android driver and controller expose a controllable light**.
- Stores color favorites and optional foreground-app-to-color rules, which require user-granted Android permissions.
- Can run an optional foreground service and show a status notification; background execution can still be restricted by Android.
- Optional local diagnostic journal: record events, preview, save a TXT file or share via the Android share sheet (e.g. Discord), and clear recorded events.
- Provides automatic or manually selected interface languages (some translations have fallbacks).

## Download and installation

**Pad4Droid 1.0 — first public experimental build**

[GitHub Releases](https://github.com/crlx7/Pad4Droid/releases) — signed APK assets; the direct downloads below remain available.

| Edition | Download |
|---|---|
| Full | [Pad4Droid-1.0.apk](https://github.com/crlx7/Pad4Droid/raw/refs/heads/main/downloads/Pad4Droid-1.0.apk) |
| Essential (fewer permissions) | [Pad4Droid-1.0-essencial.apk](https://github.com/crlx7/Pad4Droid/raw/refs/heads/main/downloads/Pad4Droid-1.0-essencial.apk) |

Choose one edition. The signed APKs, certificate fingerprint and checksums are available in [downloads](downloads/). Android 8.0+ (API 26+) is required; particular controller features may require newer Android APIs. The source is public and inspectable, but this is not a guarantee of safety or an independent security audit. Keep Google Play Protect enabled. If a warning appears, verify the source and signature, and report the warning before proceeding.

A debug build can be compiled from source, but a debug-signed APK **cannot update** an APK signed with the project's prior private release key. See [installation](docs/INSTALLATION.md) and [build guide](docs/DEVELOPMENT.md).

## Quick start

1. Connect a controller using Android Bluetooth settings or a suitable USB data cable/OTG adapter.
2. Open Pad4Droid and select the detected controller.
3. Check the input monitor to verify button/axis behavior.
4. If RGB support is available, choose a color and apply it. Try **Steady** first.
5. Optionally enable the monitor and set app-specific color rules. Grant permissions only for features you use.

## Hardware and known issues

**Lighting is experimental.** Some controllers interpret brightness or the RGB-off frame differently. The LED may briefly show a different shade, ignore an update, blink unexpectedly or the controller may disconnect. If lighting stops responding, switch to **Steady**, restart and reconnect the controller, then use compatible/antiflash settings. The displayed RGB color is a requested digital value, **not a camera-measured LED color**. Physical white may look bluish and physical orange may look yellow due to individual LED hardware.

Battery percentages, touchpad events and audio routes are shown **only if Android exposes that information**. Unknown battery values are shown as unavailable, not guessed. Some devices expose buttons but not native light, touchpad or battery APIs. The app cannot guarantee genuine-vs-clone authentication from USB IDs or names.

See [compatibility](docs/COMPATIBILITY.md), [permissions](docs/PERMISSIONS.md) and [troubleshooting](docs/TROUBLESHOOTING.md).

## Architecture

Pad4Droid uses **Java (Android SDK)** and a local **HTML/CSS/JavaScript WebView**. `InputManager`/`InputDevice` report gamepad input, and supported Android lighting APIs are used for RGB. The Android foreground service supports optional background monitoring. App-color rules can use recent app usage events, or an optional accessibility window-change fallback that the user must enable. The app does not request `INTERNET` permission. Settings stay on the device.

The Android package identifier is intentionally still `br.com.padstudio` for **update compatibility** with the earlier private beta; the public name and app icon are Pad4Droid. Read [architecture](docs/ARCHITECTURE.md).

## Privacy and safety

No cloud account, analytics SDK, advertising SDK, or INTERNET permission is included in this source. App-color rules are stored locally; sensitive Android permissions are optional and can be revoked. See [privacy policy](PRIVACY.md) and [security policy](SECURITY.md).

## Development and contribution

Instructions: [Build from source](docs/DEVELOPMENT.md) · [Contributing](CONTRIBUTING.md) · [Issue templates](.github/ISSUE_TEMPLATE) · [Changelog](CHANGELOG.md).

## Credits

**Concept, product direction and project creation:** [corollax7](https://github.com/crlx7) (GitHub handle `crlx7`). **Development assistance:** ChatGPT (OpenAI). See [AUTHORS](AUTHORS.md) and [CREDITS](CREDITS.md).

Technical learning references (not bundled/copied source code): [Android Developers](https://developer.android.com/), [SDL](https://github.com/libsdl-org/SDL), and [Linux HID drivers](https://github.com/torvalds/linux). Pad4Droid is not officially endorsed by those projects.

**Community:** [Discord](https://discord.gg/WKmWVVVbkM) · **Project repository:** [github.com/crlx7/Pad4Droid](https://github.com/crlx7/Pad4Droid).

## Support development

Pad4Droid is free and open source. **Any donation is welcome** and helps the project continue. No features are locked behind donations.

| Method | Key / recipient |
|---|---|
| PayPal | `vinizd7@gmail.com` |
| Pix (Brazil) | `vinizd7@gmail.com` |

[How to donate](SUPPORT.md) · [Open PayPal](https://www.paypal.com/). Verify the recipient before sending.

## License

Copyright © 2026 corollax7. Licensed under the **GNU General Public License v3.0 only**; see [LICENSE](LICENSE). Redistributions and modifications must follow that license. The license protects attribution and copyleft terms; it does not prevent all reuse or establish a registered trademark. Commercial trademark and copyright registration are separate legal questions.

## Stop and exit

Open Settings → Exit app → Stop and exit to stop the foreground monitor, LED effects and tests, remove the notification and close the task while preserving profiles. Android may retain a cached process. For a system-level force stop, use Open app info → Force stop. If enabled, the optional accessibility service is disabled on Stop and exit; re-enable it manually if you need that feature again.
