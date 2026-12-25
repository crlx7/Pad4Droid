# Credits and technical references

Pad4Droid was conceptualized and created by **corollax7** (`crlx7` on GitHub), with development assistance from **ChatGPT by OpenAI**.

## Technologies used

- Java and Android SDK for the application, input events, local lighting APIs, background service and battery interfaces.
- HTML, CSS and JavaScript for the local Android WebView interface.
- The app icon was created specifically for Pad4Droid using original vector artwork.
- Interface click sounds are synthesized locally with Web Audio rather than sampled third-party music or sound assets.

## Reference projects (not incorporated)

- Android Developers: https://developer.android.com/
- SDL by the SDL community: https://github.com/libsdl-org/SDL
- Linux HID drivers and kernel community: https://github.com/torvalds/linux (especially `drivers/hid/hid-playstation.c` and `drivers/input/joystick/xpad.c`)
- Bluetooth SIG Battery Service specification: https://www.bluetooth.com/specifications/specs/battery-service-1-1/

The references above were consulted for background knowledge and interoperability; **this repository does not vendor their source code**. If any third-party code or assets are introduced in future, the actual source license, author attribution and relevant NOTICE information must be added before release.

Controller names and logos belong to their respective owners. Pad4Droid is not affiliated with or endorsed by them.
