# Lucien Keyboard

Liquid-glass Android keyboard for OnePlus Ace 6T.

## Version 0.12.0 — full-size offline Pinyin dictionary

- Bundles 65,125 weighted pronunciation rows from the Apache-2.0 Android Pinyin IME / Rime pinyin-simp dictionary (16,472 distinct single characters).
- Complete Pinyin syllables use exact frequency-ranked characters before any phrase, e.g. `ni` → 你, `da` → 打, `nv` → 女, `lv` → 率/绿/吕, `min` → 民/敏/闵/闽/珉.
- Exact phrases such as `xihuanni` → 喜欢你 remain supported; simple continuous syllable/word segmentation helps when a full phrase is not listed.
- Full exact candidate lists can be swiped horizontally, with additional batches rendered on demand. The lexicon loads off the UI thread.
- Adds automated regression tests for coverage, ranking, and ü/v aliases.

Dictionary source: [Rime pinyin-simp](https://github.com/rime/rime-pinyin-simp), derived from Android Pinyin IME. The original data, Apache-2.0 license, and attribution are bundled in the app assets.

## Version 0.11.1 — language synchronization hotfix

- Android's selected input-method subtype now determines the active input language, candidate engine and spacebar label.
- Long-press space opens the Android input-method picker; select Lucien Keyboard's English, French or Chinese subtype. The settings screen uses the same picker.
- Backspace clears the final Pinyin composing letter.

## Version 0.11.0 — input experience overhaul

- Short-press the language-labeled spacebar to insert a real space.
- Long-press the spacebar to choose English, French or Simplified Chinese Pinyin.
- Simplified floating controls: removed the extra floating arrow button and the diagonal resize arrow from the handle. Floating mode remains configurable in Settings; pinch resizing remains available.
- Candidate suggestions use a horizontally scrollable row.
- Chinese Pinyin has an expanded offline phrase lexicon for common whole-word and conversational phrase candidates, including continuous input such as `xihuanni` → `喜欢你`.
- Keeps emoji, numbers, punctuation, enter, delete and existing Liquid Glass styling.
- English and French offline word suggestions and local word-frequency learning remain available.

## Chinese input scope

This release includes a substantially broader offline lexicon and basic continuous Pinyin segmentation. It is still not a Gboard-equivalent engine: advanced sentence/context ranking, fuzzy matching, Chinese personal frequency learning, cloud sync, swipe input and voice input are not included. A full Rime/librime integration is a possible later engineering milestone because it requires native Android/NDK/JNI integration and bundled runtime dependencies.

## Privacy

Learned English/French word frequencies are stored locally in app-private preferences. The bundled Pinyin lexicon is offline. No network permission or remote dictionary service is used.

## Build and download

GitHub Actions builds a debug APK on pushes to `main`.

Open **Actions → Build Lucien Keyboard APK → latest successful run → Artifacts → Lucien-Keyboard-0.12-APK**.

Install the APK on Android, then enable and select Lucien Keyboard in system input settings.

## Notes

This is a debug build, not a Play Store release. Floating placement and gesture behavior must be verified on the target device because Android IME window sizing and clipping can vary by manufacturer.
