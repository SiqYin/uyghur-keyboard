<p align="center">
  <img src="docs/logo_circle_512.png" width="160" alt="Anar Keyboard logo">
</p>

<h1 align="center">阿那禮輸入法</h1>
<p align="center"><b>Anar Keyboard</b> · 輕量級維吾爾語 Android 輸入法</p>

<p align="center">
<a href="README.md">English</a> ·
<a href="README.zh-CN.md">简体中文</a> ·
<b>繁體中文</b> ·
<a href="README.ja.md">日本語</a> ·
<a href="README.ug.md">ئۇيغۇرچە</a>
</p>

---

> **命名寓意**：「**阿那禮**」（ئانار / Anar / アナール）在維吾爾語中意為**石榴**。本倉庫與姊妹專案 [阿那禮維漢詞典 (Anar Dictionary)](https://github.com/SiqYin/anar-dictionary) 皆以此命名，寓意 **「中國 56 個民族像石榴籽一樣緊緊抱在一起」**。

阿那禮輸入法是一個輕量的維吾爾語輸入法，採用與阿那禮詞典完全統一的 **Material You** 視覺設計與流暢動效，同時支援傳統維吾爾文（UEY，阿拉伯字母）與拉丁維文（ULY）兩套獨立鍵盤。沒有廣告、沒有統計、沒有帳號、沒有雲端輸入。

## 阿那禮生態（姊妹專案）

- **[阿那禮維漢詞典 (`SiqYin/anar-dictionary`)](https://github.com/SiqYin/anar-dictionary)** · [下載最新版 APK](https://github.com/SiqYin/anar-dictionary/releases/latest) — 713,628 詞條離線維漢／漢維／英文雙向詞典，含彩色詞素拆解、格變化活用表、傳統／拉丁維文互轉與 Index-Translate 翻譯。兩款應用共用同一石榴紅 + 金色五角星 Logo、Material You 設計風格與 **231,700 詞 / 77,000 片語規則**離線詞庫。

## v2.1.0 更新亮點

- **統一品牌 Logo**：應用程式圖示與 README 圓形圖示同步為阿那禮詞典同款石榴紅（`#EE1C25`）+ 白色 `ئانار` + 金色五角星。
- **全量整合阿那禮詞典詞庫與片語／例句聯想**：詞表擴充至 **231,700** 詞（新增 `93,628` 詞），並從詞典 `340,275` 條去重多詞片語／成語／例句提取 **77,000** 條二元／三元續寫規則（`ug_phrases.txt`），與 **KenLM** 模型協同預測。
- **Material You 視覺與動效全面重構**：對齊阿那禮詞典石榴紅＋暖色紙張配色（Android 12+ 支援動態取色開關），升級 4 檔彈簧氣泡滑塊、按鈕回彈、卡片錯峰入場、工具列淡入切換、面板過渡與按鍵氣泡動畫。
- **雙庫生態聯動**：設定頁新增「阿那禮生態」卡片，支援一鍵開啟已安裝的阿那禮詞典或直達下載頁與 GitHub 倉庫。

## 功能

- **傳統維文鍵盤（UEY）** — 30 鍵佈局，與 QWERTY 完全不同：
  `چ ۋ ې ر ت ي ۇ ڭ و پ ژ` / `ھ س د ا ە ى ق ك ل ف گ` / `ز ش غ ۈ ب ن م خ ج ۆ`
- **拉丁維文鍵盤（ULY）** — 26 鍵 QWERTY，帶 `ë ö ü`，獨立鍵盤，直接輸出拉丁字母。
- **UEY / ULY 切換** — 功能列一個鍵切換；預設鍵盤可在設定中指定。
- **快速維語** — 8 個元音鍵直接輸出帶 ئ 的詞首形式
  （`ې→ئې`、`ۇ→ئۇ`、`و→ئو`、`ا→ئا`、`ە→ئە`、`ى→ئى`、`ۈ→ئۈ`、`ۆ→ئۆ`），可在設定中關閉。
- **標點面板** — 傳統鍵盤空白列左側的 `،` 鍵，點按開啟標點頁。
- **空白列兩側鍵** — 左側 `،`，空白右側緊鄰 `ئ`。
- **12 款 UKIJ 字型** — 在設定中選擇鍵盤顯示字型。
- **主題** — 淺色、深色、護眼三套；震動與按鍵音可開關。
- **標準 Unicode** — 上屏為基礎 Unicode 字母，連寫由系統（HarfBuzz + 字型）呈現，不插入零寬連接符。

## 不包含

廣告、統計、帳號、直播、支付、推送、雲端輸入、語音、翻譯、螢幕取詞、無障礙服務、
通訊錄、通話記錄、位置、裝置識別碼，以及任何第三方 SDK。

## 權限

僅 `android.permission.VIBRATE`。本應用沒有網路權限。

## 安裝

從 [Releases 頁面](https://github.com/SiqYin/uyghur-keyboard/releases/latest) 下載最新 APK，
安裝後在系統輸入法設定中啟用**阿那禮輸入法**。

## 建置

使用 GitHub Actions（`.github/workflows/android.yml`）：Ubuntu、JDK 17、Gradle 8.9、Android SDK 34。

```bash
gradle assembleDebug
```

## 字型

內建維吾爾電腦科學協會（UKIJ）字型集，以 SIL Open Font License 與 LGPL 免費發佈，詳見
[`app/src/main/assets/fonts/UKIJ-LICENSE.md`](app/src/main/assets/fonts/UKIJ-LICENSE.md)。
ALKATIP 等商業字型不包含在內。

## 1.0.1 新增

- **詞庫聯想** — 內建 6 萬詞頻表，傳統維文與拉丁維文共用。
- **拼寫糾錯** — 無匹配時依編輯距離提供候選。
- **自動空格** — 詞間自動加空格；標點可吃掉待定空格；再按一次才插入真實空格。
- **自動大寫** — 拉丁與西文鍵盤句首自動大寫。
- **西文鍵盤** — 英語 QWERTY 與法語 AZERTY。
- **ZWNJ 鍵** — 符號頁提供零寬不連字，用於分隔前後字母。
- **維語標點** — 符號頁含 `، ؛ ؟ ۔`。

## 狀態

核心輸入、佈局、詞庫聯想、糾錯、自動空格與大寫、標點、字型選擇皆已實作。