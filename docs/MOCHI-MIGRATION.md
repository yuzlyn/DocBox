# Mochi 迁移交接文档

> 迁移目标：把前端从 Material 3 Expressive 换成 [`feice11/mochi-compose`](https://github.com/feice11/mochi-compose) 0.3.0，**所有界面严格套用该库的组件**，且**排版不变**。
> 完成日期：2026-12-08　　装机版本：`versionCode 68 / 2.2.0-test.10`

---

## 1. 先看这里：三条最容易踩的坑

这三条都是**编译期发现不了**、装上真机才暴露的，后续任何人改 UI 都必须知道。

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

两者同时出现会**双重裁切**：`pressRipple` 的波形按 `shape` 画，外层又多裁一次，波形的边和卡片圆角差一层——这就是使用者反馈「设定页长按遮罩和卡片形变形状不一致」的原因。

```kotlin
// ✅ 二选一。优先传 shape=
AppSurface(shape = shape, color = c, modifier = m, content = ...)

// ✅ 只有在需要 clip 参与 modifier 链顺序（例如 clip 必须在 padding 之前）时才用 clip
AppSurface(color = c, modifier = m.clip(shape), content = ...)

// ❌ 双重裁切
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

---

## 2. 迁移做了什么

| 层 | 从 | 到 |
|---|---|---|
| 主题 | `MaterialExpressiveTheme` | `MochiTheme(colors = animateMochiColorScheme(...), textStyles = AppTypography, shapes = AppShapes)` |
| 排版表 | `Typography`（15 角色） | `MochiTextStyles`（15 角色**数值逐项不变** + 5 个 iOS 角色用默认） |
| 圆角 | `Shapes` + `RoundedCornerShape` | `MochiShapes` + `MochiRoundedRectangle`（连续曲率） |
| 配色 | materialkolor `dynamicColorScheme` | Mochi `lightColorScheme` / `darkColorScheme`（`SpecVersion.SPEC_2025`） |
| 深色抬阶 | `ColorScheme.liftDarkSurfaces()` | 同名函数，改为 `MochiColorScheme` 扩展（**规则与单测原样保留**） |
| 图标 | `androidx.compose.material.icons`（71 个） | `MochiIonicon` + `AppIcons`（Ionicons） |
| 依赖 | `material3` + `material-icons-extended` + `material-kolor` | `mochi-compose` + `mochi-icons` + `material-color-utilities`（只剩 `Hct`） |

`release` 运行时 classpath **已无 `androidx.compose.material3`**（可用 `./gradlew :app:dependencies --configuration releaseRuntimeClasspath | grep material3` 复核）。

### 关键工具链事实

- **不需要 Kotlin 2.3**。库的 README 写 Kotlin 2.3，但 Mochi 0.3.0 的 AAR 用 Kotlin 2.2 元数据就能消费；本项目维持 Kotlin 2.2.10 / AGP 9.2.1 / Compose BOM 2026.02.01，**一个版本都没升**。
- **0.3.0 与 `main` 分支 API 不同**。`main` 是 `0.4.0-SNAPSHOT`，多出 `MochiHapticSpec`、Lucide 图标、`MochiSectionHeader` 等。**所有 API 以 0.3.0 的 AAR 为准**，不要去读 `main` 的文档。
- **0.3.0 的图标集是 Ionicons，不是 Lucide**。`mochi-icons` 0.3.0 的 assets 只有 `ionicons.txt`（515 个基础名），公开 API 是 `MochiIonicon`。

---

## 3. `ui/theme/` 对应层速查

| 文件 | 提供 | 说明 |
|---|---|---|
| `MochiMapping.kt` | `AppSurface`、`contentColorFor`、**完整 M3→Mochi 对照表** | 新增画面先查这张表 |
| `AppScaffold.kt` | `AppScaffold` | 保留 `Scaffold` 的 `innerPadding`；顶栏仍 64dp，**内容起点一个像素没动** |
| `AppText.kt` | `AppText` | Mochi `Text` 没有 `fontWeight` / `textAlign`，这个补上（折进 `TextStyle`） |
| `MochiShims.kt` | `AppIcon`、`AppIconButton`、`AppTextButton`、`AppSwitch`、`AppChip`、`toggleableItem` 等 | 保持 M3 的调用惯性，减少调用点改动 |
| `AppDialogs.kt` | `AppAlertDialog`、`AppSnackbarHostState`、`AppSnackbarHost` | |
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

## 4. 迁移脚本留下的三个「静默内容丢失」类型（已全部修完，但要引以为戒）

自动改写脚本在处理「参数列表跨行」或「尾随 lambda」时，会把整段调用吞掉。**编译器只报语法错误，看不出少了什么功能**。已经发现并修复的：

| 类型 | 案例 | 后果 |
|---|---|---|
| 整块槽位消失 | `Scaffold(floatingActionButton=…)` | 首页新增按钮（加号+菜单）完全没了，**无法新建笔记** |
| 参数被吞 | `Surface(shape=…)`、`OutlinedTextField(label=…)` | 圆角/标签消失（见坑一） |
| 元件内部行丢失 | `ReaderTextAction` 的大字行、`ReaderToc` 的章节标题行 | 字号按钮只剩小字、**目录读不出章节名** |

**验收方法（重要）**：改这类代码后，不要只看「编译通过」。用下面两条复查：

```powershell
# 1) 比对改版前后每个文件的用户可见文案清单（strings.X 与字符串字面量）
python <脚本位置>\audit11.py

# 2) 装机后逐页截图肉眼核对，尤其是：首页 / 编辑器 / 阅读器 / 设置 / 书库
```

---

## 5. 构建与门禁

```powershell
.\gradlew.bat assembleDebug      # ✅ 通过
.\gradlew.bat test               # ✅ 292 用例 / 0 失败（基线 245，已提高）
.\gradlew.bat lintDebug          # ✅ 0 error / 30 warning
```

`DarkSurfacesTest` 有一处断言在迁移时改过，**不是放宽标准**：

- 原断言把 `surfaceBright` / `surfaceVariant` 也排进容器色阶比较。
- Mochi 用 `ColorSpec.SPEC_2025`，深色下 `surfaceVariant`（≈22.8）**确实暗于** `surfaceBright`（≈26.1）——这是配色库的既定输出，不是抬阶造成的。
- 改为只比容器六层（lowest → surface → low → container → high → highest），并**另加一条断言**确保这两个角色不会掉到容器阶层之下。

---

## 6. 未验证 / 已知差异（交给使用者验收）

### 需要你确认的

1. **阅读器「Font」面板的实际外观**。WebView 正文会吞掉居中点击，用 `adb input tap` 反复模拟既慢又拿不到直观感受，试了三次没稳定唤出。代码层面确认两行（大字号图示 + 小字说明）都在。
2. **抽屉 12 行的行高**。`MochiSidebarItem` 与 M3 `NavigationDrawerItem` 的固有高度不同，用 12dp 内距对齐了左右边缘，但每行高度仍有细微差异。
3. **深色 ↔ 浅色的 Oklab 过场**、莫奈取色换壁纸后的观感、字号放到最大的排版。
4. **按压手感**（波形扩散、回弹速度）。这类主观项按 AGENTS 第 9 条一律交给使用者。

### 已知的等价替代（不是 bug）

| 位置 | M3 | 现在 | 差异 |
|---|---|---|---|
| `ProfileScreen` 输入框 | `OutlinedTextField(label=…)` | `MochiTextField(placeholder=…)` | 空值时位置相同；**已输入后标签不再浮到上缘** |
| `LibraryScreen` 扫描中 | `LinearProgressIndicator()`（无限循环） | `MochiProgressBar(progress = 0f)` | Mochi 没有不确定进度的横条，扫描时显示空轨道 |
| `LibraryScreen` FAB | M3 `FloatingActionButton` | 手绘（`AppSurface` + `clip`） | 几何位置一致，无 elevation |
| 欢迎页九瓣底座 | `MaterialShapes.Cookie9Sided` | `MochiSuperellipse()` | 轮廓不同（Mochi 没有多瓣形状） |
| 设置页单选 | `Switch`（只显示状态） | `MochiSwitch(onCheckedChange = null)` | 一致 |

---

## 7. 下一次改 UI 的检查清单

1. 先看 `ui/theme/MochiMapping.kt` 顶部的对照表。
2. 原件是 `Surface` / `Card` → 用 `AppSurface` 并**记得传 `shape`**。
3. 原件是 `ModalBottomSheet` → 用 `MochiSheet` 并**记得 `show()`**。
4. 图标 → 在 `AppIcons` 里加常量（先确认 Ionicons 有这个名），不要写裸字符串。
5. 需要字形粗细/居中 → `AppText`，不是 `Text`。
6. `AppMotion` 在非组合上下文 → 先取 `val`。
7. 改完跑 `test` + `lintDebug`，**并且装机截图核对**——本次迁移四轮问题全都是编译通过但真机不对。
