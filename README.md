<p align="center">
  <img src="docs/logo_circle_512.png" width="160" alt="Anar Keyboard logo">
</p>

<h1 align="center">Anar Keyboard</h1>
<p align="center"><b>阿那礼输入法</b> · A clean Uyghur input method for Android</p>

<p align="center">
<b>English</b> ·
<a href="README.zh-CN.md">简体中文</a> ·
<a href="README.zh-TW.md">繁體中文</a> ·
<a href="README.ja.md">日本語</a> ·
<a href="README.ug.md">ئۇيغۇرچە</a>
</p>

---

> **Origin of the Name**: “**Anar**” (阿那礼 / ئانار / アナール) means **pomegranate** in Uyghur. Both this keyboard and its sister project [Anar Uyghur-Chinese Dictionary](https://github.com/SiqYin/anar-dictionary) carry this name to symbolize that **“China’s 56 ethnic groups are held tightly together like pomegranate seeds.”**

Anar Keyboard is a lightweight, privacy-first Uyghur input method for Android featuring **Material You** design with fluid spring animations and full ecosystem integration with **Anar Dictionary**. It supports both writing systems — traditional Uyghur (UEY, Arabic script) and Latin Uyghur (ULY) — as two independent keyboards. No ads, no analytics, no accounts, no cloud typing.

## Anar Ecosystem (Sister Project)

- **[Anar Uyghur-Chinese Dictionary (`SiqYin/anar-dictionary`)](https://github.com/SiqYin/anar-dictionary)** · [Latest Release APK](https://github.com/SiqYin/anar-dictionary/releases/latest) — Offline bidirectional Uyghur–Chinese–English dictionary (`713,628` entries), color-coded morphology & inflection tables, UEY ⇄ ULY script converter, and Index-Translate powered translation. Both apps share the exact same pomegranate crimson + golden star logo, Material You design language, and **231,700-word / 77,000-phrase** offline lexicon.

## What's New in v2.2.1

- **Grammatical Suffix Suggestions (UEY & ULY)**: Predicted suffixes appear in the candidate bar alongside normal word candidates — marked with a leading hyphen (`-qi` in ULY, RTL `-قى` in UEY), while ordinary word candidates never start with `-`.
- **Inflect committed words on screen**: After a base word is committed (e.g. `bulaq` on screen), tap a suffix candidate to transform it in place (`bulaq` → `buliqi`), preserving spaces and sentence-initial capitalization. Suffixes can also be picked while typing and chained together.
- **Uyghur morphophonology**: Vowel & rounding harmony, consonant devoicing, dative/locative allomorphs, stem vowel weakening (`bulaq` + `-qi` → `buliqi`), and ranking backed by the 231,700-word dictionary across case, plural, possessive, derivational and verbal suffixes.
- **Toggle & tests**: New five-language “Suffix Suggestions / 语法尾缀联想” setting (on by default), plus JUnit suites run in CI before every signed build.
- Signed with the same permanent release key as `2.0.2`–`2.2.0` (in-place upgrade), keeping the ~8 MB ultra-slim APK with optional KenLM download.

## What's New in v2.1.0

- **Unified Anar Logo**: Exact same pomegranate red (`#EE1C25`) + white `ئانار` + downward golden star icon and circular README logos as Anar Dictionary.
- **Full Anar Dictionary Lexicon & Phrase Prediction**: Merged **231,700** single words (`+93,628` new words from `entries`, `lexicon`, and `lexicon_variants`) plus **77,000** bigram/trigram continuation rules (`ug_phrases.txt`) from `340,275` deduplicated multi-word idioms, collocations, and examples — blended seamlessly with **KenLM** neural character-level prediction and contextual prefix boosting.
- **Material You Expressive UI & Animations**: Adopted Anar Dictionary’s Pomegranate Crimson + Warm Parchment palette (with Android 12+ wallpaper Dynamic Color toggle), 4-option bouncy `PillSegmentedToggle`, spring-scaled sliders/buttons, staggered card entrance, smooth toolbar crossfade, panel `Fade + ChangeBounds` transitions, soft pill keys, tactile key press inset, and animated key preview bubbles.
- **Ecosystem Linkage**: In-app **Anar Ecosystem** card inside Settings to launch or download Anar Dictionary directly.

## Features

- **UEY keyboard** — 30-key traditional layout, independent from QWERTY:
  `چ ۋ ې ر ت ي ۇ ڭ و پ ژ` / `ھ س د ا ە ى ق ك ل ف گ` / `ز ش غ ۈ ب ن م خ ج ۆ`
- **ULY keyboard** — 26-key QWERTY with `ë ö ü`, a separate keyboard that commits Latin letters directly.
- **UEY / ULY switch** — one key, remembers nothing across sessions by design; the default layout is configurable.
- **Fast Uyghur** — the eight vowel keys commit their hamza forms (`ې→ئې`, `ۇ→ئۇ`, `و→ئو`, `ا→ئا`, `ە→ئە`, `ى→ئى`, `ۈ→ئۈ`, `ۆ→ئۆ`). Toggle in Settings.
- **Punctuation panel** — the `،` key on the bottom-left of the UEY keyboard opens the punctuation page.
- **Bottom-row keys** — `،` on the left, `ئ` immediately to the right of the space bar.
- **12 UKIJ fonts** — choose the typeface used on the keyboard from Settings.
- **Themes** — light, dark and eyecare palettes; vibration and key sound are optional.
- **Standard Unicode** — letters are committed as base Unicode; Arabic joining is rendered by the system (HarfBuzz + font). No zero-width joiners are injected.

## Not included

Ads, analytics, accounts, live streaming, payments, push notifications, cloud input, voice,
translation, screen OCR, accessibility services, contacts, call logs, location, device identifiers,
and any third-party SDK.

## Permissions

`android.permission.VIBRATE` (haptics), `android.permission.INTERNET` (only for user-initiated app update checks and optional KenLM model downloads — never cloud typing), and `android.permission.POST_NOTIFICATIONS` (optional update notifications).

## Install

Download the latest APK from the [Releases page](https://github.com/SiqYin/uyghur-keyboard/releases/latest),
install it, then enable **Anar Keyboard** in the system input method settings.

## Build

The project builds with GitHub Actions (`.github/workflows/android.yml`): Ubuntu, JDK 17,
Gradle 8.9 and Android SDK 34.

```bash
gradle assembleDebug
```

## Fonts

The keyboard ships the UKIJ typeface collection by the Uyghur Computer Science Association,
distributed free under the SIL Open Font License and LGPL. See
[`app/src/main/assets/fonts/UKIJ-LICENSE.md`](app/src/main/assets/fonts/UKIJ-LICENSE.md).
ALKATIP and other commercial fonts are not included.

## New in 1.0.1

- **Word suggestions** — a bundled 60,000-word frequency list, shared by UEY and ULY.
- **Correction** — edit-distance suggestions when a word is misspelled.
- **Auto-space** — a space is added automatically between words; punctuation drops a pending space; a second space press inserts a real one.
- **Auto-capitalization** — the first letter of a sentence is capitalized on the Latin and Western keyboards.
- **Western keyboards** — English QWERTY and French AZERTY.
- **ZWNJ key** — zero-width non-joiner on the symbol page, to separate two letters.
- **Uyghur punctuation** — `، ؛ ؟ ۔` on the symbol page.

## Status

Core input, layouts, suggestions, correction, auto-space, capitalization, punctuation and font selection are implemented.