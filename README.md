# MK1300 V2 RGB Controller — Android source project

This is a **native Android USB-host source project**, not a prebuilt APK. It is a conservative RGB-only prototype based on the public reverse-engineered MK1300 V2 HID lighting protocol.

## What's included

- USB scan for vendor ID `0x36AE` (does not hard-code one product ID because public reports disagree between `0xFE9C` and `0xFEAD`).
- Checks for the vendor HID Usage Page `0xFF00` / Usage `0x02` before enabling writes.
- RGB presets and a custom HEX colour.
- Tap a key in the 60% layout to colour one key, or apply one colour to mapped physical keys.
- Sends only the documented RGB output-report shape (`0x06` device command + per-key RGB subcommand `20`).

## Deliberate safety limits

- No firmware/bootloader command (`0x55`).
- No factory-reset command.
- No arbitrary HID packet editor.
- No macro recording, key remapping or firmware flashing.

## Build using only an Android phone

You do not need Android Studio or a PC. You do need internet access and a GitHub account. The included GitHub Actions workflow compiles this project on GitHub's cloud runner.

1. Create a **private** repository at https://github.com/new.
2. Download this project ZIP from the ChatGPT conversation and upload the ZIP file itself to the repository root. Keep its name exactly `MK1300V2_RGB_Android_Project.zip`.
3. In the GitHub repository, choose **Add file → Create new file**.
4. For the filename, enter `.github/workflows/build-apk.yml`.
5. Copy the workflow YAML from the separate `build-apk.yml` file supplied with this project, paste it into the editor, and commit the file to the `main` branch.
6. Open the repository's **Actions** tab, open **Build MK1300 V2 Android APK**, and wait for the run to finish successfully.
7. Open the completed run and download the artifact named `MK1300V2-RGB-debug-APK`. Extract the downloaded artifact ZIP on your phone; it contains `app-debug.apk`.
8. Install the APK on your phone. Android may ask you to allow installation from the browser or file manager you used.

If the build fails, open the failed Actions run and share the error log. Do not install an APK from an unrelated source.

## Important compatibility notes

- Android must support USB host/OTG. The app uses Android's USB Host API directly and does not depend on browser WebHID.
- The exact keyboard revision has not been confirmed on physical hardware. One public implementation reports PID `0xFE9C`; an OpenRGB device request reports `0xFEAD`. The app scans by VID and checks the HID usage collection instead of assuming one PID.
- This source has not been compiled or tested against your physical keyboard. USB descriptor checks or output transport may need adjustment for your revision.
- RGB protocol reference: https://github.com/kicktroll/mk1300v2_RGB (Apache-2.0 project).
- Official driver page: https://antesports.com/pages/downloads
