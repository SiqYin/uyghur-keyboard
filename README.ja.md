<p align="center">
  <img src="docs/logo_circle_512.png" width="160" alt="Anar Keyboard logo">
</p>

<h1 align="center">アナールキーボード</h1>
<p align="center"><b>Anar Keyboard</b> · 軽量なウイグル語 Android キーボード</p>

<p align="center">
<a href="README.md">English</a> ·
<a href="README.zh-CN.md">简体中文</a> ·
<a href="README.zh-TW.md">繁體中文</a> ·
<b>日本語</b> ·
<a href="README.ug.md">ئۇيغۇرچە</a>
</p>

---

アナールキーボードは軽量なウイグル語入力メソッドです。伝統的なウイグル文字（UEY、アラビア文字）と
ラテン文字ウイグル語（ULY）の両方を、それぞれ独立したキーボードとして提供します。
広告・解析・アカウント・ネットワーク権限はありません。

## 機能

- **UEY キーボード** — QWERTY とは異なる 30 キーの伝統配列：
  `چ ۋ ې ر ت ي ۇ ڭ و پ ژ` / `ھ س د ا ە ى ق ك ل ف گ` / `ز ش غ ۈ ب ن م خ ج ۆ`
- **ULY キーボード** — `ë ö ü` を含む 26 キー QWERTY。ラテン文字をそのまま入力する独立キーボード。
- **UEY / ULY 切替** — ファンクション行の 1 キーで切替。既定のキーボードは設定で指定。
- **高速ウイグル入力** — 8 つの母音キーが語頭形（ハムザ付き）を入力
  （`ې→ئې`、`ۇ→ئۇ`、`و→ئو`、`ا→ئا`、`ە→ئە`、`ى→ئى`、`ۈ→ئۈ`、`ۆ→ئۆ`）。設定で無効化可能。
- **句読点パネル** — 伝統キーボードの最下段左側 `،` キーで句読点ページを開く。
- **最下段の両端キー** — 左に `،`、スペース右隣に `ئ`。
- **UKIJ フォント 12 種** — 設定からキーボード表示フォントを選択。
- **テーマ** — ライト／ダーク／アイケアの 3 種。振動とキー音は任意。
- **標準 Unicode** — 基本 Unicode を入力し、アラビア文字の連結はシステム（HarfBuzz とフォント）が描画。ゼロ幅接合子は挿入しません。

## 含まないもの

広告、解析、アカウント、ライブ配信、決済、プッシュ通知、クラウド入力、音声、翻訳、
画面 OCR、アクセシビリティサービス、連絡先、通話履歴、位置情報、端末識別子、第三者 SDK。

## 権限

`android.permission.VIBRATE` のみ。ネットワーク権限はありません。

## インストール

[Releases ページ](https://github.com/SiqYin/uyghur-keyboard/releases/latest) から最新 APK を入手し、
インストール後にシステムの入力方法設定で**アナールキーボード**を有効にします。

## ビルド

GitHub Actions（`.github/workflows/android.yml`）: Ubuntu、JDK 17、Gradle 8.9、Android SDK 34。

```bash
gradle assembleDebug
```

## フォント

ウイグル計算機科学協会（UKIJ）のフォント集を同梱しています。SIL Open Font License と LGPL で
無償配布されています。詳細は
[`app/src/main/assets/fonts/UKIJ-LICENSE.md`](app/src/main/assets/fonts/UKIJ-LICENSE.md) を参照。
ALKATIP などの商用フォントは含みません。

## 状態

基本入力、配列、句読点パネル、テーマ、フォント選択を実装済み。辞書候補は計画中です。