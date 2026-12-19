# Lucien Keyboard

Liquid-glass Android keyboard for OnePlus Ace 6T.

## Version 0.10.0 — multilingual foundation

- English and French offline word suggestions and on-device word-frequency learning.
- Simplified Chinese 26-key Pinyin input with an offline starter candidate lexicon.
- Candidate strip stays empty until the user begins typing; no default popular-word suggestions.
- Language can be changed in Settings or by tapping the spacebar language label.
- Number/symbol page and emoji page, with a dedicated emoji key.
- Keeps the existing Liquid Glass styling, floating mode, resize gestures and haptic settings.
- Learned words remain in app-private local preferences. No network permission or remote dictionary service is used.

## Important scope note

The Chinese Pinyin dictionary in this build is a compact starter lexicon, not yet a full-scale Gboard-equivalent dictionary. It supports basic 26-key composition and candidate selection; phrase prediction, tone/context ranking, broad vocabulary coverage, swipe input, cloud sync and voice input are not included yet. English/French suggestions are completion candidates, not full autocorrect.

## Build

GitHub Actions builds a debug APK on every push to `main`.

Open **Actions → Build Lucien Keyboard APK → latest successful run → Artifacts → Lucien-Keyboard-0.10-APK**.

Install the APK on Android and enable/select Lucien Keyboard in system input settings.

## Notes

This is a debug build, not a Play Store release. Floating placement and gesture behavior must be verified on the target device because Android IME window sizing and clipping can vary by manufacturer.
