# Troubleshooting

## RGB LED displays a wrong color, flashes or stops responding

Some drivers or controllers do not interpret RGB/brightness commands consistently. They may keep a prior shade, flicker, turn the LED off or even disconnect when a lighting animation reaches an unsupported intensity.

1. Select a **Steady** (non-animated) color and resend.
2. Disable full physical LED-off frames, select the compatible/antiflash mode and reduce command frequency.
3. Stop background automation temporarily to avoid two rapid color changes.
4. Turn the controller off, then on, and reconnect it by Bluetooth/USB.
5. If the controller still behaves abnormally, stop all lighting effects and do not keep sending commands.

On some DualShock 4 units, the 'white' light has a slightly blue cast and orange appears yellow. Device-specific calibration is not guaranteed. The app cannot directly read a physical LED's color.

## Foreground application rules do not trigger

- Enable the optional background monitor.
- Grant Usage Access via Android Special app access. Select the actual installed app from the list.
- Check whether the color rule **test button** works. A test success only verifies applying a light command, not detecting an app transition.
- If needed, enable the optional Accessibility fallback after reviewing the privacy and permission documentation.
- Some manufacturers stop background services aggressively; do not assume unrestricted execution is possible.

## Battery shows 'unavailable'

The Android input/Bluetooth driver or the controller may not report an accessible level. DualShock 4 Bluetooth Classic frequently does not expose a usable Battery Service characteristic; the app cannot reconstruct a real percentage from a missing value.

## Controller cannot be detected

Try re-pairing or a USB data cable/OTG adapter; confirm the controller works in Android Settings or another input-testing application. Some adapters are input-only and expose no light/battery features.

## Touchpad or headset output does not work

Only works if Android provides usable touch/mouse or audio routing for the connected controller. Pad4Droid cannot load a missing kernel driver or force PlayStation-only audio routing.

## App does not update over beta

The APK must use the original release signing certificate. A debug build or a different keystore cannot upgrade the installed beta. Do not publish the private key or commit it to the repository.

## Stop and exit

Open Settings → Exit app → Stop and exit to stop the foreground monitor, LED effects and tests, remove the notification and close the task while preserving profiles. Android may retain a cached process. For a system-level force stop, use Open app info → Force stop. If enabled, the optional accessibility service is disabled on Stop and exit; re-enable it manually if you need that feature again.

## Sending a diagnostic log

In Settings → Diagnostics and logs, enable recording before reproducing the problem. Tap View logs to review the output. Save log (.txt) opens Android's file picker; choose Downloads or another location. Share log opens Android's share sheet—select Discord if installed, or attach the saved TXT file in the project server. Clear logs deletes the journal; exported copies are not deleted. No log is uploaded automatically. Include the controller model and a brief description of what happened separately if needed.
