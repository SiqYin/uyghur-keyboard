<p align="center">
  <img src="docs/logo_circle_512.png" width="160" alt="Anar Keyboard logo">
</p>

<h1 align="center">阿那礼输入法</h1>
<p align="center"><b>Anar Keyboard</b> · 轻量级维吾尔语 Android 输入法</p>

<p align="center">
<a href="README.md">English</a> ·
<b>简体中文</b> ·
<a href="README.zh-TW.md">繁體中文</a> ·
<a href="README.ja.md">日本語</a> ·
<a href="README.ug.md">ئۇيغۇرچە</a>
</p>

---

> **命名寓意**：“**阿那礼**”（ئانار / Anar / アナール）在维吾尔语中意为**石榴**。本仓库与姊妹项目 [阿那礼维汉词典 (Anar Dictionary)](https://github.com/SiqYin/anar-dictionary) 皆以此命名，寓意 **“中国 56 个民族像石榴籽一样紧紧抱在一起”**。

阿那礼输入法是一个轻量的维吾尔语输入法，采用与阿那礼词典完全统一的 **Material You** 视觉设计与流畅动效，同时支持传统维吾尔文（UEY，阿拉伯字母）与拉丁维文（ULY）两套独立键盘。没有广告、没有统计、没有账号、没有云输入。

## 阿那礼生态（姊妹项目）

- **[阿那礼维汉词典 (`SiqYin/anar-dictionary`)](https://github.com/SiqYin/anar-dictionary)** · [下载最新版 APK](https://github.com/SiqYin/anar-dictionary/releases/latest) — 713,628 词条离线维汉/汉维/英文双向词典，含彩色词素拆解、格变化活用表、传统/拉丁维文互转与 Index-Translate 翻译。两款应用共享同一石榴红 + 金色五角星 Logo、Material You 设计风格与 **231,700 词 / 77,000 短语规则**离线词库。

## v2.1.0 更新亮点

- **统一品牌 Logo**：应用启动图标与 README 圆形图标全部同步为阿那礼词典同款石榴红（`#EE1C25`）+ 白色 `ئانار` + 金色五角星。
- **全量整合阿那礼词典词库与短语/例句联想**：词表从 138,072 扩充至 **231,700** 词（新增 `93,628` 词），并从词典 `340,275` 条去重多词短语/成语/例句中提取 **77,000** 条二元/三元续写规则（`ug_phrases.txt`），与 **KenLM** 字符级语言模型协同预测并提升上下文前缀候选权重。
- **Material You 视觉与动效全面重构**：全面看齐阿那礼词典（石榴红 + 暖羊皮纸默认配色 + Android 12+ 动态取色开关），升级 4 档弹簧气泡滑块切换器、滑轨按压缩放、卡片错峰入场、工具栏平滑淡入上移切换、面板 `Fade + ChangeBounds` 过渡、圆润按键与弹窗缩放动效。
- **双库生态联动**：设置页新增「阿那礼生态」卡片，支持一键打开已安装的阿那礼词典或直达下载页与 GitHub 仓库。

## 功能

- **传统维文键盘（UEY）** — 30 键布局，与 QWERTY 完全不同：
  `چ ۋ ې ر ت ي ۇ ڭ و پ ژ` / `ھ س د ا ە ى ق ك ل ف گ` / `ز ش غ ۈ ب ن م خ ج ۆ`
- **拉丁维文键盘（ULY）** — 26 键 QWERTY，带 `ë ö ü`，独立键盘，直接输出拉丁字母。
- **UEY / ULY 切换** — 功能行一个键切换；默认键盘可在设置中指定。
- **快速维语** — 8 个元音键直接输出带 ئ 的词首形式
  （`ې→ئې`、`ۇ→ئۇ`、`و→ئو`、`ا→ئا`、`ە→ئە`、`ى→ئى`、`ۈ→ئۈ`、`ۆ→ئۆ`），可在设置中关闭。
- **标点面板** — 传统键盘空格行左侧的 `،` 键，点按打开标点页。
- **空格行两侧键** — 左侧 `،`，空格右侧紧邻 `ئ`。
- **12 款 UKIJ 字体** — 在设置里选择键盘显示字体。
- **主题** — 浅色、深色、护眼三套；振动与按键音可开关。
- **标准 Unicode** — 上屏为基础 Unicode 字母，连写由系统（HarfBuzz + 字体）渲染，不插入零宽连接符。

## 不包含

广告、统计、账号、直播、支付、推送、云输入、语音、翻译、屏幕取词、无障碍服务、
通讯录、通话记录、位置、设备标识，以及任何第三方 SDK。

## 权限

仅 `android.permission.VIBRATE`。本应用没有网络权限。

## 安装

从 [Releases 页面](https://github.com/SiqYin/uyghur-keyboard/releases/latest) 下载最新 APK，
安装后在系统输入法设置中启用**阿那礼输入法**。

## 构建

使用 GitHub Actions（`.github/workflows/android.yml`）：Ubuntu、JDK 17、Gradle 8.9、Android SDK 34。

```bash
gradle assembleDebug
```

## 字体

内置维吾尔计算机科学协会（UKIJ）字体集，以 SIL Open Font License 与 LGPL 免费发布，详见
[`app/src/main/assets/fonts/UKIJ-LICENSE.md`](app/src/main/assets/fonts/UKIJ-LICENSE.md)。
ALKATIP 等商业字体不包含在内。

## 1.0.1 新增

- **词库联想** — 内置 6 万词频表，传统维文与拉丁维文共用。
- **拼写纠错** — 无匹配时按编辑距离给出候选。
- **自动空格** — 词间自动加空格；标点可吃掉待定空格；再敲一次才插入真实空格。
- **自动大写** — 拉丁与西文键盘句首自动大写。
- **西文键盘** — 英语 QWERTY 与法语 AZERTY。
- **ZWNJ 键** — 符号页提供零宽不连字，用于分隔前后字母。
- **维语标点** — 符号页含 `، ؛ ؟ ۔`。

## 状态

核心输入、布局、词库联想、纠错、自动空格与大写、标点、字体选择均已实现。