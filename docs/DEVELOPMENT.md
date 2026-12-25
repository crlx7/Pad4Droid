# Building Pad4Droid from source

Requirements: JDK 17, Android SDK Platform 35 and Build Tools, Gradle 8.9 (or compatible) and an Android-compatible development environment.

```sh
gradle :app:assembleDebug --no-daemon
```

The generated debug APK is usually at `app/build/outputs/apk/debug/app-debug.apk`. Debug APKs are for development **only**. They are automatically signed with an Android debug key and **cannot update** a previous release installed with a different signing certificate.

## Official signing

Keep the original signing keystore offline and **out of GitHub**. Reuse it for official release builds, and verify the APK signature, version and manifest before posting an official download. Share a SHA-256 hash. If the original key is lost, you cannot silently upgrade previously installed APKs using a newly signed package with the same application ID.

## Browser UI tests

`test-ui.cjs` runs simulated UI tests using Playwright/Chromium and does not prove hardware RGB or battery support. Install Playwright in a local development environment if needed, then run `node test-ui.cjs`; the test script may require an installed Chrome/Chromium binary.

## Release quality gates

- Static JavaScript syntax checks, Android Debug build, emulator smoke test.
- Physical tests on multiple controller brands/modes, over Bluetooth and USB.
- Confirm package ID, permissions, signing key, version code, localized notifications and background behavior.
- Verify external GitHub/Discord links and the privacy/credits wording.
- Label physical validation honestly. In this initial experimental publication, signed APKs and checksums are provided in the downloads directory; physical testing is still pending.
