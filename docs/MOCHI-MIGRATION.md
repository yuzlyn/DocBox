# Mochi 迁移交接文档

> 迁移目标：把前端从 Material 3 Expressive 换成 [`feice11/mochi-compose`](https://github.com/feice11/mochi-compose) 0.3.0，**所有界面严格套用该库的组件**，且**排版不变**。
>
> | 阶段 | 日期 | 装机版本 | 内容 |
> |---|---|---|---|
> | 第一轮：换库 | 2026-12-08 | `versionCode 68 / 2.2.0-test.10` | Material 3 → Mochi，2.2 万行调用点 |
> | 第二轮：补圆角与面板 | 2026-12-08 | `versionCode 70 / 2.2.0-test.12` | 面板/弹窗避让圆角、剩余按钮换 Mochi、底部小白条、按压语义 |

第二轮是本文件新增的第 1、4、5 条坑的来源：这些缺陷**在第一轮迁移后全部存在**，
但直到使用者装机试用才被发现——它们都编译通过、也都能跑。

---

## 1. 先看这里：七条最容易踩的坑

前五条是**编译期发现不了**、装上真机才暴露的，第六、七条是第二轮漏网的两种。
后续任何人改 UI 都必须知道。

### 坑一：`AppSurface` 不传 `shape` 就没有圆角

M3 的 `Surface(shape = X)` 会同时裁切**底色**与**内容**。Mochi 没有 `Surface`，我们补了一个 `AppSurface`。
迁移脚本一开始把 `shape` 参数整条丢掉了，于是：

- 圆形头像变成方图
- 卡片直角
- 胶囊搜索栏变长方条

`AppSurface` 现在**支持 `shape`**（`ui/theme/MochiMapping.kt`），默认 `RectangleShape`。
**规则：只要原件是 `Surface(shape = …)` 或 `Card(shape = …)`，新代码必须传 `shape =`。**

```kotlin
// ✅ 正确
AppSurface(shape = CircleShape, color = ...) { ... }
AppSurface(shape = MochiTheme.shapes.large, color = ...) { ... }

// ❌ 会得到直角
AppSurface(color = ...) { ... }
```

### 坑二：不要「`shape =` 和 `.clip()` 同时上」

两者同时出现会**双重裁切**：`AppSurface` 内部已经 `clip(shape)` 一次，调用点再补一次，
多出一张离屏图层，`pressRipple` 的波形边和卡片圆角差一层。
**这就是使用者两轮都在提的「卡片长按遮罩与卡片形状不一致」。**

第二轮把 `NoteCard` / `NotebookCard` / `BookCard` / 搜索结果卡全部清成**一个形状来源**，
卡片圆角也从 `RoundedCornerShape` 换成 `MochiRoundedRectangle`（连续曲率，与 `AppShapes` 一致）。

```kotlin
// ✅ 形状只交给 AppSurface，pressRipple 读同一个物件
val shape = MochiRoundedRectangle(cardShape.radiusDp.dp)
AppSurface(shape = shape, color = c, modifier = m.pressRipple(shape = shape), content = ...)

// ✅ 只有在需要 clip 参与 modifier 链顺序（例如 clip 必须在 padding 之前）时才用 clip
AppSurface(color = c, modifier = m.clip(shape), content = ...)

// ❌ 双重裁切：遮罩边和圆角差一层
AppSurface(shape = shape, modifier = m.clip(shape), ...)
```

### 坑三：`MochiSheet` 是受控元件，必须显式 `show()`

```kotlin
// ✅
val sheetState = rememberMochiSheetState()
LaunchedEffect(Unit) { sheetState.show() }
MochiSheet(state = sheetState, onDismiss = { ... }) { ... }

// ❌ 面板永远不会出现（内容组合了、state 也传了，但没人要求显示）
MochiSheet(state = rememberMochiSheetState()) { ... }
```

迁移时 10 处 `ModalBottomSheet` 全部漏了 `show()`，表现为「编辑时按钮点击没有对应弹窗」。

### 坑四：`MochiSheet` 的内容槽**不吃**顶部圆角，必须走 `AppSheetBody`

这是第二轮修的最大一类问题。面板本体（`MochiSheet.kt`）的内容 `ColumnScope` 只有
`windowInsetsPadding(navigationBarsIgnoringVisibility.only(Bottom))`——
**底部安全区由库补，顶部一个像素都不让**。而面板顶部的圆角上限是 48dp
（`SheetTopCornerMaximum`），抓握条画在 y = 6…11dp 且**不占排版**。

所以 `Column(Modifier.padding(horizontal = 24.dp))` 的第一行落在 (24, 0)：
到圆心 (48,48) 的距离 53.7dp > 48dp，**标题左半边直接被圆形裁掉**，
同时还压在抓握条底下。第二轮实测的 10 个面板全是这个症状。

```kotlin
// ✅ 统一走 AppSheetBody（ui/theme/AppDialogs.kt）
MochiSheet(state = state, onDismiss = …) {
    AppSheetBody(title = strings.sortTitle) { … }   // 顶 48dp / 左右 26dp
}

// ❌ 自己写 padding(horizontal = Space.s300)：标题会被圆角切掉
MochiSheet(state = state) { Column(Modifier.padding(horizontal = 24.dp)) { … } }
```

`AppSheetBody` 的左右内缩 26dp 取自库自己的同心公式（面板圆角 48 − 44dp 顶栏按钮的一半），
顶部固定 48dp。`scroll = false` 用于内容本身是 `LazyColumn` 的面板（目录、查词结果）——
`LazyColumn` 外面再包 `verticalScroll` 会直接崩溃。

**⚠️ `AppSheetBody` 只能由一层负责。** 第二轮我在这里自己踩了一次：
阅读器的 `ReaderFontSheet` / `ReaderLayoutSheet` 自己包了 `AppSheetBody`，
而它们的调用点又包了一层——两份额外 48dp 顶部内距，标题被推到面板一半的位置。
现在的约定是：**谁画标题，谁包 `AppSheetBody`**，另一个不要包。
（`ReaderToc` / `ReaderThemePicker` 是调用点包；`ReaderFontSheet` / `ReaderLayoutSheet` /
`ReaderMoreSheet` 是函数自己包，各自都有注释写明。）

### 坑五：不要把「满宽/满高的条」交给 `CircleShape`

`CircleShape` 裁的是**短边的一半**。一条 64dp 高的满宽顶栏会被裁成两端各 32dp 的胶囊；
一条 256dp 宽、满高的侧栏会被裁出 128dp 的四角。

`AppSurface(shape = CircleShape)` 曾经出现在三处这样的容器上（`SelectionTopBar`、
`HomeSideBar`、`LibraryTopBar`），三个都是**直接贴边**的实心条。
它们同时是 `pressRipple` 的裁切形状来源，所以长按时的遮罩轮廓也跟着变成
那个「很奇怪的胶囊」——**这正是「卡片下滑过顶栏、再长按顶栏变成胶囊」的根因**。

**规则**：只有真的是胶囊的东西（搜索栏、chip、圆形头像/按钮）才用 `CircleShape`；
条状容器一律不传 `shape`（`AppSurface` 默认 `RectangleShape`）。

### 坑六：裸 `clickable` 会把 Compose 的默认 indication 画成平黑矩形

默认 indication **不跟圆角**，而且是按节点边界画的。在 `AppSurface(shape = …)` 上，
由于 `AppSurface` 是在调用端 modifier **之后**才 `clip(shape)`，那块黑色会从圆角外溢——
按下时看到一个方块压在圆角上。

第二轮清掉的位置：`RankingRow`（统计排名列）、`SettingsRadioRow`（所有设定单选）、
`ReaderFontRow` / `ReaderAction` / `ReaderTextAction` / `ReaderToc`、
`ImageThumb` 与背景图磁砖、`FontSettingsScreen` 的字型汇入列、`TaskCheckbox`。

```kotlin
// ✅ 自绘控件：同一个 InteractionSource + 同形状波纹 + indication = null
val is = remember { MutableInteractionSource() }
Box(Modifier.pressRipple(interactionSource = is, shape = shape)
       .clickable(interactionSource = is, indication = null, onClick = …))

// ❌ 平黑矩形，不跟圆角
Box(Modifier.clickable(onClick = …))
```

### 坑七：没有反馈的按鈕 = 按了没反应；`onClick` 可能被整个丢掉

第二轮发现 `FabMenuItem`（加号展开后那两列）接收了 `onClick` 但**从来没有接上 `clickable`**，
于是两个主页的「汇入文件 / 新增笔记 / 新增资料夹」在真机上完全按不动。
同一个函数里 `AppChipSurface` 也是 `clickable(indication = null)` 却没有任何波纹——
App 里 10 个 chip 全部零反馈。

**规则**：`indication = null` 只能在**同一节点已有 `pressRipple`**（或整行由 Mochi 原件接管）时出现。
写完一个自绘控件，问自己「按下去屏幕上哪里会变」。

---

## 2. 第二轮改了什么（组件层面）

### 新增 / 改写的对应层

| 位置 | 提供 | 用途 |
|---|---|---|
| `AppDialogs.kt` → `AppSheetBody` | 面板正文容器 | 顶部 48dp / 左右 26dp / 内建 `verticalScroll`；**所有 `MochiSheet` 正文都该用它** |
| `AppDialogs.kt` → `AppAlertDialog` | 对话框 | 改 `decorFitsSystemWindows = false` + `systemBars ∪ ime` 内距 + `AppSurface(shape)` 单一形状 |
| `MochiShims.kt` → `AppSegmented` | `MochiSegmentedControl` | 取代 `toggleableItem` + `MochiButtonGroup`（见下） |
| `MochiShims.kt` → `AppChip` | `MochiChip` | 真 Mochi chip；label 改为 `String` |
| `MochiShims.kt` → `AppContentChip` | `MochiButton` 内容槽 | 只有「字型预览」一处需要自定义字级 |
| `ui/theme/AppChipSurface.kt` | **已删除** | 自绘 chip 外框，全部并入 `MochiChip` |

### `toggleableItem` 为什么必须退休

它原本是换库时为了「呼叫点不必改」而临时接的一层：**两颗独立的 `MochiButton`**
（选中 Filled / 未选中 Outlined）。真机上有两个问题：

1. **不是分段控制器**。`MochiSegmentedControl` 是一条轨道 + 一块会滑过去的选中块
   （换项时果冻拉伸、支持按住在选项间拖动、带轻震），外观与行为完全不同。
2. **把标题压断**。`MochiButton` 左右内距 24dp，两个选项占掉大半行，
   编辑器「更多 → 排版」的 `Layout` 被压成 `Layo / ut`（已实测截图确认）。

现在 6 处全部改用 `AppSegmented`：编辑器（排版方向、书写辅助线、名片位置）、
新建笔记对话框（笔记本选择）、预览设定（字号档位、语法风格）。

### 按压语义：缩放方向是**刻意相反**的

| 控件 | `pressScale` | 语义 |
|---|---|---|
| 头像（`ProfileScreen.Avatar`） | `PRESSED_SCALE = 0.88`（**缩小**） | 「我这个人」按下去缩进来 |
| 侧栏/顶栏圆钮（`RailButton`、`CircleIconButton`） | Mochi 预设 `1.08`（**放大**） | 「打开 / 推出去」 |
| 卡片 | `CARD_PRESSED_SCALE = 0.94` + `minPressHoldMs = 140` | 面积大，回缩要克制但必须留够时间 |

头像改走 `MochiIconButton(behavior = MochiButtonDefaults.behavior(pressScale = PRESSED_SCALE, maxGrow = 2.dp))`
+ `MochiAvatar`，不再自绘 `AppSurface` + `pressRipple`（那是第二套按壓语义）。
圆钮的 `maxGrow = 2.dp` 是为了让放大时长不出硬边。

---

## 3. 系统栏 / 底部小白条

**契约**：`enableEdgeToEdge()` 保持透明；`AppScaffold` 只回顶部内距，**底部永远是 0**。
所以**贴底的东西必须自己吃 `navigationBarsPadding()`**。

第二轮补齐的位置（都以真机 `uiautomator dump` 量过）：

| 位置 | 症状 |
|---|---|
| `EditorScreen` 底栏 | 整排 40dp 圆钮落在手势区（`bottom=2262` → 修后 `2178`，手势区起点 `2244`） |
| `LibraryScreen` FAB | 加号与展开选单压在手势列（`2202` → 修后 `2154`） |
| `HomeDrawer` | 最后几列贴屏幕底 |
| 设定 / 设定子页 / 说明 / 作者 / 支持 / 统计设定 / 字典 | 卷到底时最后一组压在手势列 |
| `ProfileScreen` | 只有 `imePadding()`，键盘收起时无底部 inset |
| `SearchScreen` / `PdfViewerScreen` | 用 `contentPadding` 或挂 `LazyColumn`，避免和滚动手感打架 |

**注意**：`MochiSheet` 内部**不要**再写 `navigationBarsPadding()`——库已消费，
写出来恒为 0（不是叠加，是无用）。

---

## 4. 迁移做了什么（第一轮，仍然有效）

| 层 | 从 | 到 |
|---|---|---|
| 主题 | `MaterialExpressiveTheme` | `MochiTheme(colors = animateMochiColorScheme(...), textStyles = AppTypography, shapes = AppShapes)` |
| 排版表 | `Typography`（15 角色） | `MochiTextStyles`（15 角色**数值逐项不变** + 5 个 iOS 角色用默认） |
| 圆角 | `Shapes` + `RoundedCornerShape` | `MochiShapes` + `MochiRoundedRectangle`（连续曲率） |
| 配色 | materialkolor `dynamicColorScheme` | Mochi `lightColorScheme` / `darkColorScheme`（`SpecVersion.SPEC_2025`） |
| 深色抬阶 | `ColorScheme.liftDarkSurfaces()` | 同名函数，改为 `MochiColorScheme` 扩展（**规则与单测原样保留**） |
| 图标 | `androidx.compose.material.icons`（71 个） | `MochiIonicon` + `AppIcons`（Ionicons） |
| 依赖 | `material3` + `material-icons-extended` + `material-kolor` | `mochi-compose` + `mochi-icons` + `material-color-utilities`（只剩 `Hct`） |

`release` 运行时 classpath **已无 `androidx.compose.material3`**
（可用 `./gradlew :app:dependencies --configuration releaseRuntimeClasspath | grep material3` 复核；
第二轮结束时 `app/src` 内 `import androidx.compose.material*` 为 **0**）。

### 关键工具链事实

- **不需要 Kotlin 2.3**。库的 README 写 Kotlin 2.3，但 Mochi 0.3.0 的 AAR 用 Kotlin 2.2 元数据就能消费；本项目维持 Kotlin 2.2.10 / AGP 9.2.1 / Compose BOM 2026.02.01，**一个版本都没升**。
- **0.3.0 与 `main` 分支 API 不同**。`main` 是 `0.4.0-SNAPSHOT`，多出 `MochiHapticSpec`、Lucide 图标、`MochiSectionHeader` 等。**所有 API 以 0.3.0 的 AAR 为准**，不要去读 `main` 的文档。
- **0.3.0 的图标集是 Ionicons，不是 Lucide**。`mochi-icons` 0.3.0 的 assets 只有 `ionicons.txt`（515 个基础名），公开 API 是 `MochiIonicon`。
- **查 API 的正确姿势**：`javap -cp <aar>/classes.jar ui.feice.mochi.basic.MochiXxxKt`。
  第二轮确认过的几个签名要点：
  - `MochiSegmentedControl(selectedIndex, onSelect, items: ImmutableList<String>, …)`
  - `MochiBarIconButton` **没有** `contentDescription` 参数（第二个是 `modifier`）；说明走 `Modifier.semantics`
  - 0.3.0 **没有** `MochiFloatingActionButtonKt`，FAB 只能自绘

---

## 5. `ui/theme/` 对应层速查

| 文件 | 提供 | 说明 |
|---|---|---|
| `MochiMapping.kt` | `AppSurface`、`contentColorFor`、**完整 M3→Mochi 对照表** | 新增画面先查这张表 |
| `AppScaffold.kt` | `AppScaffold` | 保留 `Scaffold` 的 `innerPadding`；顶栏仍 64dp，**内容起点一个像素没动**；**底部内距是 0** |
| `AppText.kt` | `AppText` | Mochi `Text` 没有 `fontWeight` / `textAlign`，这个补上（折进 `TextStyle`） |
| `MochiShims.kt` | `AppIcon`、`AppIconButton`、`AppSwitch`、`AppChip`、`AppContentChip`、`AppSegmented`、`toggleableItem`（**已废弃，勿用**） | 保持 M3 的调用惯性 |
| `AppDialogs.kt` | `AppAlertDialog`、**`AppSheetBody`**、`AppSnackbarHostState`、`AppSnackbarHost` | 面板正文一律 `AppSheetBody` |
| `AppDividers.kt` | `AppDivider`、`AppVerticalDivider` | Mochi 0.3.0 没有分隔线组件 |
| `AppMotion.kt` | `AppMotion.fastSpatial<T>()` 等 6 个 | Mochi 的 token 静态类型是 `FiniteAnimationSpec<Float>`；需要 `IntOffset`/`IntSize`/`Color` 时用这个转，**读同一组阻尼与劲度**，曲线不变 |
| `AppIcons.kt` | 71 个图标名常量 | 每个名字都对照 `ionicons-index.txt` 验证过 |
| `Theme.kt` | `MDEditorTheme` | 莫奈取色改为读 `system_accent1_500`（走 `LocalResources`），仍只当种子色交给 Mochi 派生 |

### `AppMotion` 的用法要点

`MochiTheme.motionScheme` 是 `@Composable` getter。以下场合**必须先取成 `val`**：

- `AnimatedVisibility` / `AnimatedContent` 的 `enter` / `exit` / `transitionSpec`（普通 lambda）
- `LaunchedEffect` / 协程体
- `Modifier.drawBehind {}` / `graphicsLayer {}`

```kotlin
// ✅
val spec = AppMotion.fastSpatial<Float>()
LaunchedEffect(x) { anim.animateTo(1f, spec) }

// ❌ 编译不过
LaunchedEffect(x) { anim.animateTo(1f, AppMotion.fastSpatial<Float>()) }
```

还要注意 `fadeIn`/`fadeOut`/`scaleIn`/`scaleOut` 要 `Float`，`slideIn*/slideOut*`/`expand*/shrink*` 要 `IntOffset`/`IntSize`，`animateColorAsState` 要 `Color`。

---

## 6. 迁移脚本留下的「静默内容丢失」类型（引以为戒）

自动改写脚本在处理「参数列表跨行」或「尾随 lambda」时，会把整段调用吞掉。**编译器只报语法错误，看不出少了什么功能**。

| 类型 | 案例 | 后果 |
|---|---|---|
| 整块槽位消失 | `Scaffold(floatingActionButton=…)` | 首页新增按钮（加号+菜单）完全没了，**无法新建笔记** |
| 参数被吞 | `Surface(shape=…)`、`OutlinedTextField(label=…)` | 圆角/标签消失（见坑一） |
| 元件内部行丢失 | `ReaderTextAction` 的大字行、`ReaderToc` 的章节标题行 | 字号按钮只剩小字、**目录读不出章节名** |
| **整个点击回调丢失** | `FabMenuItem` 收了 `onClick` 却没接上 `clickable` | **两个主页的加号选单按不动**（第二轮才发现） |
| **内容为空壳** | `FormatChip` 的 `Box { }` 是空的，`label` 从未绘制 | **FORMAT 面板 25 个 chip 全是空白圆**（第二轮才发现） |

**验收方法（重要）**：改这类代码后，不要只看「编译通过」：

```powershell
# 1) 全仓搜「声明了但没人用」的参数与空 lambda
# 2) 装机后逐页截图肉眼核对：首页 / 编辑器 / 阅读器 / 设置 / 书库 / 每个弹出面板
adb shell 'uiautomator dump /sdcard/ui.xml && cat /sdcard/ui.xml'
```

第二轮正是靠「打开 More 面板截图」才发现标题被圆角切掉、以及 `Layo/ut` 被压断的。

---

## 7. 构建与门禁

```powershell
.\gradlew.bat assembleDebug      # ✅ 通过
.\gradlew.bat test               # ✅ 292 用例 / 0 失败（基线 292）
.\gradlew.bat lintDebug          # ✅ 0 error / 30 warning
.\gradlew.bat assembleRelease    # ✅ 44.1 MB
python tools\bump_version.py
python tools\install_apk.py      # 68 → 69 → 70 均实测成功
```

`DarkSurfacesTest` 有一处断言在迁移时改过，**不是放宽标准**：

- 原断言把 `surfaceBright` / `surfaceVariant` 也排进容器色阶比较。
- Mochi 用 `ColorSpec.SPEC_2025`，深色下 `surfaceVariant`（≈22.8）**确实暗于** `surfaceBright`（≈26.1）——这是配色库的既定输出，不是抬阶造成的。
- 改为只比容器六层（lowest → surface → low → container → high → highest），并**另加一条断言**确保这两个角色不会掉到容器阶层之下。

---

## 8. 未验证 / 已知差异（交给使用者验收）

### 需要你确认的（第二轮）

按 AGENTS 第 9 条，**手感与主观观感一律交给使用者**，AI 只做可量化的静态测量。以下未验证：

1. **分段控制器的换项手感**：果冻拉伸幅度、按住拖动选中的跟手度、换档轻震。
2. **头像缩小 vs 侧栏放大**的对比是否读得出来（这是两个相反方向，需要并排看）。
3. **卡片长按的波形扩散**与回弹速度。
4. **抽屉 12 行的行高**：`MochiSidebarItem` 与 M3 `NavigationDrawerItem` 的固有高度不同，
   用 12dp 内距对齐了左右边缘，但每行高度仍有细微差异。
5. **深色 ↔ 浅色的 Oklab 过场**、莫奈取色换壁纸后的观感、字号放到最大的排版。
6. 阅读器「Font」面板：WebView 正文会吞掉居中点击，`adb input tap` 很难稳定唤出，
   第二轮只验证了代码与「更多」面板，**没有截图确认过 Font 面板本体**。

### 已知的等价替代（不是 bug）

| 位置 | M3 | 现在 | 差异 |
|---|---|---|---|
| `ProfileScreen` 输入框 | `OutlinedTextField(label=…)` | `MochiTextField(placeholder=…)` | 空值时位置相同；**已输入后标签不再浮到上缘** |
| `LibraryScreen` 扫描中 | `LinearProgressIndicator()`（无限循环） | `MochiProgressBar(progress = 0f)` | Mochi 没有不确定进度的横条，扫描时显示空轨道 |
| 两个 FAB（首页 / 书库） | M3 `FloatingActionButton` | 自绘 + `pressRipple` + `pressScale` | **0.3.0 没有 FAB 组件**；几何位置一致，无 elevation |
| 欢迎页九瓣底座 | `MaterialShapes.Cookie9Sided` | `MochiSuperellipse()` | 轮廓不同（Mochi 没有多瓣形状） |
| 设置页单选 | `Switch`（只显示状态） | `MochiSwitch(onCheckedChange = null)` | 一致 |
| 字型预览 chip | `FilterChip` | `AppContentChip`（`MochiButton` 内容槽） | `MochiChip` 的 label 是固定字级，画不出「用该字型显示名字」 |

---

## 9. 下一次改 UI 的检查清单

1. 先看 `ui/theme/MochiMapping.kt` 顶部的对照表。
2. 原件是 `Surface` / `Card` → 用 `AppSurface` 并**记得传 `shape`**；但**不要**在调用点再 `.clip(同一个shape)`（双裁切）。
3. 原件是 `ModalBottomSheet` → 用 `MochiSheet` 并**记得 `show()`**；面板正文一律放进 `AppSheetBody`，**且只放一层**。
4. 图标 → 在 `AppIcons` 里加常量（先确认 Ionicons 有这个名），不要写裸字符串。
5. 需要字形粗细/居中 → `AppText`，不是 `Text`。
6. `AppMotion` 在非组合上下文 → 先取 `val`。
7. **按钮一律用 Mochi 原件**：`MochiButton` / `MochiIconButton` / `MochiBarIconButton` / `MochiChip` /
   `MochiListRow` / `MochiSidebarItem` / `MochiSegmentedControl` / `MochiSwitch` / `MochiCheckbox` / `MochiAvatar`。
   自绘 `Row` + `clickable(indication = null)` 只在**真的画不出** Mochi 的控件时才允许，
   而且必须配同一个 `InteractionSource` 的 `pressRipple` 且形状与外框相同。
8. **裸 `clickable` 不许留默认 indication**：那是 Compose 的平黑矩形，不跟圆角，
   在 `AppSurface(shape = …)` 上会从圆角外溢。
9. **一组互斥选项用 `AppSegmented`**，不要用两颗按钮拼——那不是分段控制器。
10. **贴底的东西自己吃 `navigationBarsPadding()`**：`AppScaffold` 的 `innerPadding` 只有顶部；
    `MochiSheet` 的库自己补了底部，所以面板体内不要再写（写了也是 0）。
11. **条状容器不传 `shape`**：`CircleShape` 只给真正的胶囊与圆形。
12. 改完跑 `test` + `lintDebug`，**并且装机截图核对每个弹出面板**——两轮问题全都是编译通过但真机不对。
