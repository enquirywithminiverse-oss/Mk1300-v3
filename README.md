# MiNiverse MK1300 V2 Control Center — Android source project

A native Android USB-host controller for the Ant Esports MK1300 V2, based on the public community-reversed HID lighting protocol.

## Implemented in this source

- USB scan by vendor ID 0x36AE and verification of HID Usage Page 0xFF00 / Usage 0x02.
- Android UsbRequest handling for interrupt endpoints; bulk and HID SET_REPORT fallback are also supported.
- 61-key per-key RGB painting with HEX colours and presets.
- Faster all-key RGB updates using documented 56-byte matrix chunks.
- Hardware lighting modes: Off, Static, Breath, Swing, Spin, Stream, Bloom, UDWave, Cross, Rain, Meteor, Trigger Spread, Trigger Spread Reverse, Trigger Single, Sudoku, Tide and UserLight modes 16 / 20.
- Hardware effect speed, brightness, rainbow/multi-colour and custom HSV colour settings.
- Read-only keyboard and lighting diagnostics.

## Safety limits

- No firmware or bootloader flashing.
- No factory reset.
- No arbitrary HID packet editor.
- No macro recording or key remapping.
- Hardware settings are changed only through the documented RGB configuration flow. Firmware, reset and unrelated command families are not exposed.

## Compatibility and testing

- Android USB host / OTG is required. Minimum Android API level: 26.
- The app scans by VID and validates the vendor HID collection instead of assuming a single PID; public device reports differ between 0xFE9C and 0xFEAD.
- A source build verifies compilation only. It cannot verify that an individual keyboard revision accepts each report; physical keyboard testing is still required.
- A successful USB transfer or device acknowledgement is not proof that the LEDs visibly changed. Confirm each lighting feature on the keyboard.
- Read/configuration functions require an input-report endpoint on the selected vendor interface. If that endpoint is absent or does not respond, those controls report failure without writing settings.
- Protocol reference: Yash (@kickTROLL), https://github.com/kicktroll/mk1300v2_RGB. Its Apache 2.0 licence is included at THIRD_PARTY_LICENSES/kicktroll-mk1300v2_RGB-LICENSE.txt.

## Build

The workflow at .github/workflows/build-apk.yml builds a debug APK with Gradle and uploads it as the MK1300-RGB-APK Actions artifact. Open the latest successful run in the repository Actions tab, download the artifact ZIP, extract it, and install app-debug.apk on Android.

Official Ant Esports support page: https://antesports.com/pages/downloads
