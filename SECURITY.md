# Security policy

## Supported release

| Version | Security maintenance |
| --- | --- |
| 1.0.x | Best effort |
| Earlier private PadStudio builds | Not supported |

## Reporting a vulnerability

Please **do not publish credentials, private data or exploitable vulnerabilities in public Issues**. Contact the maintainer via GitHub's **Report a vulnerability** / Private Vulnerability Reporting feature if enabled for the repository. If it is not enabled, open a non-sensitive issue requesting a private contact channel; do not include exploit details.

Include Android version, device model, controller transport (USB/Bluetooth), reproducible steps and expected/actual behavior. Do not attach personal tokens, other people's data, or private debug logs.

## Threat model and boundaries

The application does not require root, does not inject HID events into other apps, does not request INTERNET permission, and does not disable Play Protect. Android usage access/accessibility are optional and potentially sensitive; only grant them when needed and when you trust the APK source. No guarantee of safety is implied by a successful compilation.

Never upload signing keys, upload keystores, `local.properties`, or private tokens. See [.gitignore](.gitignore).
