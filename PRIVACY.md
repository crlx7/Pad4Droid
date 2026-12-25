# Privacy Policy — Pad4Droid

**Effective:** December 25, 2026. **Maintainer:** corollax7 (`crlx7`). **Community:** https://discord.gg/WKmWVVVbkM.

Pad4Droid is an offline Android controller utility. The published source has **no INTERNET permission**, telemetry, advertising SDKs or remote analytics. The application does not automatically transmit controller details, app usage events, profiles or battery information to the developer.

## Data handled locally

- Controller metadata such as name, vendor/product identifiers, input events, available battery state and supported light information.
- User-selected aliases, calibration settings, color preferences, per-application rules and UI preferences.
- When enabled, recent Android app foreground events **only for selecting saved lighting rules**; stored rules identify the apps selected by the user. Event history is not uploaded.
- When enabled, optional Accessibility Service events used for package-name detection of the foreground application. The implementation does not read messages, collect screen text, perform gestures, or upload window contents.

Preferences are stored on the user's device in application storage. Uninstalling Pad4Droid normally deletes its local application data. Some Android system permissions and notification information remain under Android's own controls until revoked.

## Permissions

Bluetooth device access, notifications, foreground service, app usage access and optional accessibility/battery optimization settings are requested only as required by their respective features. Android controls permission prompts. See [permissions](docs/PERMISSIONS.md).

## Outbound links

Links to GitHub and Discord open in another app/browser. Those sites have their own privacy practices and may process data according to their own policies. Pad4Droid does not send in-app profile data to those websites.

For privacy inquiries, contact the maintainer via the repository's Issues or community Discord. Policy may change with new features; changes will be documented in this repository.

## Optional diagnostic journal

Disabled by default. When enabled, the app stores a bounded local journal (up to 48,000 characters) with timestamps, controller vendor/product IDs and RGB capability, connection and disconnection events, RGB commands and driver failures, monitoring, battery query and test outcomes. It does not record key presses, app usage history, Bluetooth addresses, serial numbers or user-defined device names. The user can preview, clear, export through Android's document picker, or share a TXT file using the Android share sheet. Exported copies are managed by the user; the app does not automatically upload logs. Sharing gives the chosen recipient temporary read access to the exported cache file.

## Voluntary support

The app displays the maintainer's public donation email/Pix key and can copy it to the Android clipboard. The PayPal link opens the official external browser; payment is handled by the user's PayPal or bank app. Pad4Droid does not process payments or collect financial credentials. Donations are optional and do not unlock features.
