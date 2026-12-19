# Lucien Keyboard

Liquid-glass Android keyboard for OnePlus Ace 6T.

## Version 0.9.0

- Fixed and floating keyboard modes with a unified single-surface glass treatment.
- Floating keyboard drag handle and two-finger scaling (gesture area: top handle).
- Offline English word suggestions and local word-frequency learning.
- Personal word counts stay in the app's private preferences; no network permission is used.
- Adjustable glass opacity, key opacity, key radius, keyboard width/height and haptics.
- Long-press backspace repeat.

## Build

GitHub Actions builds a debug APK on every push to `main`.

Open **Actions → Build Lucien Keyboard APK → latest successful run → Artifacts → Lucien-Keyboard-0.9-APK**.

Install the APK on Android and enable/select Lucien Keyboard in system input settings.

## Notes

This is a debug build, not a Play Store release. Floating placement and gesture behavior must be verified on the target device because Android IME window sizing and clipping can vary by manufacturer.
