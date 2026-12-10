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

Anar Keyboard is a lightweight Uyghur input method for Android. It supports both writing systems —
traditional Uyghur (UEY, Arabic script) and Latin Uyghur (ULY) — as two independent keyboards.
No ads, no analytics, no accounts, no network permission.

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

`android.permission.VIBRATE` only. The app has no network permission.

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