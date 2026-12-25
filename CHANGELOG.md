# Changelog

All notable public changes are documented here. Format inspired by [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Versions follow [Semantic Versioning](https://semver.org/).

## [1.0.0] — 2026-12-25

### Added
- First public project identity: **Pad4Droid**, new app icon, release documentation, English GitHub documentation, community and source links.
- Controller input monitor with analog triggers/sticks and diagnostics.
- Per-controller settings, local profiles, supported RGB lighting controls, presets, and color favorites.
- Optional application-based lighting rules and background status notifications.
- Available battery readings with explicit 'unavailable' state.
- Optional donations via PayPal and Pix, with copyable recipient key in Settings and in the GitHub support page.
- Opt-in diagnostics: preview, save and share a bounded local TXT log, with clear-history control.
- Stop and exit control: stops monitoring, clears active sessions, closes the task and disables the optional accessibility detector; an App info shortcut provides system-level Force stop.
- Disclosure of known RGB/driver instability and Android permission limits.

### Notes
- First **public** release. The earlier PadStudio beta builds were development iterations and are not public version tags.
- Public version name stays `1.0`; the Android numeric version code increases to `12` to preserve upgrade order.
- The Android `applicationId` remains `br.com.padstudio` for update compatibility.
