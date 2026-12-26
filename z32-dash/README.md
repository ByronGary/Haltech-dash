# Z32 Dash

A listen-only Android dash for the 300ZX: Haltech Elite 2500 CAN broadcast, read through a
Waveshare USB-CAN-A, shown on the Atoto S8 Gen 2 (Android 10).

## Status

Version 0.1, display only.

- The decoder and the adapter's serial parser were run against the 57,159-frame capture from
  the car (`app/src/main/assets/capture.csv`). Every frame parsed and the values match NSP.
- The app builds (`app-debug.apk`) and the three layouts have been rendered at 1024x600 and
  1280x720 in demo and replay by `LayoutScreenshotTest`. It has **not run on a device yet**:
  the USB adapter code is untested against the real adapter.

## Layouts

Tap the buttons along the bottom.

| Tab | Shows |
|---|---|
| MAIN | Boost arc with gear, rpm and speed; AFR, oil pressure, fuel pressure, intake air, boost, coolant, ethanol, battery |
| RACE | Rpm bar, large gear and speed; boost, AFR, fuel pressure, oil pressure, fuel differential, coolant |
| GAUGES | Rpm bar and 12 tiles: throttle, timing, injector duty, knock, MAP, AFR 2, target AFR, intake air, fuel differential, oil pressure, ethanol, battery |

A tile turns red past its warning level and shows `--` when its channel has been quiet for 2 s.

## Data source

Tap the status text at the bottom right to switch:

- **Car**: the USB adapter. Status reads NO ADAPTER, ALLOW USB, WAITING FOR ECU, then LIVE.
- **DEMO DATA**: a made-up pull through the gears, so every gauge moves.
- **REPLAY**: the recorded capture from the car (46 s at hot idle), looped.

## Build

Needs JDK 17 and the Android SDK (platform 34). Android Studio works too: open this folder.

    ./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
    ./gradlew testDebugUnitTest      # tests, plus PNGs in app/build/outputs/screenshots/

Copy the APK to the head unit on a USB stick and install it from the file manager.

## Where things are

| Path | What |
|---|---|
| `core/Channel.java` | Every displayed value: label, unit, bar range, warning levels |
| `core/HaltechDecoder.java` | CAN frame ID and bytes to real units |
| `core/WaveshareParser.java` | Adapter serial protocol, and the adapter setup command |
| `data/UsbCanSource.kt` | USB serial connection and reconnect loop |
| `data/DemoSource.kt`, `data/ReplaySource.kt` | Data without the car |
| `ui/DashApp.kt` | The three layouts and the tab bar |
| `ui/Widgets.kt` | Tile, rpm bar, boost arc, colours |

To add a gauge: add the channel in `Channel.java`, decode it in `HaltechDecoder.java`, then
put it in a layout list in `DashApp.kt`.

## Notes

- The app never transmits CAN frames. Its one write is the adapter's own setup command
  (1 Mbit/s, standard frames, normal mode).
- AFR is lambda x 14.7 on every blend.
- Pressures arrive as 0.1 kPa absolute; the dash shows gauge psi.
- Fuel differential warns below 35 psi, so it will go red during decel while the rail
  pressure drop found in the 15 Nov log is still there.
