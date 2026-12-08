# Mochi 迁移交接文档

> 迁移目标：把前端从 Material 3 Expressive 换成 [`feice11/mochi-compose`](https://github.com/feice11/mochi-compose) 0.3.0，**所有界面严格套用该库的组件**，且**排版不变**。
>
> | 阶段 | 日期 | 装机版本 | 内容 |
> |---|---|---|---|
> | 第一轮：换库 | 2026-12-08 | `versionCode 68 / 2.2.0-test.10` | Material 3 → Mochi，2.2 万行调用点 |
> | 第二轮：补圆角与面板 | 2026-12-08 | `versionCode 70 / 2.2.0-test.12` | 面板/弹窗避让圆角、剩余按钮换 Mochi、底部小白条、按压语义 |
> | 第三轮：顶栏两钮缩放 | 2026-12-08 | `versionCode 73 / 2.2.0-test.15` | 顶栏展开钮与头像按同一比例缩小，按住放大回原尺寸 |
> | 第三轮续：多选顶栏 | 2026-12-08 | `versionCode 74 / 2.2.0-test.16` | 长按进入多选后的关闭/分享/导出/删除同样缩小 |
> | 第四轮：滚动与转场 | 2026-12-08 | `versionCode 77 / 2.2.0-test.19` | 全页弹簧 overscroll、FAB 右侧移出、笔记从卡片放大与缩回 |
> | 第五轮：换 Mochi 导航 | 2026-12-08 | `versionCode 78 / 2.2.0-test.20` | 卡片打开改用 `MochiNavHost` + `mochiNavSource`（最小验证：只接主页⇄编辑器） |
> | 第六轮：全量换导航 | 2026-12-08 | `versionCode 79 / 2.2.0-test.21` | 19 个目的地全部进 `MochiNavigator`，删掉 Nav3 的 `NavDisplay` 与沉浸层浮层 |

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
| **顶栏两钮**（`TopBarCircleButton`、顶栏 `Avatar`） | `1 / PRESSED_SCALE ≈ 1.136`（**放大**） | 静止就小，按住回到原本的 48dp |
| **多选顶栏动作钮**（`TopBarTextButton`） | 同上 `1 / PRESSED_SCALE` | 同上；与搜索态那两颗同尺寸、同手感 |
| 侧栏/统计页圆钮（`RailButton`） | Mochi 预设 `1.08`（**放大**） | 「打开 / 推出去」 |
| 卡片 | `CARD_PRESSED_SCALE = 0.94` + `minPressHoldMs = 140` | 面积大，回缩要克制但必须留够时间 |

头像改走 `MochiIconButton(behavior = MochiButtonDefaults.behavior(pressScale = PRESSED_SCALE, maxGrow = 2.dp))`
+ `MochiAvatar`，不再自绘 `AppSurface` + `pressRipple`（那是第二套按壓语义）。
圆钮的 `maxGrow = 2.dp` 是为了让放大时长不出硬边。

### 第三轮：顶栏两钮「静止缩小、按住还原」

顶栏搜索胶囊左右两端原本各是一颗 48dp 圆钮（展开侧栏 / 头像），静止状态太抢眼。
现在**两颗共用同一组常量**（`ui/component/HomeChrome.kt`）：

```kotlin
val TopBarButtonSize     = Space.s600 * PRESSED_SCALE   // 48dp × 0.88 = 42.24dp
val TopBarButtonIconSize = Space.s300 * PRESSED_SCALE   // 24dp × 0.88 = 21.12dp
val TopBarPressScale     = 1f / PRESSED_SCALE           // ≈ 1.136，按住放大回 48dp
val TopBarButtonMaxGrow  = 4.dp
```

真机静态测量（PHY110 / 1080×2376 / 480dpi，即 3px = 1dp）：两颗圆形都在
**127px = 42.33dp**，按 `1/0.88` 换算为 **144.3px = 48.11dp**——与「未修改时的 48dp」一致。

**三个必须知道的点：**

1. **缩放只动绘制、不动版面。** 顶栏是 `Row` + `weight(1f)` 的搜索胶囊；若把缩小
   做成「版面变小」、按下去再改版面，胶囊宽度会跟着跳，按一下整条搜索栏都抖一下。
   Mochi 的按壓反馈本来就是 `graphicsLayer` 缩放，沿用同一机制。
2. **`maxGrow` 会被 Mochi 钳住。** `ButtonVisual.getTargetScale()` 把倍率钳在
   `1 + 2 × maxGrow / 按钮宽度`。42.24dp 的钮要放到 1.136 倍，每边至少需 2.9dp；
   这里取 4dp（Mochi `behavior()` 的默认值）。**改 `TopBarButtonSize` 时必须重算这一项**，
   否则按下去会静静停在 `1 + 2×2/42 ≈ 1.09`，看起来像没放大。
3. **Mochi 的按钮尺寸 = 热区**，没有 M3 的 `minimumInteractiveComponentSize` 外扩。
   所以 `Avatar` 多了一个 `touchSize` 参数：它预设抬到 48dp（侧栏那颗 40dp 头像因此
   仍有 48dp 热区），顶栏把它一并降成 `TopBarButtonSize` 才能真的缩小。
   `uiautomator dump` 报的 `bounds` 是 **Compose 语义树抬到 48dp 的值**，不是实际绘制尺寸；
   量真实大小要读 `screencap` 的像素。

#### 同一轮：长按卡片进入多选后，顶栏动作钮也要跟着缩小

长按笔记卡片（或书库里的书）会切到 `SelectionTopBar`——「关闭 / 已选 N 项 / 分享 / 导出 /
删除」。这条栏是**同一根顶栏的另一种面貌**，所以小钮必须同尺寸，否则切进多选时
那颗 48dp 会突然比旁边的 42.24dp 大一圈。

新增 `TopBarTextButton`（同样在 `HomeChrome.kt`）：

```kotlin
@Composable
fun TopBarTextButton(onClick: () -> Unit, content: @Composable () -> Unit)
```

- **尺寸、`pressScale`、`maxGrow` 全部读同一组 `TopBar*` 常量**，没有第二份数字。
- **样式是 `MochiButtonStyle.Text`（无底色），不是 Tonal。** 多选顶栏原本的四个动作
  就是 Text 样式；直接换成 `TopBarCircleButton` 会多出四颗圆底，整条栏变得很吵。
- **颜色留在呼叫端。** 删除钮是 `MochiTheme.colorScheme.error`、其余是默认色——
  颜色是语义，尺寸与手感才由这个共用元件统一。所以它收的是画好的 `content`，
  不自作主张决定 `tint`。
- 图标统一 `Modifier.size(TopBarButtonIconSize)`（21.12dp）。`MochiIonicon` 默认是 22dp，
  不改的话静止时图标几乎顶满 42.24dp 的圆，看起来比平常态那两颗更粗。

改动点：`SelectionTopBar` 内的关闭／删除，以及两个页面的 `secondaryActions` 插槽
（笔记页：分享＋导出；书库：分享）。

---

## 2.5 第四轮：滚动回弹、FAB 出场、卡片转场

### 一、全页面的弹簧 overscroll

以前滑到顶／底再继续滑，用的是 Compose 自带的 overscroll：API 31+ 是拉伸、
更旧的版本是蓝色波纹，两者都没有回弹。现在**全局**换成 Mochi 的实现：

```kotlin
// ui/theme/Theme.kt，MDEditorTheme 内、MochiTheme 外层
ProvideMochiOverscroll {
    MochiTheme(…)
}
```

`ProvideMochiOverscroll` 做的事只是把 `LocalOverscrollFactory` 换成
`MochiOverscrollFactory`。因为 Compose 的滚动容器都从那个 CompositionLocal 取效果，
**一次覆盖全部**：`LazyColumn`、`LazyVerticalStaggeredGrid`、`verticalScroll`、
`LazyRow`… 不需要在 30 几个调用点各挂一次，新加的页面也自动继承。

spec 用 Mochi 默认（`rubberBand 0.65 / stiffness 150 / dampingRatio 1`）。
**damping 1 是临界阻尼**：拉到底松手会滑回原位、不来回震荡——要的是「弹簧」不是「弹跳」。
手感只在这一个地方调，别在单个页面自己再套一层。

### 二、FAB 多选时从右侧移出

两个主页的加号以前是「多选时 `if` 不画」＝硬切。现在改成横向推出／推回：

```kotlin
// 笔记页 FabOverlay / 书库页 FAB
enter = fadeIn(defaultEffects) + slideInHorizontally(defaultSpatial) { it }
exit  = fadeOut(fastEffects)    + slideOutHorizontally(fastSpatial) { it }
```

`targetOffsetX = { it }` 就是「往右推出去一整条自己的宽度」；`it` 是**这个组件自己的宽**，
所以外面那层 `Modifier.fillMaxSize()` 不会让位移变成整屏宽。

`slideInHorizontally` 收 `Int` 位移，要 `IntOffset` 型别的 spec
（`AppMotion.defaultSpatial<IntOffset>()`），不是 `Float`——这是换库后最常见的类型错误。

### 三、笔记「从卡片放大、缩回卡片」

要求：点某张卡 → 编辑器**从那张卡**放大；返回 → 缩回**同一张卡**。
不是所有笔记都从左上角（视觉上接近屏幕中心）冒出来。

**为什么没用 Mochi 的 `mochiNavSharedElement`**：它绑定 `LocalMochiNavigator` /
`MochiNavEntry` 那一套（`MochiNavigatorKt.LocalMochiNavigator`），而本项目的编辑器是
**Nav3 浮层**、根本不是 Mochi 的导航器。硬接进去要重写整个导航结构，代价远大于收益。
所以改用几何信息 + Compose 转场，动画曲线仍取 Mochi 的 spatial/effects spring。

实现分三段：

1. **卡片记下自己的位置**（`ui/component/CardOpenBounds.kt`）
   `Modifier.trackCardBounds { rect -> … }` 走 `onGloballyPositioned` +
   `boundsInWindow()`。每张卡各记一份（`mutableMapOf<String, Rect>`，key 是笔记 id）——
   共用一份的话，最后布局的那张会盖掉所有卡，点第一张却从第三张放大。
   这份 map 是**普通** mutable map，不是 snapshot state：滚动时每格都在写，
   做成 state 会让整页每次都重组。
2. **点击时交给转场层**（`MainScreen.onNoteOpen` → `CardOpenState.capture`）。
   与 `onNoteClick` 分成两个回调：前者回答「开哪一篇」（必选），
   后者回答「从哪个矩形长出来」（搜索页、统计页没有卡片，传 `null` 即可）。
3. **编辑器转场用它当起点**（`MainActivity` 的 `immersive` `AnimatedContent`）
   - 缩放比例 = `卡片高度 / 窗口高度`，钳在 `0.15–1`。用实测比例而不是固定常数，
     小卡就从小尺寸长出来、大卡几乎不动，视觉上永远是「这一张长大的」。
   - **支点落在卡片中心**：`TransformOrigin(rect.center.x / 窗口宽, rect.center.y / 窗口高)`。
     少了这一步，无论点哪一张都从屏幕中心放大——就是这次要修的现象。
   - 进 `default` / 退 `fast` 两组 spatial spring，与既有「退场比进场快」一致。

**两个坑：**

- `TransformOrigin` 是 value class，`TransformOrigin(x, y)` 是**顶层工厂函数**
  （不在 `androidx.compose.ui.graphics.TransformOrigin` 底下），而且**只能用位置参数**；
  写 `x = …` 会解析到 internal 构造器，报 “Cannot access constructor”。
- 关闭时**不要**在 `onPop` 里 `cardOpen.clear()`。返回的转场正是靠这个矩形「缩回那张卡」，
  而 `clear()` 会立刻触发重组；转场在同一帧起跑，很容易读到已清空的值，
  于是退场退回成淡出——表现为「返回时没有缩回卡片」。
  正确做法是**每次打开都显式覆盖**：卡片入口写矩形，其余入口（搜索页、统计页、
  书库笔记列、新建笔记、统计页的「最近笔记」）写 `null`。

没有卡片起点时（搜索页、统计页、新建笔记对话框）**保留原来的转场**：
平板只淡入淡出，手机淡入 + 1/6 屏横向位移。

### 四、第五轮：改用 Mochi 自己的导航（取代上面那套快照方案）

**上面那套「量矩形快照 + 按比例缩放」是错的，已废弃并删除**（`CardOpenBounds.kt` 已移除）。
真机反馈是「只有第一次打开跟随、之后都不跟随，而且跟得不紧、像乱开乱关」——
这是快照方案的天花板，不是参数没调好：

- 快照是**死的**。卡片一滚动、多选一变、列表一重组，它就和实际位置脱节；
  只有第一次（还没动过）恰好对得上。
- 「按比例缩放 + 一个支点」**不是形变**，只是把整屏当矩形缩一下，
  所以永远像从某个固定角落冒出来。

**Mochi 0.3.0 自带这套组件**，是官方为解决同一问题而设计的：

| API | 作用 |
|---|---|
| `rememberMochiNavigator(root)` | 建导航器 |
| `MochiNavHost(navigator, spec, corners) { route -> … }` | 宿主；内部用 `NavSourceElement` / `SharedHandle` 做几何过渡 |
| `mochiNavSource(key, cornerRadius, color)` | **标记源元素**（也就是笔记卡片） |
| `mochiSharedElement(key)` | 跨页共享元素（标题、封面这类） |
| `MochiNavDefaults.spec()` | 一整套 `open/close/cancel/underScale/backScale/sourceScrim/openMove`，配合源形变调过 |
| `MochiNavModifiers` | `mochiNavOccluder` / `mochiHideWhenCovered` |

它拿的是卡片**活的** `LayoutCoordinates` 与 `GraphicsLayer` 去插值，所以位置天然跟随、
开合天然对称。路由是 `push(route: String, from: String?)`（第二个参数叫 **`from`**，不是 `source`）。

#### 当前状态：最小验证，只接了一条跳

`MainActivity` 里 `NoteNavHost`（`ui/component/MochiNavBridge.kt`）只承载
**主页 ⇄ 编辑器**，其余 18 个目的地仍走 Nav3：

- 卡片：`Modifier.noteSource(key = note.id, cornerRadius = cardShape.radiusDp.dp)`
- 打开：`noteNavigator.push(route = mochiEditorRoute(note.id), from = note.id)`
- 返回：`noteNavigator.pop()`；另注册 `BackHandler(enabled = noteNavigator.canPop)`

**四个必须知道的点：**

1. **`noteSource` 必须在 `MochiNavHost` 内部才生效**——它读 `LocalMochiNavigator`。
   宿主不在时只是空壳（有 null 保护，不会崩）。
2. **编辑器不再进 `backStack`**，所以 `currentKey` 仍是 `Home`、`immersiveKey` 是 null。
   为此 `immersiveKey` 显式排除了 `NoteEditor`，并**另外**注册了 Mochi 的 BackHandler；
   漏掉的话按返回会直接退出 App。
3. **不要两套机制并存**：旧的 `onNoteOpen` / `cardBounds` / `cardOpen.capture(null)`
   全部删除。一边推 Mochi、一边喂快照，就会出现「乱开乱关」。
4. `MochiScreenCorners` 传 0：本项目是 edge-to-edge 透明系统栏，页面自己吃 inset；
   给窗口加圆角会在刘海机与手势条上露底色。

#### 下一步（尚未做）

若这次最小验证的手感达标，把剩下 18 个目的地搬进 `MochiNavHost`：
`NavKey` → route 字符串、`entryProvider` 的 `when` 重写成 `content(route)`、
沉浸层浮层与侧栏的层级关系按 `MochiNavHost` 的 `under/above` 重新表达。
那一步是换地基，改动面比这一轮大得多。

#### 第六轮：已完成全量替换

上面那段「下一步」已经做完了。**Nav3 的 `NavDisplay` 已完全移除**，
19 个目的地全部由 `MochiNavigator` 承载。

**结构变化：**

| 之前 | 现在 |
|---|---|
| `backStack: MutableList<NavKey>(Home)` | `MochiNavigator`（`rememberAppNavigator()`） |
| `NavDisplay(backStack, entryProvider = { when(key) … })` | `AppNavHost(navigator) { route -> when(decoded) … }` |
| 沉浸页另起一层 `AnimatedContent` 浮层 | 与普通页一样平铺；`MochiNavHost` 的上层 entry 天然盖住整窗 |
| `NavEntry(key, metadata = pageMetadata)` × 14 | 直接 `is Xxx -> { … }` |
| `pushSpec` / `popSpec` / `tablet*` / `homeMetadata` | 全删；转场由 `MochiNavDefaults.spec()` 决定 |
| `keepsSideBar()` 列三个例外 | `sidebarVisible = wideSidebar && currentKey is Home` |

**`NavKey` ⇄ route 的转换集中在 `MochiRoutes`（`ui/component/MochiNavBridge.kt`）：**

```kotlin
object MochiRoutes {
    fun encode(key: NavKey): String   // note/<id>、reader/<uri>?name=<书名>、pdf/<uri>
    fun decode(route: String): NavKey?  // 认不出回 null，不猜
}
```

三个必须记住的点：

1. **`decode` 只回 `null`、不回退成首页。** 漏接一条 route 时，宁可让那一跳
   什么都不显示（一眼看得出来），也不要默默渲染成首页——后者在真机上表现为
   「点了没反应」，是最难查的一种。`encode` 的 `else` 则直接 `error(...)`，
   让它在下一次点到时立刻炸出来。
2. **参数必须 URL-encode。** Uri 里一定有 `:` `/` `?`，书名里可能有 `+` `#` `%`；
   不编码会在分割 route 时被误当成结构字符。`MochiRoutesTest` 用真实样例锁住了这一点。
3. **`push` 的第二个参数叫 `from`，可空。** 从卡片打开传那张卡的 `noteSource` 键；
   其余入口传 `null`，Mochi 会走普通的推入转场。

**行为上的三处等价替换（不是 bug）：**

- 原来的 `pushPage` / `goHomeFromAnywhere` 语义是「先清到根页再推」，
  现在用 `navigator.popTo(0)` + `push(...)`。结果一样，但不要逐次 `pop()`——
  连续 pop 会在同一帧里推好几段转场。
- 返回键从两套（Nav3 去抖 + 沉浸层）合并成一套：`if (navigator.canPop)` + 去抖。
- 侧栏只在根页成立。旧版靠 `keepsSideBar()` 逐一列例外，现在反向写成
  「只有 `Home` 保留」——新增页面时不会漏。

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
.\gradlew.bat test               # ✅ 300 用例 / 0 失败（基线 300）
.\gradlew.bat lintDebug          # ✅ 0 error / 30 warning
.\gradlew.bat assembleRelease    # ✅ 44.1 MB
python tools\bump_version.py
python tools\install_apk.py      # 68 → 69 → 70 → 72 → 73 → 74 → 77 → 78 → 79 均实测成功
```

`DarkSurfacesTest` 有一处断言在迁移时改过，**不是放宽标准**：

- 原断言把 `surfaceBright` / `surfaceVariant` 也排进容器色阶比较。
- Mochi 用 `ColorSpec.SPEC_2025`，深色下 `surfaceVariant`（≈22.8）**确实暗于** `surfaceBright`（≈26.1）——这是配色库的既定输出，不是抬阶造成的。
- 改为只比容器六层（lowest → surface → low → container → high → highest），并**另加一条断言**确保这两个角色不会掉到容器阶层之下。

---

## 8. 未验证 / 已知差异（交给使用者验收）

### 需要你确认的（第六轮 · 全量）

这一轮换的是导航骨架，**回归面比前五轮加起来都大**。请重点走这几条：

1. **19 个目的地逐个进一遍**：抽屉的每一列、设置里每个子页、说明、作者、支持、
   名片、搜索、统计、统计设置、字典、主题、字体（含编辑器的「更多」入口）。
   任何一处「点了没反应」都说明那条 route 没接上。
2. **从卡片打开笔记**（第三～五轮的核心）：仍然要跟手、要缩回原卡。
3. **侧栏行为**：平板横屏时侧栏只在首页出现；进设置/说明/作者时**应该**收起
   （这一条我改了判断方式，是最需要你确认的语义变化）。
4. **返回键**：每一层都能退，退到首页再退才离开 App；连点两下不应抖。
5. **沉浸页**：编辑器/阅读器/PDF 仍要盖住整窗、不许露出侧栏。
6. 阅读器 → 字体/字典、编辑器 → 笔记背景这些**跨层 push** 回来时能正确回到原页。

### 需要你确认的（第五轮）

1. **卡片打开是否真的跟得紧了**：这是本轮唯一要验的事。重点看
   **第二次、第三次打开不同位置的卡片**——上一版就是只有第一次对。
   以及卡片滚动后再点、多选取消后再点。
2. **返回是否缩回原来那张卡**，而不是缩到屏幕中心或左上。
3. 打开到一半按返回，spring 反向是否顺滑。
4. 曲线与时长是否与 App 其余部分一致（用的是 `MochiNavDefaults.spec()` 官方默认，
   刻意没手调——这套数字是配合源形变调过的）。

验收通过后再谈把 18 个目的地全搬进 `MochiNavHost`。

### 需要你确认的（第四轮）

按 AGENTS 第 9 条，手感与主观观感交给使用者，AI 只做可量化的静态测量。以下未验证：

1. **弹簧 overscroll 的手感**：拉到底的阻尼够不够、松手回弹的速度，
   以及**是否所有页面都生效**（面板里的滚动、阅读器目录、统计横条等）。
   实现上是一次全局替换，理论上全覆盖，但只有真机能确认。
2. **FAB 移出／移回的节奏**：多选时往右推出去的方向感、取消多选回来的速度，
   以及移出过程中会不会短暂盖住顶栏的删除钮。
3. **卡片放大转场**：点不同位置的卡片，放大起点是否真的跟着那张卡走
   （这是本轮的核心诉求）；大卡／小卡的比例差异看起来是否自然；
   返回时是否**缩回原来那张卡**而不是缩到屏幕中心。
4. **从搜索页／统计页打开笔记**：应维持原来的横向推入，不应从上一张卡片的位置冒出。
5. 中途打断（打开到一半按返回）时 spring 的反向是否顺滑。

### 需要你确认的（第三轮）

按 AGENTS 第 9 条，**手感与主观观感一律交给使用者**，AI 只做可量化的静态测量。以下未验证：

1. **按住还原的手感**：静止 42.24dp → 按住 48dp 这一下够不够明显、松手回弹的节奏
   是否跟其他 Mochi 按钮一致（两者走同一个 spatial spring，差的是倍率）。
2. **顶栏两端是否真的读成「一对」**：左边展开钮与右边头像现在同尺寸、同倍率，
   但头像里是照片、展开钮是线条图标，静止时视觉重量可能仍不一样。
3. 大字号 + 短横屏时，42.24dp 会不会让胶囊两端的留白看起来比改前松。
4. **长按卡片进入多选后**：关闭/分享/导出/删除四颗是不是真的与搜索态那两颗读成同一套。
   这里只做了代码层统一（同一个 `TopBarTextButton` + 同一组常量），**没有截图核对**
   ——多选态需要长按触发，按 AGENTS 第 9 条不在 AI 的自测范围内。
5. 长按（`long press`）不是缩放的触发方式——按 GESTURE 语义，Mochi 的 `pressScale`
   跟的是 `PressInteraction`，**按住即放大、松手即回弹**，不需要也不会有额外的长按计时。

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
12. **顶栏两钮只改常量、不要各写一份**：`TopBarCircleButton`（搜索态）、顶栏的 `Avatar`、
    以及 `TopBarTextButton`（多选态）共用
    `TopBarButtonSize` / `TopBarPressScale` / `TopBarButtonMaxGrow` / `TopBarButtonIconSize`。
    **改尺寸必须同时重算 `maxGrow`**（Mochi 会钳住倍率，见第 2 节第三轮说明）。
    另外别忘了 `Avatar` 的 `touchSize` 要跟着传小，否则它会被抬回 48dp。
    新增任何顶栏小钮时，先问「这条栏是搜索态还是多选态」，再挑对应的那个元件，
    不要直接写裸 `MochiIconButton`——那会漏掉尺寸与按压力倍率。
13. **滚动回弹是全局的，不要在单个页面再套一层**：`ProvideMochiOverscroll` 在
    `MDEditorTheme` 里已经把 `LocalOverscrollFactory` 换掉，所有滚动容器自动继承。
14. **导航只有一套，不要并存**：全量之后所有目的地都走 `MochiNavigator`。
    新增目的地必须同时补 `MochiRoutes.encode` 与 `decode`（`MochiNavBridge.kt`），
    否则点了会抛 `MochiRoutes.encode 未覆盖的 NavKey`。`MochiRoutesTest`
    会守住往返一致性与 route 唯一性。
    **不要再引入 Nav3 的 `NavDisplay` / `NavEntry`**——两套栈并存正是
    「乱开乱关」「点了没反应」的来源。
15. 改完跑 `test` + `lintDebug`，**并且装机截图核对每个弹出面板**——几轮问题全都是编译通过但真机不对。
