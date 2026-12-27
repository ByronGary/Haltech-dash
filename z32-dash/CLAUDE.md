# Z32 Dash: project context

Handoff from a Claude chat session (Oct to Dec 2026). This is a written summary of what was
decided, found and built, not a transcript. Treat anything marked "not verified" as open.

## Goal

A listen-only Android dash app that replaces RealDash. It reads the Haltech CAN broadcast
through a USB adapter and shows it on the car's head unit.

- Owner: Byron. Comfortable with infrastructure and code; new to Android.
- Current stage: display only. Logging, peaks and alerts come later.
- The repo is this folder. Byron is setting up the GitHub remote himself.

## The car and hardware

- 1991 Nissan 300ZX twin turbo (Z32). ID1050x injectors, flex fuel, R35 coils, 2860 gen 2
  turbos, 3" downpipes into 3.5" exhaust, dual intake, oversized oil cooler.
- ECU: Haltech Elite 2500, tuned in Haltech NSP.
- Head unit: Atoto S8 Gen 2, Android 10 (API 29). Developer mode / ADB was not found on it;
  APKs go on by USB stick for now.
- Adapter: Waveshare USB-CAN-A. CH340 serial chip, USB ID 0x1A86:0x7523 (6790/29987),
  2,000,000 baud serial, powered from the head unit's USB.
- Wiring: adapter is on the Haltech CAN bus via the 4-wire CAN cable at a WB2 wideband
  box. The CAN power wire is unused.

## CAN facts (verified against the car)

- Haltech CAN broadcast v2/v3 on the Aux CAN port, "Generic Dash" selected in NSP.
- 1 Mbit/s, 11-bit IDs, big-endian 16-bit values.
- Pressures are 0.1 kPa ABSOLUTE. Gauge psi = (raw * 0.1 - 101.3) * 0.145038.
- Temperatures are 0.1 K.
- About 1,240 frames/s, 66 distinct IDs in the capture.
- Reference capture: `app/src/main/assets/capture.csv`, 57,159 frames, 46 s at hot idle,
  recorded by RealDash's CAN monitor on the head unit (22 Oct 2026).

Channels the app decodes (frame, byte offset, scale):

| Channel | Frame | Bytes | Conversion |
|---|---|---|---|
| RPM | 0x360 | 0-1 | raw |
| MAP | 0x360 | 2-3 | raw * 0.1 kPa abs |
| Throttle | 0x360 | 4-5 | raw * 0.1 % |
| Fuel pressure | 0x361 | 0-1 | gauge psi |
| Oil pressure | 0x361 | 2-3 | gauge psi |
| Injector duty | 0x362 | 0-1 | raw * 0.1 % |
| Ignition angle | 0x362 | 4-5 | signed raw * 0.1 deg |
| Lambda 1 / 2 | 0x368 | 0-1 / 2-3 | raw * 0.001 |
| Knock level | 0x36A | 0-1 | raw * 0.01 dB |
| Vehicle speed | 0x370 | 0-1 | raw * 0.1 km/h |
| Battery | 0x372 | 0-1 | raw * 0.1 V |
| Coolant / intake air | 0x3E0 | 0-1 / 2-3 | 0.1 K |
| Ethanol % | 0x3E1 | 4-5 | raw * 0.1 |
| Target lambda | 0x3E9 | 4-5 | raw * 0.001 |
| Gear | 0x470 | 7 | 0 = neutral |
| Fuel pressure differential | 0x471 | 0-1 | raw * 0.1 kPa |

Expected hot-idle values, matching NSP: 917 rpm, 40 kPa MAP (-8.9 psi), 36.1 psi fuel,
45.4 psi differential, 24.3 psi oil, 13.9 deg timing, 176 F coolant, 17 % ethanol (October
fuel; 9-10 % in November).

Not available from this car: EGT, oil temperature (channel reads a constant -40 C, sensor
not wired), fuel level, trans temp. Gear read 0 in every capture; Byron is enabling gear on
the Haltech side. Boost control is off (overboost cut only, 239 kPa), so boost target is 0.

## Adapter serial protocol

From Waveshare's published protocol definition; not yet tested against the real adapter
from this app.

- Variable-length frame: `0xAA`, type, ID (2 bytes standard / 4 extended, low byte first),
  data[dlc], `0x55`. Type = `0xC0 | ext<<5 | remote<<4 | dlc`.
- Setup command, 20 bytes: `AA 55 12 <speed> <frame type> <filter x4> <mask x4> <mode> 01
  00 00 00 00 <checksum>`. Speed 0x01 = 1 Mbit. Frame type 0x01 = standard. Mode 0x00
  normal, 0x02 silent. Checksum = low byte of the sum of bytes 2 to 18.
- The app sends: `aa 55 12 01 01 00 00 00 00 00 00 00 00 00 01 00 00 00 00 15`.

## State of the code (v0.1)

Verified on 26 Dec 2026 (WSL, command line, no Android Studio):
- The whole project compiles with no source changes. `./gradlew assembleDebug` produces
  `app/build/outputs/apk/debug/app-debug.apk`. The versions below all resolve.
- `CoreTest` passes through Gradle (decoder, parser, setup command checksum).
- `LayoutScreenshotTest` renders the real `DashApp` on the JVM (Robolectric + Roborazzi) at
  1024x600 and 1280x720, taps the status text through car -> demo -> replay and taps each
  tab. PNGs land in `app/build/outputs/screenshots/`. Replay values are asserted against
  the NSP hot-idle numbers. Nothing clipped or overlapping at either size.
- `UsbCanSourceTest` drives the USB read loop (`UsbCanSource.pump`) with a fake serial port
  playing all 57,159 capture frames in 32-byte, 4096-byte and 1-byte reads, then failing
  like an unplug. Checks: 2,000,000 baud 8N1, the only write is the 20-byte setup command,
  status goes WAITING FOR ECU -> LIVE, every frame decoded, port closed after the failure.
  Parser plus decoder run at over 500,000 frames/s on a laptop (bus is 1,240).
- `MainActivityTest` (API 29): keep-screen-on set, stop/start cycles, mode survives a sleep.
- Adapter protocol cross-checked against two independent implementations (kobolt/usb-can
  `canusb.c` and python-can's seeedstudio driver): setup command, 2,000,000 baud, checksum
  and frame format match byte for byte.
- Lint: 0 errors. APK verifies with the v2 signature for API 29 and carries ARM libraries.
- Android 10 emulator at 1024x600, 160 dpi (x86_64, in Docker): installs, cold start
  1.5 s, all three tabs and all three modes by touch, sleep/wake and home/return come back
  to the dash, registered for USB_DEVICE_ATTACHED. 120 s replay soak: no crash, 3,091
  frames, median frame 5 ms, 99th 22 ms, 1.6 % janky, about 25 % of one (desktop) core,
  memory not growing. Android shows a one-time "Viewing full screen" hint on first launch;
  tap GOT IT.

On the car (27 Dec 2026, Byron's photo): the app reads LIVE through the real adapter on the
Atoto while driving (2,269 rpm, 44 mph, 61 % ethanol). So USB discovery, permission, the
CH340 driver and the setup command work. Two problems seen there, both changed afterwards
and NOT yet re-checked on the head unit:
- The Atoto keeps its top bar (back/home/recents, clock) and it covered the first row. The
  window is no longer edge to edge, so content lays out below any bar that stays; the theme
  sets `windowFullscreen` and the bars are re-hidden on every focus gain.
- The unlabeled rpm number on MAIN was confusing. MAIN's centre now labels GEAR and RPM,
  and the boost readout sits in the gap at the bottom of the arc.

Boost limit: boost control is off, the overboost cut is used as the target and tracked by
MAP. The cut depends on the flex fuel sensor (Byron confirmed 27 Dec 2026). `core/Tune.java`
holds the table read from the 15 Nov 2026 map: 20 psi up to 40 % ethanol, then 21, 22, 23
at 50, 60, 70 % and 25 psi from 80 %, interpolated. The BOOST arc, BOOST tile, MAP tile and
the TARGET number on MAIN all follow the live ethanol reading; with no ethanol reading they
use 20 psi. Re-read the table from NSP if the tune changes.

Fuel warning (27 Dec 2026): a full-screen red FUEL PRESSURE LOW shows over every tab when
fuel differential is below 35 psi at 0 psi boost or more for 150 ms (`core/FuelAlarm.java`,
levels in `core/Tune.java`). Decel drops do not trigger it. It holds 3 s after recovery,
shows the lowest value seen, and a tap hides it until that event ends. DEMO DATA drops the
differential to 28 psi late in the 4th gear pull so it can be seen. Checked by unit tests,
a rendered screenshot and on the emulator; not yet seen on the head unit.

Still NOT verified:
- Throughput at full bus rate on the Atoto's ARM CPU (no frame counter on screen yet).
- Whether the adapter keeps its configuration or needs the setup command after each
  power-up, and how Atoto's own sleep handling treats the app.

Build setup:
- AGP 8.5.2, Kotlin 2.0.20, Compose BOM 2024.09.02, Gradle 8.7 (wrapper is in the repo),
  compileSdk 34, minSdk 29, `com.github.mik3y:usb-serial-for-android:3.8.1` via JitPack.
  Test only: Robolectric 4.13, Roborazzi 1.26.0.
- Toolchain on Byron's WSL machine is not on PATH: JDK 17 in `~/.jdks/jdk-17*`, Android SDK
  in `~/Android/Sdk` (`local.properties` points at it). Build with
  `JAVA_HOME=$(ls -d ~/.jdks/jdk-17*) ./gradlew assembleDebug testDebugUnitTest`.
- Browser demo: with the emulator running, `tools/emulator/view.py` serves its screen at
  http://localhost:8765 and turns clicks into taps (about 2 frames/s).
- Emulator: `/dev/kvm` needs the `kvm` group, so it runs in Docker: `tools/emulator/run.sh`
  (AVD "atoto": system-images;android-29;default;x86_64, config.ini set to 1024x600, 160).
- The capture's ethanol reading flickers between 16 and 17 %.

Design decisions:
- Listen-only. The app never transmits CAN frames. Adapter runs in normal mode (as it did
  under RealDash); `UsbCanSource.SILENT_MODE` switches to silent.
- No Material dependency: Compose foundation + ui only, platform theme.
- All sizes derive from `u` = 1 % of screen height, so layouts scale to the head unit.
- UI polls a snapshot of `DashState` every 33 ms. A channel quiet for 2 s shows `--`.
- Three layouts on bottom tabs: MAIN (boost arc, gear, rpm, speed, 8 tiles), RACE (rpm bar,
  big gear and speed, 6 tiles), GAUGES (rpm bar, 12 tiles).
- Tapping the status text cycles the source: car (USB), DEMO DATA (synthetic pull through
  four gears, built as real Haltech frames), REPLAY (the capture asset, looped).
- AFR shown as lambda * 14.7 regardless of ethanol.

## Next steps

1. Done: compiles.
2. Done by JVM screenshots, not an emulator: three layouts at 1024x600 and 1280x720.
3. Bench test on the head unit with the adapter: confirm frames arrive at full bus rate,
   USB permission sticks, and it reconnects after the head unit sleeps.
4. Later: PEAKS tab (Byron's reference screenshots had one), CSV logging, fuel pressure
   differential alert, per-bank AFR side by side, auto-start with the head unit.

Open risks: CH340 throughput at ~1,240 frames/s on Android; Atoto killing or delaying apps
on wake; USB permission prompts; no ADB on the head unit.

## Background from the same session

RealDash history (why this project exists):
- RealDash showed wrong MAP and fuel pressure (fuel read the raw 3520). Every pressure in
  the XML carried `units="kPA"`, which is not a documented RealDash unit. Best explanation,
  never confirmed in RealDash. A corrected `haltech_v3_can_z32.xml` exists outside this repo.
- The original XML also has `writeInterval="100"` on frames 0x2C0/0x2C2/0x2C4 (RealDash
  would transmit onto the bus) and spark advance defined twice (0x362 and 0x3EB).

Findings from the 15 Nov 2026 drive log (NSP logs 1821 to 1824, 9-10 % ethanol), relevant to
what the dash should warn about:
- Fuel rail pressure drops from about 34 psi to 2-3 psi on every decel cut (41 times in
  15 min), matching the pump-off reading. Battery voltage steps at the same instants, so the
  pump looks like it is switching off. Cause, per Byron (27 Dec 2026): the connector at the
  fuel pump hat for the PRIMARY pump keeps working loose and that pump stops, consistently.
  The aux pump (NSP: Aux Pump 1, Load & RPM trigger, 2000 rpm / load 7.0 in the Feb 2026
  map) then drops out on decel and nothing is pumping. His workaround is running the aux
  pump full time until the connector is fixed, so the car may be on one pump under boost. The app's FUEL DIFF tile (warns below 35 psi) will go red on decel
  until this is fixed.
- Only decel fuel cuts occurred (33). No limiter, protection or overboost cuts.
- Bank 1 reads lean at low exhaust flow (lambda 1.31 vs 0.93 on closed throttle; +7.6 %
  trim at idle vs -3.1 %). Banks agree under boost. Suspect an exhaust leak ahead of the
  bank 1 wideband.
- Warm-up runs rich below 50 C; idle holds 977 rpm against an 850 target; one near-stall to
  587 rpm.
- Peak 191 kPa (13.1 psi), 4,862 rpm, 34 % injector duty. Fuel differential sags from
  45.1 psi at idle to about 40 psi at peak boost.
- Oil pressure healthy: 28-38 psi hot idle, 70 psi above 3,500 rpm.

## Working preferences

- Byron wants results first and short explanations. Say plainly what was and was not tested.
- Units he reads: psi, F, mph, AFR.
