# DocBox · 文书匣子

[![API](https://img.shields.io/badge/API-26%2B-brightgreen.svg)](https://android-arsenal.com/api?level=26)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-blue.svg)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-2026.02.01-blueviolet.svg)](https://developer.android.com/develop/ui/compose)
[![Mochi Compose](https://img.shields.io/badge/Mochi%20Compose-0.6.6-147A82.svg)](https://github.com/feice11/mochi-compose)
[![License](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

DocBox（文书匣子）是适用于 Android、Windows、ChromeOS 和 Linux 的本地 Markdown 笔记本和电子书阅读器。支持横排、直排、Markdown 预览和本地文件导出。

[繁體中文](README.zh-TW.md) · [English](README.md) · [Français](README.fr-FR.md)

## 已发布版本与安装方式

| 平台 | 下载 | 安装方式 |
| --- | --- | --- |
| Android 8.0 及以上 | [DocBox 2.4.12 APK](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-2.4.12.apk) | 打开 APK，按提示选择「更新」。从 2.4.11 或 2.4.12 测试版升级无需卸载。 |
| Windows x64 | [DocBox 桌面版 0.1.15 安装程序](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-Setup-0.1.15-x64.exe) | 运行一次安装程序，即可在开始菜单搜索 **DocBox** 或 **文書匣子**。安装包已包含本地后端、Java 运行时和 H2 数据库。 |
| ChromeOS / Linux | [DocBox PWA 2.4.12 (.tar.gz)](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz) | 需要 Bash 和 Node.js 20 及以上版本。安装命令见下方。 |

[更新说明](https://github.com/yuzlyn/DocBox/releases/tag/v2.4.12) · [SHA-256 校验值](https://github.com/yuzlyn/DocBox/releases/download/v2.4.12/SHA256SUMS.txt)

Android 版本代码为 272，沿用 2.4.11 的项目调试证书。Windows 使用自签测试证书，系统仍可能提示发行者未知。安装前可用 PowerShell 执行 `Get-FileHash .\DocBox-Setup-0.1.15-x64.exe`，与发布页的 `SHA256SUMS.txt` 核对。

## 2.4.12 更新内容

- **大型文件夹。** 从书库添加文件夹时，有持续读取权限的 MOBI 和 AZW3 会直接关联原文件。先列出各卷，再加载封面。请保留原文件和读取权限，添加新卷后重新扫描。
- **漫画阅读。** 修复同时包含传统 MOBI 和 KF8 内容的漫画无法打开的问题。单张图片会按屏幕大小等比缩放，点击左右两侧即可翻页。
- **加载提示。** 导入文件夹和打开书籍时会显示加载动画，并遵循系统的减少动态效果设置。已导入的副本可以直接打开，无需重新导入。

<p align="center">
  <img src="docs/screenshots/android-online-search.png" width="21%" alt="Android 在线搜索和下一页按钮">
  <img src="docs/screenshots/windows-library.png" width="70%" alt="Windows 书库的封面视图">
</p>

## ChromeOS 和 Linux

在 ChromeOS 上先启用 Linux 开发环境，并将压缩包复制到「Linux 文件」。安装 Node.js LTS 后，在压缩包所在目录运行以下命令。

```sh
tar -xzf DocBox-PWA-2.4.12-ChromeOS-Linux.tar.gz
./DocBox-PWA-2.4.12-ChromeOS-Linux/install.sh
~/.local/bin/docbox
```

已安装旧版的用户可以重新运行安装程序，再刷新原来的标签页。请通过 `docbox` 启动本地服务，才能使用在线书源。

如果 PATH 包含 `~/.local/bin`，以后直接输入 `docbox` 即可。ChromeOS 会打开系统 Chrome，Linux 桌面会打开默认浏览器。本地服务监听 `127.0.0.1:4477`。笔记和书籍保存在当前浏览器的用户配置和站点数据中，请保持访问地址一致，清除网站数据前先导出重要笔记。

编辑区会使用整个可用宽度，直排行号随折行和滚动对齐。支持下载 Markdown、TXT、DOCX 和 PNG，也可通过打印另存为 PDF。

[使用说明](https://github.com/yuzlyn/DocBox/blob/chromeos-port/chromeos/README.md) · [设置截图](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-tablet.png) · [格式面板](https://github.com/yuzlyn/DocBox/blob/chromeos-port/docs/screenshots/chromeos-format.png)

## Windows 与平板编辑

在正文中点击鼠标右键或按 `Shift+F10`，可以快捷插入链接、表格、代码块、公式和时间戳，也可以选中文字后套用格式。横排和直排均支持平滑光标与作文格文字居中。在 Windows 上按 `F11` 可全屏阅读，重新打开书籍会恢复上次的阅读位置。「设置」底部的「关于」显示桌面版版本号，点击项目链接即可用默认浏览器打开 GitHub。

在 Windows 版打开「设置 → 支持作者」，选择微信支付或支付宝即可放大收款码。

[Windows 前端与构建说明](https://github.com/yuzlyn/DocBox/tree/desktop-port/desktop-frontend)和[本地后端](https://github.com/yuzlyn/DocBox/tree/desktop-port/desktop-backend)位于 `desktop-port` 分支。以下内容介绍 `main` 分支上的 Android 版。

## Android 功能

笔记是放在你自己文件夹里的 `.md` 文件，文件夹通过系统的文件夹授权选一次就行。本机数据库会保存笔记内容、草稿、标题、标签和排版设置，无需账号，不做同步。检查更新和在线书源均可按需使用。单本导入的书留在 App 自己的目录里，用内置阅读器打开，排版与编辑器共用一套，包含直排。它同时注册了「打开方式」，别的 App 里的文件可以直接送过来。

### 写作

- **Markdown 编辑与实时预览。** markdown-it 的 GFM 规则：表格、任务列表、脚注、`==荧光笔==`、`~下标~`、`^上标^`、定义列表、属性块；代码高亮与 MathJax 公式都在内置 WebView 里渲染。
- **内联 HTML。** `<br>`、`<span style="…">`、`<u>`、`<kbd>`、`<details>` 这类标签会生效，效果和 VS Code 的 Markdown 预览一致。script、iframe、事件属性与 `javascript:` 会被清掉，源码视图始终显示原始文本。
- **自动保存。** 停手约 400 毫秒后草稿写进 Room，约一秒后写回 `.md` 文件，切到后台时再冲一次。编辑中途进程被杀，下次打开会把草稿写回去。
- **横排／竖排。** 竖排是从上到下、从右到左的直书，字步 1.2em、栏距 1.72em 分别设定，并做避头尾处理，收尾标点不会落在栏顶。一行太长折到下一栏时仍算同一行，不会重复编号。
- **稿纸格子。** 文字下面可以铺方格或横线，铺满整个书写区——不会写到最后一个字就断掉；格子节拍与导出图片用的是同一套，编辑页和分享出去的图是同一张纸。直排时每一栏（有字的和空白的）共用同一套节拍，一栏一栏横向对得齐。
- **两种排版。** 瀑布流，或单列列表。列表会留一行摘要和日期，一列不会只剩标题；两种排版里，来源格式的小徽章都贴在标题最后一行的末尾。
- **三种排序，结果真的不同。** 标题（预设）、创建日期、修改日期。标题不分大小写，同分时以笔记 id 决胜，重建几次都不会自己换位。文件系统只给得出修改时间，所以「创建日期」取的是 DocBox 第一次看到这个文件的时刻——重扫不会覆盖它，也不会跟着每次存档一起变。
- **撤销与重做**，光标会跟着滚回可见位置。
- **全屏写作。** 点底栏右侧的全屏按钮即可隐藏顶栏。再点一次或按系统返回键恢复顶栏。

### 打开与导入文件

- **TXT 和电子书。** 从书库导入，或在其他应用选择 DocBox 打开。TXT 支持 UTF-8、GB18030 和带 BOM 的 UTF-16，可直接分段阅读，无需转成 Markdown。
- **PDF。** 使用 Android 内置的 PDF 阅读功能查看原始版面。旧版从 PDF 导入的笔记仍可通过有效的原文件链接打开 PDF。
- **Word。** 直接打开 `.docx`，修改段落和表格单元格中的文字，再另存为 `.docx`。目前不支持旧版 `.doc` 或整页排版编辑。
- **Markdown 和 HTML。** `.md`、`.markdown` 和 HTML 会导入为笔记。HTML 转换时会保留标题、列表、链接和代码块。

### 书库与阅读器

- DocBox 不内置书源。在「书库 → ＋ → 新增书源」粘贴 HTTPS 订阅地址、OPDS 目录地址或 JSON，也可以从文件导入。提交后自动导入所有可识别的书源，可在「设置 → 书库 → 管理书源」中管理。开启「优先搜索」后，默认选择的最多 32 个已启用书源会优先包含该来源。支持多源搜索、在线阅读、整本或分册下载，以及章节和漫画离线阅读。参见[书源说明与示例](docs/sources/README.md)。在「管理书源 → 选择书源 → 登录」核对站点，再点「浏览器验证」。搜索结果中的「在浏览器搜索」会带入关键词，「打开首页」只会打开网站首页。浏览器与 DocBox 分别登录。
- TXT、EPUB、MOBI、AZW3、FB2 放在首页书架上，阅读进度按书记住。
- **PDF 漫画。** 在「书库 → ＋ → 新增文件夹」选择一个系列。书库获得长期授权后会直接读取文件夹中的 PDF，请保留原文件和授权。点开卡片即可按卷号浏览，点击上方的重新扫描按钮可补入新卷。阅读时点击屏幕中央，在「排版」中切换翻页、上下滚动或左右滚动，也能设置从右向左翻页。每卷会分别记住页码和设置。在「设置 → 书库 → 阅读默认设置」可分别设置 PDF 和电子书的翻页方式与页边留白。看日漫可选「翻页」、开启「从右向左翻页」，再将留白调到 0。单卷调整过的项目会保留。
- **返回书库。** 从阅读器回到列表或封面视图时，书库会保留原来的滚动位置。
- 内置阅读器支持横排／竖排、翻页或滚动，字号、行距、留白都可调，纸色跟着 Monet 走。
- 导入的字体和笔记背景在阅读器里同样可用。
- **每本书的排版设置。** 横排和竖排分别记住字体、字号、行距、页边距、配色和翻页方式。调整一本书不会影响其他书。
- **离线查词。** 长按选中英文单词，点「查词」并切换到「英汉」。首次查询时会自动加载新版词库，保留自行导入的词典。部分词条附有中文解释或例句。
- **离线英汉词典。** 内置 405,538 个词条。查 `bank` 可以看到“银行”和“河岸”的中文解释与双语例句。部分词条还会列出原形，例如 `ran` 对应 `run`。
- **长按多选。** 按住一本书进入选择，顶栏变成「已选 N 项」，可分享或删除。分享直接送原档，不转档、不留暂存副本，一次可以送多本。删除一律走多选，所以按下卡片时高度不会跳。
- 书库支持瀑布流与列表两种排版。隐藏封面后，重新开启会恢复上次选择的封面样式。

### 分享与导出

- 可导出 Markdown 和纯文本。要继续编辑并保留书写方向、作文格或分隔线，可选择 Word（`.docx`）。不同办公软件显示的间距可能有差异。
- PDF 与 PNG 跟着笔记的方向走：直排笔记导出就是直排，有辅助线时格子与编辑器同一套。
- PNG 可以带一张个人名片。横排是左边圆形头像、右边昵称、邮箱、GitHub 三行，两边共用同一条水平中线；直排是头像在上、三栏资料在下。名片放正文前面还是后面、要不要头像、哪几项要印，都在分享面板里逐项开关，选过一次就记住。直排长文会一直往左延伸，不会被截断。
- Markdown 与纯文本导出时名片是三行文字，PDF 只印文字、不带头像。

### 阅读统计

- 阅读时长、读过的书、编辑过的文件，全部在本机算。
- 一整年的格子热力图，下面是书与文件的排行榜。
- 统计页顶部用你的昵称和头像打招呼。每一项都能在设置里单独关掉，整个关掉之后不再写入任何记录。

### 外观

- Mochi Compose：可用 Monet 从壁纸取色、指定种子色，或选择 Catppuccin（Latte、Frappé、Macchiato、Mocha），另可设置深色模式和卡片形状。
- 可以导入自己的 `.ttf` / `.otf`，编辑器和阅读器分别指定默认字体。导入的字体可以删掉。
- 笔记背景：走 Monet、纯色，或自己的图片（可以导入多张）。图片上的字可指定深色或浅色。
- 四种语言：繁體中文、简体中文、English、Français。可随时手动切换，也可以选「跟随系统语言」让界面跟着设备走。所有页面都已覆盖，包括错误提示。
- 「说明」会按照应用语言显示离线版 README。点击文章顶部的语言链接可切换译文，不会更改界面语言。
- 导航跟随窗口：横屏且宽度 ≥840dp 时，左侧常驻 256dp 侧栏——全部笔记、笔记本、书库、统计、资料夹，加上搜索与排版/排序，底部是个人名片——右侧换页时它不动，进设置、说明、作者、统计也一样留着。竖屏与手机仍用顶栏 + 抽屉。网格按自身宽度分列：瀑布流吃满宽度，列表在够宽时并排两列。
- 打开笔记不会拆掉任何东西：网格与侧栏都留在原地，转场背后不会重排、文字也不会被缩放。手机上被点的卡片会长成整页；平板上编辑器从右窗格推入，旁边的卡片不会被扫过。
- 笔记和书库的首屏卡片同时淡入，滚动时直接显示新内容。更改排序后回到第一行。
- 开启系统的减少动态效果选项后，按下设置项时行的位置和大小保持不变，光标即时移动并停止闪烁。
- 桌面图标属于主题的一部分：六个字形配当前配色，可在设置里换。开屏用的是同一颗图标，底色跟随亮暗与当前配色，不会闪错色。

## 构建

需要 JDK 17 以上，以及装有 platform 37 和对应 build tools 的 Android SDK。

```bash
git clone https://github.com/yuzlyn/DocBox.git
cd DocBox
./gradlew assembleDebug
```

运行 `./gradlew check --continue` 检查格式、Android Lint 和单元测试。`./gradlew spotlessApply` 可自动排版 Kotlin 和 Java。修改预览引擎时，在 `preview-engine` 运行 `npm ci` 和 `npm test`。Windows 前端及 ChromeOS 也可在各自目录运行 `npm run lint` 检查代码，用 `npm run format:fix` 自动排版。

`./gradlew connectedDebugAndroidTest` 跑仪器测试，其中一组会把 PNG／PDF 导出样张写进 App 的外部文件目录，方便逐张看。

`./gradlew assembleRelease` 出的包用 `app/build.gradle.kts` 里指定的 debug keystore 签名。要发布到别处，先换成自己的 keystore。

## 技术栈

| 分类 | 使用 |
|---|---|
| 语言 | [Kotlin](https://kotlinlang.org) 2.2.10 |
| 界面 | [Jetpack Compose](https://developer.android.com/develop/ui/compose)（BOM 2026.02.01）+ [Mochi Compose](https://github.com/feice11/mochi-compose) 0.6.6 |
| 导航 | MochiNavigator + MochiNavHost |
| 架构 | MVVM，`ViewModel` + `StateFlow` |
| Markdown 渲染 | [markdown-it](https://github.com/markdown-it/markdown-it) 14 + [highlight.js](https://highlightjs.org) + [MathJax](https://www.mathjax.org)，打包进 WebView 预览引擎 |
| 文件访问 | [Storage Access Framework](https://developer.android.com/guide/topics/providers/document-provider)（DocumentFile）1.0.1 |
| 本地数据 | [Room](https://developer.android.com/training/data-storage/room) 2.8.5、[DataStore](https://developer.android.com/topic/libraries/architecture/datastore) 1.1.7 |
| PDF 取文 | [PDFBox-Android](https://github.com/TomRoush/PdfBox-Android) 2.0.27.0 |
| PDF 查看 | [Android PdfRenderer](https://developer.android.com/reference/android/graphics/pdf/PdfRenderer) |
| Word 编辑 | [Apache POI for Android](https://github.com/centic9/poi-on-android/releases/tag/5.2.5-4) 5.2.5-4 |
| 配色 | [material-kolor](https://github.com/jordond/materialkolor) 4.1.1 |
| 构建 | Gradle 9.4.1、AGP 9.2.1、KSP 2.3.16、version catalog |

## 目录结构

```
app/src/main/java/com/yuzlyn/mdeditor/
├── MainActivity.kt              # 入口、MochiNavigator 回退栈、转场
├── data/
│   ├── local/                   # Room 数据库、DAO、实体、迁移
│   ├── repository/              # 笔记仓库与合并规则
│   ├── settings/                # DataStore 支撑的 AppSettings
│   ├── preview/                 # 预览调色与渲染配置
│   ├── profile/                 # 导出名片用的作者资料
│   ├── book/                    # EPUB／MOBI／FB2 解析与阅读状态
│   ├── importer/                # DOCX、PDF、HTML 读取
│   ├── export/                  # DOCX 写入、PDF／PNG 渲染、名片
│   ├── fonts/                   # 用户字体导入
│   ├── backgrounds/             # 笔记背景
│   └── stats/                   # 阅读与编辑统计
├── ui/
│   ├── component/               # 直排正文编辑器、字格、稿纸
│   ├── i18n/                    # 四语字符串与说明页内容
│   ├── navigation/              # 导航目标
│   ├── screen/                  # 编辑页、书房、设置、作者、说明
│   ├── reader/                  # 书籍阅读器
│   ├── stats/                   # 统计页与统计设置
│   ├── theme/                   # 色彩、字体、间距、启动图标
│   └── viewmodel/               # 各页面状态

app/src/test/                    # JVM 测试（解析、排版、导出、统计）
app/src/androidTest/             # 仪器测试与导出渲染
preview-engine/                  # WebView 预览引擎源码
icon-samples/                    # 启动图标生成脚本与样例
tools/                           # 辅助脚本（生成测试书籍）
```

## 数据与隐私

- 笔记正文是你选的那个文件夹里的 `.md` 文件，卸载 App 不会删掉它们。
- 标题、标签、排版、草稿、统计和单本导入的书存在 App 私有目录。
- 手动检查更新时向 GitHub 请求最新版本号。选用在线书源后，网址导入、更新订阅、搜索、封面、阅读与下载会联网。使用书源登录前请核对显示的 HTTPS 站点，登录状态仅保留在内存中。输入时只查本机，提交在线搜索或检查书源时可能向选定站点发送关键词。

## 许可

DocBox 是自由软件：你可以依据自由软件基金会发布的 GNU 通用公共许可证第 3 版，或（由你选择）任何更新版本，重新分发和/或修改它。

DocBox 分发时希望它有用，但不提供任何担保；甚至不提供适销性或特定用途适用性的默示担保。详情见 [GNU 通用公共许可证](LICENSE)。

Copyright (C) 2025 Yuzlyn。

第三方字体、词典、打包的 JavaScript 与示例文件仍适用各自的许可证，见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。完整条文在 [licenses/](licenses/)。

---

<p align="center">
  <sub>作者 <a href="https://github.com/yuzlyn">Yuzlyn</a></sub>
</p>
