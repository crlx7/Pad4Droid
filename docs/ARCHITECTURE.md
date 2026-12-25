# Architecture

```text
Android controller (Bluetooth / USB)
       │
       ▼
InputManager / InputDevice ──> MainActivity.java ──> local WebView (HTML/CSS/JS)
       │                               │
       ▼                               ▼
BatteryMonitor.java             profile storage / UI
       │                               │
       └──────────── LightEngine.java ◄┘
                           │
              LightService.java (optional foreground service)
                           │
              Android Lights APIs (if driver supports)

UsageStats events ──────────────┐
Optional AppWindowService ──────┴──> Rules.java ──> LightEngine.java
```

- `MainActivity` handles WebView bridging and public Android input APIs.
- `LightEngine` manages saved lighting presets, compatible light sessions and optional automation.
- `LightService` owns the optional persistent controller notification and foreground behavior.
- `BatteryMonitor` checks Android-provided battery sources and reports unavailable when necessary.
- `Rules` holds per-app color selection and local automation metadata.
- `AppWindowService` is an **optional** accessibility fallback for foreground-app detection, not a screen reader.
- `app/src/main/assets/` contains the local WebView UI. `app/src/main/res/drawable/` has native vector assets.

The code intentionally retains `br.com.padstudio` as its Android application ID for seamless beta upgrades with the original signing key; marketing identity is Pad4Droid. Internal preference keys are also retained to preserve users' saved profiles.

The source includes no third-party HID driver or SDL code. No direct raw HID command channel or privileged injection is claimed; functionality depends on Android's device/driver APIs.
