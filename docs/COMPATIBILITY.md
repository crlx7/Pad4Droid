# Controller compatibility matrix

This table describes **detection targets**, not guaranteed support for all hardware functions.

| Family | Android input | RGB control | Battery | Touchpad | Notes |
| --- | --- | --- | --- | --- | --- |
| PlayStation DualShock 4 | Driver-dependent | Driver-dependent | Driver-dependent | Driver-dependent | LED colors may differ from requested RGB; audio usually unavailable on Android |
| PlayStation DualSense | Driver-dependent | Driver-dependent | Driver-dependent | Driver-dependent | Native firmware capabilities require Android support |
| PlayStation 1/2/3 | Adapter/driver-dependent | Usually unavailable | Usually unavailable | Usually unavailable | USB/Bluetooth adapters may report generic IDs |
| Xbox 360/One/Series | Driver-dependent | Usually unavailable on standard controllers | Driver-dependent | N/A | Names and identifiers may overlap |
| Nintendo Switch / Pro / Joy-Con | Driver-dependent | Model-dependent | Driver-dependent | Usually N/A | Nintendo-style ABXY labels are platform-specific |
| 8BitDo, Flydigi, GameSir, GuliKit, HORI, PowerA etc. | Mode/driver-dependent | Model-dependent | Model-dependent | Model-dependent | XInput, DInput, Switch and other modes can change identification |
| Generic Bluetooth/USB | Driver-dependent | Driver-dependent | Driver-dependent | Driver-dependent | Vendor/product IDs are not a reliable authenticity check |

### Accuracy

- 'Battery unavailable' means **no trustworthy reading was returned**. 0% is valid only when a real source reports it.
- Trigger percentages reflect Android-axis resolution. Delivery time from Android events is **not full device-to-screen latency**.
- Physical LED hue depends on the hardware; the preview shows the requested command, not a measured physical color.
- A controller's label, VID/PID and Bluetooth name cannot reliably prove it is original. Model selection may be overridden manually.
