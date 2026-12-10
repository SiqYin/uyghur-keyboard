# Uyghur Keyboard

A clean-room Uyghur input method for Android: traditional Uyghur (UEY, Arabic script) and Latin Uyghur (ULY), with no ads, no tracking, and no third-party SDKs.

## What it does

- **UEY keyboard**: 30-key traditional layout, independent from QWERTY.
- **ULY keyboard**: 26-key QWERTY with `ë / ö / ü`, a separate keyboard.
- **Fast Uyghur**: the eight vowel keys commit their hamza forms (`ۇ → ئۇ`, `ا → ئا`, …). Toggle in settings.
- **Shaping**: text is committed as standard Unicode; Arabic joining is rendered by the system (HarfBuzz + an Arabic-capable font). No ZWJ/ZWNJ is injected.
- Symbol and number pages, long-press popups, repeating delete.
- Themes (light / dark / eyecare), vibration, key sound, default layout.

## What it does not do

Ads, analytics, accounts, live streaming, payments, push, cloud input, voice, translation, screen OCR, accessibility, contacts, call logs, location, device identifiers.

## Permissions

`android.permission.VIBRATE` only.

## Build

GitHub Actions (`.github/workflows/android.yml`): ubuntu + JDK 17 + Gradle 8.9 + Android SDK 34.

```bash
gradle assembleDebug
```

## Status

Work in progress. The keyboard layouts are derived from structural analysis of an existing IME; the implementation is written from scratch and contains no copied code, fonts, dictionaries or image assets.

See `SPEC.md` for the layout tables and behavior.