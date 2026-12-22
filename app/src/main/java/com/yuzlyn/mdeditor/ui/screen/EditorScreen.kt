package com.yuzlyn.mdeditor.ui.screen

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yuzlyn.mdeditor.data.ImageInsertResult
import com.yuzlyn.mdeditor.data.NoteSaveState
import com.yuzlyn.mdeditor.data.export.CardPosition
import com.yuzlyn.mdeditor.data.export.ExportCard
import com.yuzlyn.mdeditor.data.export.ExportTheme
import com.yuzlyn.mdeditor.data.export.NoteExportFormat
import com.yuzlyn.mdeditor.data.export.NoteExportManager
import com.yuzlyn.mdeditor.data.export.buildExportCard
import com.yuzlyn.mdeditor.data.fonts.FontStore
import com.yuzlyn.mdeditor.data.importer.ImportFormat
import com.yuzlyn.mdeditor.data.note.TaskLines
import com.yuzlyn.mdeditor.data.preview.rememberPreviewPalette
import com.yuzlyn.mdeditor.data.profile.ProfileData
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.NoteBackground
import com.yuzlyn.mdeditor.data.settings.NoteBackgroundInk
import com.yuzlyn.mdeditor.data.settings.WritingGuide
import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import com.yuzlyn.mdeditor.ui.component.CELL_PITCH_EM
import com.yuzlyn.mdeditor.ui.component.EditHistory
import com.yuzlyn.mdeditor.ui.component.EditSnapshot
import com.yuzlyn.mdeditor.ui.component.EditorBringIntoViewSpec
import com.yuzlyn.mdeditor.ui.component.HorizontalCellText
import com.yuzlyn.mdeditor.ui.component.ROW_PITCH_EM
import com.yuzlyn.mdeditor.ui.component.RuledBackground
import com.yuzlyn.mdeditor.ui.component.TaskCheckboxOverlay
import com.yuzlyn.mdeditor.ui.component.TaskListTransformation
import com.yuzlyn.mdeditor.ui.component.VerticalBodyEditor
import com.yuzlyn.mdeditor.ui.component.buildHCellLayout
import com.yuzlyn.mdeditor.ui.component.caretScrollDelta
import com.yuzlyn.mdeditor.ui.component.cellNavigation
import com.yuzlyn.mdeditor.ui.component.clampScrollTarget
import com.yuzlyn.mdeditor.ui.component.drawEditorCaret
import com.yuzlyn.mdeditor.ui.component.editorRightClick
import com.yuzlyn.mdeditor.ui.component.measuredLineAdvance
import com.yuzlyn.mdeditor.ui.component.moveCaret
import com.yuzlyn.mdeditor.ui.component.rememberGridInk
import com.yuzlyn.mdeditor.ui.component.rememberSmoothCaret
import com.yuzlyn.mdeditor.ui.i18n.AppStrings
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.imageInsertError
import com.yuzlyn.mdeditor.ui.preview.MarkdownPreview
import com.yuzlyn.mdeditor.ui.preview.PreviewSettingsDialog
import com.yuzlyn.mdeditor.ui.theme.AppChip
import com.yuzlyn.mdeditor.ui.theme.AppContentChip
import com.yuzlyn.mdeditor.ui.theme.AppDivider
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import com.yuzlyn.mdeditor.ui.theme.AppMotion
import com.yuzlyn.mdeditor.ui.theme.AppSegmented
import com.yuzlyn.mdeditor.ui.theme.AppSheet
import com.yuzlyn.mdeditor.ui.theme.AppSheetBody
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.FixedColors
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.appNavigationBarsPadding
import com.yuzlyn.mdeditor.ui.theme.appScrollPadding
import com.yuzlyn.mdeditor.ui.theme.noteFontFamily
import com.yuzlyn.mdeditor.ui.viewmodel.FileViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiToastHost
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.basic.rememberMochiToastState
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransitions
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.theme.MochiTheme

internal enum class FormatAction(
    val badge: String,
    val prefix: String? = null,
    val wrap: Pair<String, String>? = null,
    val snippet: String? = null,
) {
    H1("H1", prefix = "# "),
    H2("H2", prefix = "## "),
    H3("H3", prefix = "### "),
    BOLD("B", wrap = "**" to "**"),
    ITALIC("I", wrap = "*" to "*"),
    STRIKE("S", wrap = "~~" to "~~"),
    HIGHLIGHT("==", wrap = "==" to "=="),
    INLINE_CODE("<>", wrap = "`" to "`"),
    QUOTE(">", prefix = "> "),
    BULLET("•", prefix = "- "),
    ORDERED("1.", prefix = "1. "),
    TASK("☑", prefix = "- [ ] "),
    MATH("∑", wrap = "\u0024" to "\u0024"),
    MATH_BLOCK("$$", snippet = "\u0024\u0024\n\\sum_{i=1}^{n} i = \\frac{n(n+1)}{2}\n\u0024\u0024"),
}

/** 選單上的名字。枚舉本身不帶字，換語言時不必重建一張表。 */
internal fun FormatAction.label(strings: AppStrings): String =
    when (this) {
        FormatAction.H1 -> strings.editorFormatH1
        FormatAction.H2 -> strings.editorFormatH2
        FormatAction.H3 -> strings.editorFormatH3
        FormatAction.BOLD -> strings.editorFormatBold
        FormatAction.ITALIC -> strings.editorFormatItalic
        FormatAction.STRIKE -> strings.editorFormatStrike
        FormatAction.HIGHLIGHT -> strings.editorFormatHighlight
        FormatAction.INLINE_CODE -> strings.editorFormatInlineCode
        FormatAction.QUOTE -> strings.editorFormatQuote
        FormatAction.BULLET -> strings.editorFormatBullet
        FormatAction.ORDERED -> strings.editorFormatOrdered
        FormatAction.TASK -> strings.editorFormatTask
        FormatAction.MATH -> strings.editorFormatMath
        FormatAction.MATH_BLOCK -> strings.editorFormatMathBlock
    }

/** 沒選字時插進去的佔位文字，插入後會選中，直接打字就蓋掉。 */
private fun FormatAction.placeholder(strings: AppStrings): String =
    when (this) {
        FormatAction.BOLD -> strings.editorFormatBold
        FormatAction.ITALIC -> strings.editorFormatItalic
        FormatAction.STRIKE -> strings.editorFormatStrike
        FormatAction.HIGHLIGHT -> strings.editorFormatHighlight
        // 行內程式碼與數學的佔位是語法本身，不隨語言變。
        FormatAction.INLINE_CODE -> "code"
        FormatAction.MATH -> "E = mc^2"
        else -> ""
    }

// 圖示型別是 `String`（`AppIcons` 的名字）而不是 `ImageVector`：
// Mochi 的圖示在執行期由名字解析成 `ImageVector`，編譯期拿不到常數。
private enum class InsertAction(val icon: String, val snippet: String) {
    IMAGE(AppIcons.Image, ""),
    CODE(AppIcons.Code, "```kotlin\n// code\n```"),
    TABLE(AppIcons.TableChart, "| Column | Column |\n| :--- | ---: |\n| Cell | Cell |"),
    LINK(AppIcons.Link, "[文字](https://example.com)"),
    RULE(AppIcons.HorizontalRule, "---"),
}

/** 插入選單上的名字；帶進來的表格與連結範例本身是 Markdown 語法，不動。 */
private fun InsertAction.label(strings: AppStrings): String =
    when (this) {
        InsertAction.IMAGE -> strings.image
        InsertAction.CODE -> strings.codeBlock
        InsertAction.TABLE -> strings.table
        InsertAction.LINK -> strings.link
        InsertAction.RULE -> strings.divider
    }

private enum class EditorSheet {
    INSERT,
    STYLE,
    FORMAT,
    MORE,
    EXPORT,
}

/** 匯出面板的兩種模式：直接分享，或存到使用者選的位置。 */
private enum class ExportMode {
    SHARE,
    SAVE_COPY,
}

/** 等使用者選完儲存位置後才寫入的內容。 */
private data class PendingCopy(val bytes: ByteArray, val mimeType: String)

/** CreateDocument 的輸入：檔名與 MIME 都由呼叫端決定，一支 launcher 就能支援多種格式。 */
private data class DocumentRequest(val fileName: String, val mimeType: String)

/** 匯出面板每一列左側的圖示；同 [InsertAction]，型別是 Mochi 的圖示名 `String`。 */
private val NoteExportFormat.icon: String
    get() =
        when (this) {
            NoteExportFormat.MARKDOWN -> AppIcons.Code
            NoteExportFormat.TEXT -> AppIcons.Notes
            NoteExportFormat.WORD -> AppIcons.Description
            NoteExportFormat.PDF -> AppIcons.PictureAsPdf
            NoteExportFormat.IMAGE -> AppIcons.Image
        }

/** 匯出格式在選單上的名字；Markdown 是格式名本身，不翻。 */
private fun NoteExportFormat.label(strings: AppStrings): String =
    when (this) {
        NoteExportFormat.MARKDOWN -> "Markdown"
        NoteExportFormat.TEXT -> strings.formatPlainText
        NoteExportFormat.WORD -> strings.formatWord
        NoteExportFormat.PDF -> strings.formatPdf
        NoteExportFormat.IMAGE -> strings.formatImage
    }

private val MathSymbols =
    listOf(
        "\\alpha" to "α",
        "\\beta" to "β",
        "\\theta" to "θ",
        "\\pi" to "π",
        "\\infty" to "∞",
        "\\times" to "×",
        "\\leq" to "≤",
        "\\geq" to "≥",
        "\\neq" to "≠",
        "\\approx" to "≈",
        "\\rightarrow" to "→",
        "\\partial" to "∂",
        "\\nabla" to "∇",
        "\\sum_{i=1}^{n}" to "∑",
        "\\int_{a}^{b}" to "∫",
        "\\frac{a}{b}" to "a/b",
        "\\sqrt{x}" to "√x",
    )

/** 標題兩端依滾動方向淡出：貼近哪一端，哪一端就不淡。 */
@android.annotation.SuppressLint("SurfaceGradient") // 保留捲動標題的透明遮罩。
private fun Modifier.fadeEdges(start: Float, end: Float, tailColor: Color): Modifier =
    this.drawWithContent {
        drawContent()
        if (start > 0.01f) {
            drawRect(
                brush = Brush.horizontalGradient(0f to tailColor, 0.28f to Color.Transparent),
                alpha = start.coerceIn(0f, 1f),
            )
        }
        if (end > 0.01f) {
            drawRect(
                brush = Brush.horizontalGradient(0.72f to Color.Transparent, 1f to tailColor),
                alpha = end.coerceIn(0f, 1f),
            )
        }
    }

@Composable
private fun SheetAction(icon: String, label: String, onClick: () -> Unit, tint: Color? = null) {
    // 面板裡的一列動作：圖示 + 文字，整列可點。
    //
    // **不能再自繪 Row + pressRipple。** 這 11 處都在 `MochiSheet` 裡，自繪只換來
    // 「App 裡第二套按壓語義」：`MochiListRow`／`MochiButton` 是放大 + 指尖發光，
    // `pressRipple` 是縮小 + 圓形波紋；同一個面板裡一半用一種，看起來像兩個元件庫。
    // 改用 `MochiListRow` 之後，列高、左側圖示格的位置都由 Mochi 決定，
    // 面板內每一列自然對齊（手寫 `padding(horizontal = 24.dp)` 在左右內縮 26dp 的
    // 面板本體裡會多縮一次，反而對不上上面的標題）。
    //
    // tint 只有「刪除」會用到（染成 error 色），其餘沿用 Mochi 的列文字色。
    MochiListRow(
        title = label,
        onClick = onClick,
        leading = {
            MochiIonicon(
                name = icon,
                contentDescription = null,
                modifier = Modifier.size(Space.s250),
                tint = tint ?: MochiTheme.colorScheme.onSurface,
            )
        },
    )
}

/**
 * 匯出面板裡的「個人名片」區塊。
 *
 * 一列總開關 + 展開後的細節：位置（前／後）、頭像、三個欄位。 所有勾選都直接寫回設定——名片是「我這個人長什麼樣」，不該每次分享重設一遍。
 *
 * 下面那行預覽刻意用 `·` 串起來而不是分行：面板只有一行的高度， 分行會把手機上的分享面板撐成兩屏。
 */
@Composable
private fun ExportCardSection(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    /** 直排筆記：名片只能排在正文之後，位置選項換成一句說明。 */
    vertical: Boolean,
    profile: ProfileData,
    card: ExportCard?,
    settings: AppSettings,
    onPositionChange: (CardPosition) -> Unit,
    onShowAvatarChange: (Boolean) -> Unit,
    onShowNicknameChange: (Boolean) -> Unit,
    onShowEmailChange: (Boolean) -> Unit,
    onShowGithubChange: (Boolean) -> Unit,
) {
    // 動效 token 先讀成 val：`AnimatedVisibility` 的 enter/exit 是普通參數，
    // 展開方向是尺寸軸（`IntSize`）、淡入淡出是 `Float`。
    val effectsDefault = AppMotion.defaultEffects<Float>()
    val sizeDefault = AppMotion.defaultSpatial<IntSize>()
    val sizeFast = AppMotion.fastSpatial<IntSize>()
    val strings = LocalAppStrings.current
    val hasNickname = profile.nickname.isNotBlank()
    val hasEmail = profile.email.isNotBlank()
    val hasGithub = profile.githubUrl != null
    // 一個欄位都沒有就沒有名片可附：開關本身要停用，而不是讓人勾了一片空白。
    val hasAny = hasNickname || hasEmail || hasGithub

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier.fillMaxWidth().padding(horizontal = Space.s300, vertical = Space.s150),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.cardSectionTitle,
                    style = MochiTheme.textStyles.bodyLarge,
                    color = MochiTheme.colorScheme.onSurface,
                )
                Text(
                    text =
                        when {
                            !hasAny -> strings.cardNotSet
                            card == null -> strings.cardAllOff
                            !enabled -> strings.cardNotAttached
                            else -> card.lines.joinToString(" · ")
                        },
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
            // checked 只代表使用者選擇；資料是否存在由 enabled 與禁用樣式表達。
            MochiSwitch(checked = enabled, onCheckedChange = onEnabledChange, enabled = hasAny)
        }

        AnimatedVisibility(
            visible = enabled && hasAny,
            enter =
                fadeIn(effectsDefault) +
                    expandVertically(animationSpec = sizeDefault, expandFrom = Alignment.Top),
            exit =
                fadeOut(effectsDefault) +
                    shrinkVertically(animationSpec = sizeFast, shrinkTowards = Alignment.Top),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = Space.s300, end = Space.s300)
            ) {
                if (!vertical) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = Space.s100),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = strings.cardPositionLabel,
                            style = MochiTheme.textStyles.bodyMedium,
                            color = MochiTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        AppSegmented(
                            options = listOf(strings.cardPositionBefore, strings.cardPositionAfter),
                            selectedIndex =
                                if (settings.cardPlacement == CardPosition.AFTER) 1 else 0,
                            onSelect = { index ->
                                onPositionChange(
                                    if (index == 1) CardPosition.AFTER else CardPosition.BEFORE
                                )
                            },
                        )
                    }
                }
                CardOptionRow(
                    label = strings.cardAvatar,
                    checked = settings.cardShowAvatar,
                    enabled = profile.avatarPath.isNotBlank(),
                    onCheckedChange = onShowAvatarChange,
                )
                CardOptionRow(
                    label = strings.cardNickname,
                    checked = settings.cardShowNickname,
                    enabled = hasNickname,
                    onCheckedChange = onShowNicknameChange,
                )
                CardOptionRow(
                    label = strings.cardEmail,
                    checked = settings.cardShowEmail,
                    enabled = hasEmail,
                    onCheckedChange = onShowEmailChange,
                )
                CardOptionRow(
                    label = strings.cardGithub,
                    checked = settings.cardShowGithub,
                    enabled = hasGithub,
                    onCheckedChange = onShowGithubChange,
                )
            }
        }
    }
}

/** 名片裡的一列開關：標籤、可選的小字說明、右邊一顆 switch。 */
@Composable
private fun CardOptionRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Space.s75),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MochiTheme.textStyles.bodyMedium,
            color =
                if (enabled) MochiTheme.colorScheme.onSurface
                else MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        )
        MochiSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

// `LocalBringIntoViewSpec` 仍是實驗 API：舊版是包在 M3 的 `@OptIn(ExperimentalMaterial3Api…)`
// 裡一起放行的，那個註解在換庫時被拿掉了，這裡明確補回來。
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EditorScreen(
    noteId: String,
    viewModel: FileViewModel,
    onNavigateBack: () -> Unit,
    immersive: Boolean,
    onImmersiveChange: (Boolean) -> Unit,
    /** 開啟這篇筆記的原始 PDF（只有從 PDF 匯入、且拿到常駐權限時才有）。 */
    onOpenSourcePdf: (String) -> Unit = {},
    /** 筆記背景（預設／純色／圖片）搬到設定頁，編輯器只留一個入口。 */
    onOpenNoteBackground: () -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val notes by viewModel.notes.collectAsState()
    val note = remember(noteId, notes) { notes.find { it.id == noteId } }
    val previewConfig by viewModel.previewConfig.collectAsState()
    val palette = rememberPreviewPalette(previewConfig)
    val appSettings by viewModel.appSettings.collectAsState()
    // 這篇筆記自己的排版優先；沒設定過（null）就沿用設定裡的預設排版。
    val verticalLayout = note?.verticalLayout ?: appSettings.verticalLayout
    // 樣式（底紙／字色／字體）和排版、輔助線一樣，都是「單篇優先、null 跟隨預設」。
    // 以前這三項直接讀全域設定、也直接寫全域設定，所以在任一篇換底紙，
    // 整本筆記會一起變色——這正是「改一篇、全部跟著改」的原因。
    val writingGuide = WritingGuide.fromId(note?.writingGuide ?: appSettings.writingGuide)
    val noteFontKey = note?.noteFont ?: appSettings.noteFont
    val bodyFontFamily = noteFontFamily(noteFontKey)
    val backgroundBitmap = rememberAvatarBitmap(appSettings.noteBackground)
    // 單篇底紙先在本地生效、資料庫寫回後再交還，避免點選後要等 Room 落盤
    // 才看到變化（那段空窗就是「點了沒反應」的頓感）。
    var pendingBackgroundPreset by remember(noteId) { mutableStateOf<String?>(null) }
    LaunchedEffect(note?.backgroundPreset, pendingBackgroundPreset) {
        if (pendingBackgroundPreset != null && pendingBackgroundPreset == note?.backgroundPreset) {
            pendingBackgroundPreset = null
        }
    }
    val storedPreset = note?.backgroundPreset ?: appSettings.noteBackgroundPreset
    val backgroundPreset = NoteBackground.fromId(pendingBackgroundPreset ?: storedPreset)
    // 固定色系一律用預設自己的文字／頂欄／底欄色，系統切亮暗都不翻色；
    // 默認則完全交給主題（Monet 取色、深色模式）。背景圖片另外可以指定字的深淺。
    val ink = NoteBackgroundInk.fromId(note?.backgroundInk ?: appSettings.noteBackgroundInk)
    val editorColors =
        rememberEditorColors(
            preset = backgroundPreset,
            hasImage = backgroundBitmap != null,
            ink = ink,
        )
    val editorBackground = editorColors.background
    val caretColor = MochiTheme.colorScheme.primary

    // 狀態列／導覽列圖標跟著「實際看到的底色」走：深底配白圖標、淺底配黑圖標。
    // 主題那邊的 SideEffect 會在其他設定變動時把圖標重設成主題值（例如剛選完背景色），
    // 所以這裡每次重繪都再套一次；離開編輯頁時還原成主題的判斷。
    val editorView = LocalView.current
    val insetsController =
        remember(editorView) {
            val activity = editorView.context as? Activity
            activity?.let { WindowCompat.getInsetsController(it.window, editorView) }
        }
    val themeDark = MochiTheme.colorScheme.isDark
    if (editorColors.isFixed && insetsController != null) {
        SideEffect {
            insetsController.isAppearanceLightStatusBars = !editorColors.isDark
            insetsController.isAppearanceLightNavigationBars = !editorColors.isDark
        }
    }
    DisposableEffect(editorColors.isFixed, insetsController, themeDark) {
        onDispose {
            if (editorColors.isFixed && insetsController != null) {
                insetsController.isAppearanceLightStatusBars = !themeDark
                insetsController.isAppearanceLightNavigationBars = !themeDark
            }
        }
    }

    val focusRequester = remember { FocusRequester() }
    val window = LocalWindowInfo.current
    val configuration = LocalConfiguration.current
    val hardwareKeyboard =
        configuration.keyboard == Configuration.KEYBOARD_QWERTY &&
            configuration.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO
    val keyboardController = LocalSoftwareKeyboardController.current
    // 「更多」每次先停在半高，上滑展開後再捲動；切換匯出時保留當前高度。
    val morePanel = rememberMochiSheetState()
    val shortPanel = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Medium))
    val longPanel = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Large))
    var sheetState by remember { mutableStateOf(shortPanel) }
    var isExiting by remember { mutableStateOf(false) }
    var initialized by remember(noteId) { mutableStateOf(false) }
    var autoFocusDone by remember(noteId) { mutableStateOf(false) }
    var isPreview by remember(noteId) { mutableStateOf(false) }
    var showPreviewSettings by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf<EditorSheet?>(null) }
    var titleOverflow by remember { mutableStateOf(false) }

    val saveStates by viewModel.saveStates.collectAsState()
    val saveState = saveStates[noteId] ?: NoteSaveState.IDLE
    val recoveredNotes by viewModel.recoveredNotes.collectAsState()
    var showRecoveredNotice by remember(noteId) { mutableStateOf(false) }
    LaunchedEffect(noteId, recoveredNotes) {
        if (noteId in recoveredNotes) {
            showRecoveredNotice = true
            delay(6_000)
            showRecoveredNotice = false
            viewModel.acknowledgeRecoveredDraft(noteId)
        }
    }

    var titleFocused by remember(noteId) { mutableStateOf(false) }

    val toast = rememberMochiToastState()
    MochiToastHost(state = toast)
    // 系統相片選擇器：Android 13+ 走 Photo Picker，舊版本由 Activity 函式庫自動退回文件選擇器。
    val imagePicker =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.PickVisualMedia()) {
            uri ->
            if (uri != null) viewModel.attachImage(noteId, uri)
        }

    // 「已保存」只亮一秒就交還標題；保存失敗則一直留著，等下一次存成功才消失。
    var savedHintVisible by remember(noteId) { mutableStateOf(false) }
    LaunchedEffect(saveState) {
        if (saveState == NoteSaveState.SAVED) {
            savedHintVisible = true
            delay(1_000)
            savedHintVisible = false
        } else {
            savedHintVisible = false
        }
    }

    // 頂欄什麼時候用「狀態字樣」蓋住標題：剛存好、存失敗、剛還原草稿。
    // 正在打字（PENDING／SAVING）或正在改標題時，標題優先——點一下標題就能回到編輯。
    val showSaveHint =
        !isPreview &&
            !titleFocused &&
            (showRecoveredNotice || savedHintVisible || saveState == NoteSaveState.FAILED)
    val saveHintText =
        when {
            showRecoveredNotice -> strings.editorSaveRecovered
            saveState == NoteSaveState.FAILED -> strings.editorSaveFailed
            else -> strings.editorSaved
        }
    val saveHintColor =
        when {
            saveState == NoteSaveState.FAILED -> editorColors.error
            showRecoveredNotice -> editorColors.accent
            else -> editorColors.onBackgroundVariant
        }

    var titleValue by remember(noteId) { mutableStateOf(TextFieldValue("")) }
    var bodyFieldValue by remember(noteId) { mutableStateOf(TextFieldValue()) }
    // 待辦清單：只從文字推導，不另存狀態；勾選就是一次正常的文字編輯。
    val taskLines = remember(bodyFieldValue.text) { TaskLines.parse(bodyFieldValue.text) }
    val taskCheckedColor = editorColors.onBackgroundVariant.copy(alpha = 0.7f)
    val taskTransformation =
        remember(taskLines, taskCheckedColor) {
            TaskListTransformation(tasks = taskLines, checkedColor = taskCheckedColor)
        }
    var bodyFocused by remember(noteId, verticalLayout) { mutableStateOf(false) }
    var editorOrigin by remember { mutableStateOf(Offset.Zero) }
    var menuAnchor by remember(noteId, isPreview, verticalLayout) { mutableStateOf<Offset?>(null) }
    val bodyScroll = rememberScrollState()
    var bodyViewportPx by remember { mutableIntStateOf(0) }
    // 接管「自動帶入畫面」的政策：手勢期間不動、大跳一律放棄（見 EditorBringIntoViewSpec）。
    val bringIntoViewSpec = remember { EditorBringIntoViewSpec() }
    // 游標矩形（相對輸入框）＋輸入框在滾動內容裡的起點－目前滾動值，
    // 才是游標真正落在螢幕上的位置。三者缺一，換算就會差一整個視口。
    var caretRect by remember { mutableStateOf(Rect.Zero) }
    var bodyTextTopPx by remember { mutableFloatStateOf(0f) }
    var bodyTextLeftPx by remember { mutableFloatStateOf(0f) }
    var keyboardMove by remember { mutableStateOf(false) }
    // 上一次看到的內容與視口高度：只有這兩者變了才需要校正游標位置。
    var lastBodyText by remember(noteId) { mutableStateOf("") }
    var lastViewportPx by remember(noteId) { mutableIntStateOf(0) }
    val contentScope = rememberCoroutineScope()
    val density = LocalDensity.current
    // 底部工具列（40dp 按鈕 + 上下 12dp）佔用的高度；內文與游標可視範圍往上讓這麼多。
    val editorBottomReserve = Space.s900 + Space.s200 + appScrollPadding().calculateBottomPadding()
    val toolbarReservePx = with(density) { editorBottomReserve.toPx() }

    // 編輯歷史：連續打字合併成一步，停手後才切新的一步（規則在 EditHistory 裡）。
    val editHistory = remember(noteId) { EditHistory() }
    var canUndo by remember(noteId) { mutableStateOf(false) }
    var canRedo by remember(noteId) { mutableStateOf(false) }
    // 匯出：分享與存副本共用同一個格式面板；內容都在 IO 產生，不卡輸入。
    val context = LocalContext.current
    val profile by viewModel.profile.collectAsState()
    val exportManager = remember(context) { NoteExportManager(context) }
    // 匯出用的主題：跟編輯頁同一張紙——背景（含背景圖）、字色、輔助線色與字型。
    // 不傳的話 PDF／圖片永遠是白底黑字，使用者調的米紙或深色背景全部白做。
    val exportTheme =
        remember(editorColors, noteFontKey, backgroundBitmap, writingGuide) {
            val fontFile = FontStore.fileOf(context, noteFontKey)
            ExportTheme(
                background = editorColors.background.toArgb(),
                text = editorColors.onBackground.toArgb(),
                guide =
                    editorColors.onBackgroundVariant
                        .copy(alpha = if (writingGuide == WritingGuide.GRID) 0.16f else 0.2f)
                        .toArgb(),
                // 系統字型留 null：PDF 用襯線體（長文好讀）、圖片用無襯線體，
                // 與原本的行為一致；只有使用者匯入字型時才換。
                typeface =
                    fontFile?.let { file ->
                        runCatching { Typeface.createFromFile(file) }.getOrNull()
                    },
                backgroundImage = backgroundBitmap?.asAndroidBitmap(),
            )
        }
    var exportMode by remember { mutableStateOf(ExportMode.SHARE) }
    var pendingCopy by remember { mutableStateOf<PendingCopy?>(null) }
    // 名片的三個自由度（位置、頭像、各欄位）都跟著設定走：
    // 使用者調一次，之後每次分享都還是那一份，不必重勾。
    val card =
        remember(
            profile,
            appSettings.cardPosition,
            appSettings.cardShowAvatar,
            appSettings.cardShowNickname,
            appSettings.cardShowEmail,
            appSettings.cardShowGithub,
            verticalLayout,
        ) {
            buildExportCard(
                profile = profile,
                // 直排由右往左讀，名片只可能是落款，插在正文前會擋住標題。
                position = if (verticalLayout) CardPosition.AFTER else appSettings.cardPlacement,
                showAvatar = appSettings.cardShowAvatar,
                showNickname = appSettings.cardShowNickname,
                showEmail = appSettings.cardShowEmail,
                showGithub = appSettings.cardShowGithub,
            )
        }

    // 系統「另存新檔」：先挑位置，回來才把已經產好的內容寫進去。
    val saveCopyLauncher =
        rememberLauncherForActivityResult(contract = CreateDocumentContract()) { uri: Uri? ->
            val pending = pendingCopy
            pendingCopy = null
            if (uri != null && pending != null) {
                contentScope.launch {
                    val ok =
                        runCatching {
                                withContext(Dispatchers.IO) {
                                    context.contentResolver.openOutputStream(uri)?.use { out ->
                                        out.write(pending.bytes)
                                    } ?: error(strings.msgCannotOpenFile)
                                }
                            }
                            .isSuccess
                    toast.show(if (ok) strings.msgCopySaved else strings.msgCopySaveFailed)
                }
            }
        }

    // 游標被頂欄／底欄遮住才回正，而且只補最小距離；在可視範圍內一律不動。
    // 排版每打一個字都會重跑，這裡用「游標矩形」當鍵：位置沒變就不會反覆校正。
    LaunchedEffect(caretRect, bodyViewportPx, bodyTextTopPx) {
        if (verticalLayout || bodyViewportPx <= 0 || caretRect == Rect.Zero) return@LaunchedEffect
        // 只有「內容變了」或「鍵盤把視口壓矮」才需要校正。
        // 長按選字、複製、點一下換游標都不動畫面：那些操作本來就發生在看得見的位置，
        // 跟著游標滾，反而會在選取結束、選單收起的那一刻跳一下。
        val textChanged = bodyFieldValue.text != lastBodyText
        val previousViewport = lastViewportPx
        val viewportShrank = previousViewport > 0 && bodyViewportPx < previousViewport
        lastBodyText = bodyFieldValue.text
        lastViewportPx = bodyViewportPx
        val movedByKey = keyboardMove
        keyboardMove = false
        if (!textChanged && !viewportShrank && !movedByKey) return@LaunchedEffect

        val safeTop = with(density) { Space.s50.toPx() }
        // 游標此刻在畫面哪裡（用的是上一次排版記下的矩形）。
        fun caretTopNow() = bodyTextTopPx + caretRect.top - bodyScroll.value.toFloat()
        fun caretBottomNow() = bodyTextTopPx + caretRect.bottom - bodyScroll.value.toFloat()

        // 鍵盤彈出、視口被壓矮時，只有「游標原本就在畫面裡」才跟著往下讓。
        // 長按選字會先讓輸入框取得焦點、鍵盤跟著彈出，而這時 selection 還停在上一次的位置
        // （常常是 0，也就是文件開頭）。照著它校正，就是使用者說的「在正文底部選字卻滑到最上面」。
        if (!textChanged && viewportShrank) {
            val oldSafeBottom = previousViewport - toolbarReservePx
            val caretWasVisible = caretBottomNow() > safeTop && caretTopNow() < oldSafeBottom
            if (!caretWasVisible) return@LaunchedEffect
        }

        // 等這一幀的尺寸（含鍵盤高度）都落定，避免拿中間態算出過大的位移。
        withFrameNanos {}
        // 使用者正在拖動、慣性滑動還沒停：這一刻不插手，等他停下來。
        if (bodyScroll.isScrollInProgress) return@LaunchedEffect
        val delta =
            caretScrollDelta(
                caretTop = caretTopNow(),
                caretBottom = caretBottomNow(),
                safeTop = safeTop,
                safeBottom = bodyViewportPx - toolbarReservePx,
            )
        if (delta == 0f) return@LaunchedEffect
        // 一次校正不該跨過一整個視窗；算出來超過，說明座標還沒同步，寧可不動也不要大跳。
        if (!movedByKey && abs(delta) > bodyViewportPx) return@LaunchedEffect
        // 四捨五入而不是直接截斷：少算的那不到 1px 會讓游標一直壓在邊線上，
        // 下一個字又觸發一次校正，看起來就是細碎的抖動。
        bodyScroll.scrollTo(
            clampScrollTarget(bodyScroll.value.toFloat(), delta, bodyScroll.maxValue.toFloat())
                .roundToInt()
        )
    }

    val source =
        remember(titleValue.text, bodyFieldValue.text) {
            buildString {
                if (titleValue.text.isNotBlank()) {
                    append("# ").append(titleValue.text).append("\n\n")
                }
                append(bodyFieldValue.text)
            }
        }

    val selection = titleValue.selection
    val fadeStart = if (titleOverflow && selection.start > 0) 1f else 0f
    val fadeEnd = if (titleOverflow && selection.end < titleValue.text.length) 1f else 0f
    val lastEdited =
        remember(note?.lastModified) {
            val formatter = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault())
            formatter.format(Date(note?.lastModified ?: System.currentTimeMillis()))
        }

    fun syncHistory() {
        canUndo = editHistory.canUndo
        canRedo = editHistory.canRedo
    }

    // 每次內容真的變了就記一筆；只移動游標不會產生步驟。
    fun recordHistory() {
        if (!initialized) return
        editHistory.record(
            EditSnapshot(
                title = titleValue.text,
                body = bodyFieldValue.text,
                selectionStart = bodyFieldValue.selection.start,
                selectionEnd = bodyFieldValue.selection.end,
            ),
            now = System.currentTimeMillis(),
        )
        syncHistory()
    }

    LaunchedEffect(note) {
        if (!initialized && note != null) {
            titleValue = TextFieldValue(note.title, selection = TextRange(0))
            bodyFieldValue = TextFieldValue(text = note.content, selection = TextRange(0))
            initialized = true
            lastBodyText = note.content
            lastViewportPx = bodyViewportPx
            // 載入完成的內容是歷史的基準點：此時「撤銷」應該是無效的。
            editHistory.reset(EditSnapshot(note.title, note.content, 0, 0))
            syncHistory()
            // 記下載入時的內容當基準，游標移動不算改動。
            viewModel.onNoteLoaded(noteId, note.title, note.content)
        }
    }

    // 焦點一直留在輸入框上時，requestFocus() 不會重新叫出鍵盤（例如按返回收起鍵盤後再點頁面），
    // 所以要再明確 show 一次；等焦點落到輸入框後再叫，系統才不會忽略。
    fun requestEditing() {
        if (activeSheet != null || isPreview) return
        focusRequester.requestFocus()
        if (hardwareKeyboard) return
        contentScope.launch {
            delay(60)
            if (activeSheet == null && !isPreview) keyboardController?.show()
        }
    }

    LaunchedEffect(isPreview) {
        if (isPreview) {
            keyboardController?.hide()
        } else if (autoFocusDone) {
            // 只在「預覽 → 編輯」回切時自動聚焦；首次進入不彈鍵盤，
            // 避免系統為了顯示焦點而把整個視窗往上推（頂欄鑽進狀態欄）。
            requestEditing()
        }
        autoFocusDone = true
    }

    // hide() 只會送出請求，真正收合後由 onDismiss 執行一次後續操作。
    var afterSheet by remember { mutableStateOf<(() -> Unit)?>(null) }
    var queuedSheet by remember { mutableStateOf<EditorSheet?>(null) }
    val textToolbar = LocalTextToolbar.current
    val editorFocus = LocalFocusManager.current
    fun closeSheet(afterClose: (() -> Unit)? = null) {
        if (activeSheet == null || !sheetState.isVisible) return
        afterSheet = afterClose
        sheetState.hide()
    }

    fun openSheet(sheet: EditorSheet) {
        // 一般關閉可以直接反轉動畫。若有待執行的編輯動作，先讓 onDismiss 完成它。
        if (afterSheet != null) {
            queuedSheet = sheet
            return
        }
        menuAnchor = null
        activeSheet = sheet
        textToolbar.hide()
        keyboardController?.hide()
        editorFocus.clearFocus(force = true)
        sheetState =
            when (sheet) {
                EditorSheet.MORE,
                EditorSheet.EXPORT -> morePanel
                else ->
                    if (window.containerSize.height < with(density) { 600.dp.roundToPx() })
                        longPanel
                    else shortPanel
            }
        sheetState.show()
    }

    BackHandler(enabled = isPreview) { isPreview = false }
    // 全螢幕時，系統返回先還原頂欄，而不是直接離開筆記——否則使用者會「一按就出了編輯器」。
    // 註冊在 isPreview 之後：兩者不會同時成立（進預覽會自動退出全螢幕），先後只影響優先級。
    BackHandler(enabled = immersive) { onImmersiveChange(false) }
    LaunchedEffect(isPreview) { if (isPreview) onImmersiveChange(false) }

    LaunchedEffect(initialized, hardwareKeyboard, verticalLayout, isPreview, activeSheet) {
        if (initialized && hardwareKeyboard && activeSheet == null && !isPreview && !titleFocused) {
            focusRequester.requestFocus()
        }
    }

    // 每次改動都送進自動保存管線：防抖寫草稿，停手後寫回 .md，離開前再強制寫一次。
    fun noteEdited(title: String = titleValue.text, body: String = bodyFieldValue.text) {
        if (!initialized) return
        viewModel.onNoteEdited(noteId, title, body)
    }

    /** 撤銷／重做：把快照寫回輸入框，游標也回到當時的位置。 這裡刻意不呼叫 [recordHistory]，否則每次撤銷都會被記成新的一步， 按兩下就會在兩個狀態之間來回跳。 */
    fun applyHistory(snapshot: EditSnapshot) {
        val start = snapshot.selectionStart.coerceIn(0, snapshot.body.length)
        val end = snapshot.selectionEnd.coerceIn(0, snapshot.body.length)
        // 標題沒變就別碰它：撤銷正文時，正在改的標題不該被搶走游標。
        if (titleValue.text != snapshot.title) {
            titleValue = TextFieldValue(snapshot.title, TextRange(snapshot.title.length))
        }
        bodyFieldValue = TextFieldValue(snapshot.body, TextRange(start, end))
        // 撤銷的結果也要落盤，否則退出後檔案還是撤銷前的內容。
        noteEdited(snapshot.title, snapshot.body)
        syncHistory()
    }

    /** 依格式產生內容，再決定是丟給系統分享，還是交給「另存新檔」。 */
    fun startExport(mode: ExportMode, format: NoteExportFormat) {
        val title = titleValue.text.trim().ifBlank { strings.untitled }
        val attached = if (appSettings.cardEnabled) card else null
        contentScope.launch {
            val result =
                try {
                    exportManager.build(
                        title = title,
                        body = bodyFieldValue.text,
                        format = format,
                        card = attached,
                        guide = writingGuide,
                        // 分享出去的圖／PDF 要跟螢幕上同一個方向：直排筆記就直排分享。
                        vertical = verticalLayout,
                        // 紙的顏色、字色、格線與字型也一起帶走。
                        theme = exportTheme,
                    )
                } catch (e: Exception) {
                    toast.show(strings.msgExportFailed(e.message ?: strings.msgUnknownError))
                    return@launch
                }
            if (result.truncated) {
                toast.show(strings.msgImageTruncated)
            }
            if (mode == ExportMode.SHARE) {
                try {
                    exportManager.share(title, result, format, strings.share)
                } catch (e: Exception) {
                    toast.show(strings.msgShareFailed(e.message ?: strings.msgNoShareTarget))
                }
            } else {
                pendingCopy = PendingCopy(result.bytes, format.mimeType)
                saveCopyLauncher.launch(
                    DocumentRequest(exportManager.fileName(title, format), format.mimeType)
                )
            }
        }
    }

    // 切到背景、鎖屏、被系統回收前先把內容落盤；頁面銷毀（返回上一頁）也補一次。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, noteId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> viewModel.flushNote(noteId)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!isExiting) viewModel.flushNote(noteId)
        }
    }

    fun handleExit() {
        if (isExiting) return
        isExiting = true
        viewModel.flushNote(noteId)
        onNavigateBack()
    }

    fun handleDelete() {
        if (isExiting) return
        isExiting = true
        viewModel.deleteNote(noteId)
        onNavigateBack()
    }

    fun onBodyInput(next: TextFieldValue) {
        val changed = next.text != bodyFieldValue.text
        // 失焦會送來自動收合的選取範圍。保留面板要套用的原選取，同時接受輸入法提交的文字。
        bodyFieldValue =
            if (activeSheet != null && !changed) next.copy(selection = bodyFieldValue.selection)
            else next
        if (changed) {
            noteEdited(body = next.text)
            recordHistory()
        }
    }

    fun updateBody(newText: String, selection: TextRange) {
        bodyFieldValue = TextFieldValue(text = newText, selection = selection)
        noteEdited(body = newText)
        recordHistory()
    }

    fun insertAtCursor(insert: String, selectFrom: Int? = null, selectTo: Int? = null) {
        val text = bodyFieldValue.text
        val start = bodyFieldValue.selection.min.coerceIn(0, text.length)
        val end = bodyFieldValue.selection.max.coerceIn(0, text.length)
        val newText = text.substring(0, start) + insert + text.substring(end)
        val range =
            if (selectFrom != null && selectTo != null) {
                TextRange(
                    (start + selectFrom).coerceIn(0, newText.length),
                    (start + selectTo).coerceIn(0, newText.length),
                )
            } else {
                TextRange((start + insert.length).coerceIn(0, newText.length))
            }
        updateBody(newText, range)
    }

    fun insertMathSymbol(snippet: String) {
        val insert = "\u0024$snippet\u0024"
        insertAtCursor(insert, 1, 1 + snippet.length)
    }

    /** 把圖片 Markdown 片段放成獨立一行插入游標處。 */
    fun insertImage(path: String, alt: String) {
        val text = bodyFieldValue.text
        val start = bodyFieldValue.selection.min.coerceIn(0, text.length)
        val end = bodyFieldValue.selection.max.coerceIn(0, text.length)
        // 圖片要自成一行：前面不是換行就先補一個。
        val leading = if (start == 0 || text[start - 1] == '\n') "" else "\n"
        val snippet = "$leading![$alt]($path)\n"
        val newText = text.substring(0, start) + snippet + text.substring(end)
        updateBody(newText, TextRange((start + snippet.length).coerceIn(0, newText.length)))
    }

    // 「關聯原始 PDF」：只挑 PDF，選完由 ViewModel 取得常駐權限再寫回筆記。
    val pdfLinkLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocument()) { uri
            ->
            if (uri != null) viewModel.linkSourceDocument(noteId, uri)
        }

    fun openPdfPicker() {
        pdfLinkLauncher.launch(arrayOf("application/pdf"))
    }

    LaunchedEffect(noteId) {
        viewModel.sourceLinkMessage.collect { message -> toast.show(message) }
    }

    // 選完圖片、複製進筆記資料夾後才插入；失敗一律用 Snackbar 說清楚原因。
    LaunchedEffect(noteId) {
        viewModel.imageInsert.collect { result ->
            when (result) {
                is ImageInsertResult.Success -> insertImage(result.markdownPath, result.alt)
                is ImageInsertResult.Failure ->
                    launch { toast.show(strings.imageInsertError(result.error, result.detail)) }
            }
        }
    }

    fun applyFormat(action: FormatAction) {
        val text = bodyFieldValue.text
        val start = bodyFieldValue.selection.min.coerceIn(0, text.length)
        val end = bodyFieldValue.selection.max.coerceIn(0, text.length)

        if (action.prefix != null) {
            val result = bodyFieldValue.prefixLines(action.prefix)
            updateBody(result.text, result.selection)
            return
        }

        val wrap = action.wrap
        if (wrap != null) {
            val selected =
                if (end > start) text.substring(start, end) else action.placeholder(strings)
            val insert = wrap.first + selected + wrap.second
            val newText = text.substring(0, start) + insert + text.substring(end)
            val selectionStart = (start + wrap.first.length).coerceIn(0, newText.length)
            val selectionEnd = (selectionStart + selected.length).coerceIn(0, newText.length)
            updateBody(newText, TextRange(selectionStart, selectionEnd))
            return
        }

        val snippet = action.snippet
        if (snippet != null) {
            val leading = if (start > 0 && text[start - 1] != '\n') "\n" else ""
            val trailing = if (text.getOrNull(end) != '\n' && end < text.length) "\n" else ""
            insertAtCursor(leading + snippet + trailing)
        }
    }

    fun pickImage() {
        runCatching {
                imagePicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
            .onFailure { error ->
                contentScope.launch {
                    toast.show(
                        strings.msgImagePickerFailed(error.message ?: strings.msgSystemUnsupported)
                    )
                }
            }
    }

    fun changeHeading(level: Int) {
        val result = bodyFieldValue.prefixLines("#".repeat(level) + " ")
        updateBody(result.text, result.selection)
    }

    fun quickAction(action: QuickAction) {
        val field = bodyFieldValue
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        when (action) {
            QuickAction.IMAGE -> pickImage()
            QuickAction.TIMESTAMP ->
                insertAtCursor(java.text.DateFormat.getDateTimeInstance().format(Date()))
            QuickAction.ALL ->
                bodyFieldValue =
                    field.copy(selection = TextRange(0, field.text.length), composition = null)
            QuickAction.COPY,
            QuickAction.CUT -> {
                if (field.selection.collapsed || clipboard == null) return
                val text = field.text.substring(field.selection.min, field.selection.max)
                clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
                if (action == QuickAction.CUT) insertAtCursor("")
            }
            QuickAction.PASTE ->
                clipboard
                    ?.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.text
                    ?.toString()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { insertAtCursor(it.replace("\r\n", "\n").replace('\r', '\n')) }
            else -> {
                val result = field.insertMarkup(action, strings)
                updateBody(result.text, result.selection)
            }
        }
    }

    PreviewSettingsDialog(
        visible = showPreviewSettings,
        config = previewConfig,
        onChange = { next -> viewModel.updatePreviewConfig { next } },
        onDismiss = { showPreviewSettings = false },
    )

    activeSheet?.let { sheet ->
        AppSheet(
            controlledState = sheetState,
            onDismiss = {
                activeSheet = null
                val action = afterSheet
                afterSheet = null
                val next = queuedSheet
                queuedSheet = null
                action?.invoke()
                next?.let { openSheet(it) }
            },
        ) {
            when (sheet) {
                EditorSheet.INSERT -> {
                    AppSheetBody(title = strings.insert) {
                        InsertAction.entries.forEach { action ->
                            SheetAction(
                                icon = action.icon,
                                label = action.label(strings),
                                onClick = {
                                    // 改正文會觸發長文本重新排版，放到收合動畫結束後再做。
                                    closeSheet {
                                        when {
                                            action == InsertAction.IMAGE -> pickImage()
                                            action.snippet.isNotEmpty() ->
                                                insertAtCursor(action.snippet)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }

                EditorSheet.STYLE -> {
                    // 樣式面板原本全是寫死的中文；新加的兩組選項用字串表，四種語言都跟得上。
                    val strings = LocalAppStrings.current
                    AppSheetBody(title = strings.style) {
                        Text(
                            text = strings.backgroundColor,
                            style = MochiTheme.textStyles.labelLarge,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                        // 固定色系：選了哪一個，整個編輯頁（文字／頂欄／底欄）就跟著那一套，
                        // 系統切亮暗都不會翻色；「默認」才交還給主題（Monet／深色模式）。
                        //
                        // 左右內距由 AppSheetBody 統一給（26dp，避開面板圓角）；
                        // 這裡只留上下，否則 chip 會被推進去 50dp，跟面板標題對不齊。
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(vertical = Space.s50),
                            horizontalArrangement = Arrangement.spacedBy(Space.s100),
                            verticalArrangement = Arrangement.spacedBy(Space.s100),
                        ) {
                            NoteBackground.entries.forEach { preset ->
                                AppChip(
                                    selected = preset.id == backgroundPreset.id,
                                    onClick = {
                                        // 先在本地套用，背景色這一幀就變；寫入只改這一篇。
                                        pendingBackgroundPreset = preset.id
                                        viewModel.setNoteBackground(noteId, preset)
                                        // 給這次重繪留兩幀，再播收合動畫，
                                        // 避免整屏重繪和動畫搶同一批幀。
                                        contentScope.launch {
                                            withFrameNanos {}
                                            withFrameNanos {}
                                            closeSheet()
                                        }
                                    },
                                    label = preset.label,
                                )
                            }
                        }
                        // 背景是圖片時，字色要當場能調：照片偏亮就得換深字，
                        // 這件事等到「設定 → 筆記背景」去改太遠了。
                        if (backgroundBitmap != null) {
                            Text(
                                text = strings.noteBackgroundInk,
                                style = MochiTheme.textStyles.labelLarge,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth().padding(vertical = Space.s50),
                                horizontalArrangement = Arrangement.spacedBy(Space.s100),
                                verticalArrangement = Arrangement.spacedBy(Space.s100),
                            ) {
                                listOf(
                                        NoteBackgroundInk.AUTO to strings.noteBackgroundInkAuto,
                                        NoteBackgroundInk.DARK to strings.noteBackgroundInkDark,
                                        NoteBackgroundInk.LIGHT to strings.noteBackgroundInkLight,
                                    )
                                    .forEach { (option, label) ->
                                        AppChip(
                                            selected = ink == option,
                                            onClick = {
                                                // 字色也是單篇的：同一張背景圖，深色照片與淺色照片
                                                // 需要的字色不同，共用一份等於每次都互相覆蓋。
                                                viewModel.setNoteBackgroundInk(noteId, option)
                                                contentScope.launch {
                                                    withFrameNanos {}
                                                    withFrameNanos {}
                                                    closeSheet()
                                                }
                                            },
                                            label = label,
                                        )
                                    }
                            }
                        }
                        Text(
                            text = strings.font,
                            style = MochiTheme.textStyles.labelLarge,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                        // 字體清單來自「設定 → 字體」的字型庫；這裡只改**這一篇**的字，
                        // 其他筆記仍是它們自己的（沒設過就跟隨「設定 → 字體」的預設）。
                        val fontContext = LocalContext.current
                        val fontList = remember { FontStore.list(fontContext) }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(vertical = Space.s50),
                            horizontalArrangement = Arrangement.spacedBy(Space.s100),
                            verticalArrangement = Arrangement.spacedBy(Space.s100),
                        ) {
                            AppChip(
                                selected = noteFontKey == FontStore.SYSTEM || noteFontKey.isBlank(),
                                onClick = { viewModel.setNoteFont(noteId, FontStore.SYSTEM) },
                                label = strings.systemFont,
                            )
                            fontList.forEach { font ->
                                AppContentChip(
                                    selected = noteFontKey == font.fileName,
                                    onClick = { viewModel.setNoteFont(noteId, font.fileName) },
                                ) {
                                    // Mochi 的 `Text` 沒有 `fontFamily` 參數，
                                    // 字型要併進 `TextStyle`（`style.copy(fontFamily = …)`）——
                                    // 這樣字級、行高、字距仍全部取自 Mochi 的 token。
                                    Text(
                                        font.displayName,
                                        style =
                                            MochiTheme.textStyles.bodyMedium.copy(
                                                fontFamily = noteFontFamily(font.fileName)
                                            ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        SheetAction(
                            icon = AppIcons.Image,
                            label = strings.backgroundImage,
                            onClick = {
                                closeSheet()
                                onOpenNoteBackground()
                            },
                        )
                    }
                }

                EditorSheet.FORMAT -> {
                    AppSheetBody(title = strings.format) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Space.s50),
                            verticalArrangement = Arrangement.spacedBy(Space.s50),
                        ) {
                            FormatAction.entries.forEach { action ->
                                FormatChip(
                                    label = action.label(strings),
                                    onClick = { closeSheet { applyFormat(action) } },
                                )
                            }
                        }
                        Text(
                            text = strings.editorMathSymbols,
                            style = MochiTheme.textStyles.labelLarge,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Space.s150),
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Space.s50),
                            verticalArrangement = Arrangement.spacedBy(Space.s50),
                        ) {
                            MathSymbols.forEach { (snippet, glyph) ->
                                FormatChip(
                                    label = glyph,
                                    onClick = { closeSheet { insertMathSymbol(snippet) } },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.size(Space.s300))
                    }
                }

                EditorSheet.MORE -> {
                    AppSheetBody(title = strings.more) {
                        Text(
                            text = strings.lastEdited(lastEdited),
                            style = MochiTheme.textStyles.labelLarge,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                        // 標題獨佔一行、選項放下面（和下面的「書寫輔助線」同一個結構）：
                        // 把標題和兩個按鈕擠在同一行時，Mochi 按鈕的左右內距是 24dp，
                        // 兩個按鈕一佔就沒剩多少，「Layout」會被壓成「Layo / ut」。
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = Space.s50)) {
                            Text(
                                text = strings.layout,
                                style = MochiTheme.textStyles.bodyLarge,
                                color = MochiTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(Space.s100))
                            // Mochi 原生的分段控制器：一條軌道 + 會滑過去的選中塊，
                            // 換項時果凍拉伸、可拖選、帶輕震。不要再用兩顆 MochiButton
                            // 拼（那不是分段控制器，寬度也會把同一行的標題壓斷）。
                            AppSegmented(
                                options =
                                    listOf(strings.horizontalLayout, strings.verticalLayoutLabel),
                                selectedIndex = if (verticalLayout) 1 else 0,
                                onSelect = { index ->
                                    viewModel.setNoteVertical(noteId, index == 1)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        // 標題獨佔一行、選項放下面：四個選項跟標題擠同一行時，
                        // 標題會被壓成一個字寬，看起來就是「排版壞了」。
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = Space.s50)) {
                            Text(
                                text = strings.writingGuide,
                                style = MochiTheme.textStyles.bodyLarge,
                                color = MochiTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(Space.s100))
                            // 四個選項同樣走 Mochi 的分段控制器。`note?.writingGuide` 為 null
                            // ＝跟隨預設，所以「跟隨默認」是第四格。
                            val ownGuide = note?.writingGuide
                            AppSegmented(
                                options =
                                    listOf(
                                        strings.guideNone,
                                        strings.guideRuled,
                                        strings.guideGrid,
                                        strings.guideFollowDefault,
                                    ),
                                selectedIndex =
                                    when (ownGuide) {
                                        WritingGuide.NONE.id -> 0
                                        WritingGuide.RULED.id -> 1
                                        WritingGuide.GRID.id -> 2
                                        else -> 3
                                    },
                                onSelect = { index ->
                                    viewModel.setNoteWritingGuide(
                                        noteId,
                                        when (index) {
                                            0 -> WritingGuide.NONE
                                            1 -> WritingGuide.RULED
                                            2 -> WritingGuide.GRID
                                            else -> null
                                        },
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        // 早期匯入的筆記沒有記下來源檔位置（那時還沒存），
                        // 型別也是空的；這裡讓使用者補一次，不必重新匯入產出重複筆記。
                        if (note?.sourceUri.isNullOrEmpty()) {
                            SheetAction(
                                icon = AppIcons.AddLink,
                                label = strings.editorLinkPdf,
                                onClick = { closeSheet { openPdfPicker() } },
                            )
                        }
                        SheetAction(
                            icon = AppIcons.Delete,
                            label = strings.delete,
                            tint = MochiTheme.colorScheme.error,
                            onClick = { closeSheet { handleDelete() } },
                        )
                        SheetAction(
                            icon = AppIcons.Label,
                            label = strings.label,
                            onClick = { closeSheet() },
                        )
                        SheetAction(
                            icon = AppIcons.Share,
                            label = strings.share,
                            onClick = {
                                exportMode = ExportMode.SHARE
                                activeSheet = EditorSheet.EXPORT
                            },
                        )
                        SheetAction(
                            icon = AppIcons.SaveAlt,
                            label = strings.editorSaveCopy,
                            onClick = {
                                exportMode = ExportMode.SAVE_COPY
                                activeSheet = EditorSheet.EXPORT
                            },
                        )
                        SheetAction(
                            icon = AppIcons.Search,
                            label = strings.find,
                            onClick = { closeSheet() },
                        )
                    }
                }

                EditorSheet.EXPORT -> {
                    // 名片選項展開後會超出半屏高度，AppSheetBody 內建 verticalScroll，整塊能捲。
                    AppSheetBody(
                        title =
                            if (exportMode == ExportMode.SHARE) strings.share
                            else strings.editorSaveCopy
                    ) {
                        NoteExportFormat.entries.forEach { format ->
                            SheetAction(
                                icon = format.icon,
                                label = format.label(strings),
                                onClick = { closeSheet { startExport(exportMode, format) } },
                            )
                        }
                        AppDivider(
                            modifier = Modifier.padding(top = Space.s100),
                            color = MochiTheme.colorScheme.outlineVariant,
                        )
                        // ── 個人名片 ──
                        // 一列總開關 + 展開後的細節。展開區塊用 setting 為準（不是暫時狀態），
                        // 調一次之後每次分享都沿用，不必重勾。
                        ExportCardSection(
                            enabled = appSettings.cardEnabled,
                            vertical = verticalLayout,
                            onEnabledChange = { on ->
                                viewModel.updateAppSettings { it.copy(cardEnabled = on) }
                            },
                            profile = profile,
                            card = card,
                            settings = appSettings,
                            onPositionChange = { position ->
                                viewModel.updateAppSettings { it.copy(cardPosition = position.id) }
                            },
                            onShowAvatarChange = { on ->
                                viewModel.updateAppSettings { it.copy(cardShowAvatar = on) }
                            },
                            onShowNicknameChange = { on ->
                                viewModel.updateAppSettings { it.copy(cardShowNickname = on) }
                            },
                            onShowEmailChange = { on ->
                                viewModel.updateAppSettings { it.copy(cardShowEmail = on) }
                            },
                            onShowGithubChange = { on ->
                                viewModel.updateAppSettings { it.copy(cardShowGithub = on) }
                            },
                        )
                    }
                }
            }
        }
    }

    // ── 編輯器外殼 ─────────────────────────────────────────────
    //
    // 頂欄的展開／收合與標題淡入淡出共用的那幾條 spec，先在組合範圍內讀成 val：
    // `AnimatedVisibility` 的 enter/exit 與 `animateFloatAsState` 的 animationSpec
    // 都是一般參數（不是 @Composable lambda），而 Mochi 的動效 token 是 @Composable getter。
    // 型別照語義挑：展開／收合走尺寸軸（`IntSize`），透明度／縮放走 `Float`。
    val coreSizeDefault = AppMotion.defaultSpatial<IntSize>()
    val coreSizeFast = AppMotion.fastSpatial<IntSize>()
    val coreEffectsDefault = AppMotion.defaultEffects<Float>()
    val coreEffectsFast = AppMotion.fastEffects<Float>()

    // 編輯器的標題列依全螢幕模式收合，正文使用剩餘高度。
    AppSurfaceFill {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── 編輯器頂欄 ─────────────────────────────────────
            // 動作全部換成和底欄同一種的 40dp 圓鈕，統一靠左；
            // 右邊從第一個圓鈕之後整條留給標題（文字輸入）。
            //
            // 為什麼不用 TopAppBar：它的動作固定在右端，標題被夾在導覽鈕與動作之間；
            // PDF 鈕會隨筆記來源出現、預覽又多一顆設定鈕，可打字的寬度因此忽寬忽窄。
            // 動作集中到左側後，輸入區是一整塊、左緣固定，寬度只隨視窗變。
            Column(
                modifier =
                    Modifier.fillMaxWidth().background(editorColors.topBar).statusBarsPadding()
            ) {
                // 全螢幕切換是一段**高度 + 透明度**的彈簧動畫，不是硬切：
                // 進場 defaultSpatial 由上往下展開、出場 fastSpatial 收回去（出比進快），
                // 全程沒有 tween——中途再點一下可以直接被打斷、反向。
                AnimatedVisibility(
                    visible = !immersive,
                    enter =
                        expandVertically(
                            animationSpec = coreSizeDefault,
                            expandFrom = Alignment.Top,
                        ) + fadeIn(coreEffectsDefault),
                    exit =
                        shrinkVertically(
                            animationSpec = coreSizeFast,
                            shrinkTowards = Alignment.Top,
                        ) + fadeOut(coreEffectsFast),
                ) {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .height(Space.s800)
                                .padding(horizontal = Space.s100),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s100),
                    ) {
                        BackNavigationIcon(
                            onBack = { if (isPreview) isPreview = false else handleExit() },
                            description = strings.back,
                            colors =
                                MochiButtonDefaults.colors(MochiButtonStyle.Tonal)
                                    .copy(
                                        container = editorColors.buttonContainer,
                                        content = editorColors.buttonContent,
                                    ),
                        )
                        // 從 PDF 匯入的筆記：頂欄多一顆入口。
                        // 已關聯原始檔→打開原始版面；還沒關聯→當場指定一次（舊筆記就是這種）。
                        // 轉出來的文字沒有版面（表格、圖片、公式都在轉換中損失），
                        // 需要對照原文時不必離開 App。
                        val pdfUri = note?.sourceUri.orEmpty()
                        if (note?.sourceFormat == ImportFormat.PDF.id) {
                            val linked = pdfUri.isNotBlank()
                            EditorToolButton(
                                icon = if (linked) AppIcons.PictureAsPdf else AppIcons.AddLink,
                                description =
                                    if (linked) strings.editorOpenPdf else strings.editorLinkPdf,
                                containerColor = editorColors.buttonContainer,
                                contentColor = editorColors.buttonContent,
                                onClick = {
                                    if (linked) {
                                        onOpenSourcePdf(pdfUri)
                                    } else {
                                        openPdfPicker()
                                    }
                                },
                            )
                        }
                        EditorToolButton(
                            icon = if (isPreview) AppIcons.Edit else AppIcons.Visibility,
                            description = if (isPreview) strings.backToEdit else strings.preview,
                            containerColor = editorColors.buttonContainer,
                            contentColor = editorColors.buttonContent,
                            onClick = { isPreview = !isPreview },
                        )
                        if (isPreview) {
                            EditorToolButton(
                                icon = AppIcons.Settings,
                                description = strings.previewSettings,
                                containerColor = editorColors.buttonContainer,
                                contentColor = editorColors.buttonContent,
                                onClick = { showPreviewSettings = true },
                            )
                        }
                        Spacer(modifier = Modifier.width(Space.s100))
                        // 標題：整個剩餘寬度都給它，且左緣固定在第一顆圓鈕之後。
                        Box(modifier = Modifier.weight(1f)) {
                            if (isPreview) {
                                Text(strings.preview, style = MochiTheme.textStyles.titleLarge)
                            } else {
                                // 標題與保存狀態共用同一個位置：內容存好之後標題淡出、
                                // 換成「已保存」；一打字（或點一下標題）標題就淡回來。
                                // 標題內容本身完全不變。
                                val titleAlpha by
                                    animateFloatAsState(
                                        targetValue = if (showSaveHint) 0f else 1f,
                                        animationSpec = coreEffectsFast,
                                        label = "title-alpha",
                                    )
                                val hintAlpha by
                                    animateFloatAsState(
                                        targetValue = if (showSaveHint) 1f else 0f,
                                        // 顏色與透明度走 effects spring，不與標題各自寫不同時長。
                                        animationSpec = coreEffectsFast,
                                        label = "save-hint-alpha",
                                    )
                                Box {
                                    BasicTextField(
                                        value = titleValue,
                                        onValueChange = { next ->
                                            titleValue = next
                                            noteEdited(title = next.text)
                                            recordHistory()
                                        },
                                        singleLine = true,
                                        textStyle =
                                            MochiTheme.textStyles.titleLarge.copy(
                                                color = editorColors.onBackground
                                            ),
                                        cursorBrush = SolidColor(caretColor),
                                        onTextLayout = { titleOverflow = it.didOverflowWidth },
                                        modifier =
                                            Modifier.fillMaxWidth()
                                                .alpha(titleAlpha)
                                                .onFocusChanged { titleFocused = it.isFocused }
                                                .onPreviewKeyEvent { event ->
                                                    val key = event.nativeKeyEvent
                                                    if (
                                                        key.action != KeyEvent.ACTION_DOWN ||
                                                            isPreview
                                                    )
                                                        return@onPreviewKeyEvent false
                                                    when {
                                                        key.keyCode == KeyEvent.KEYCODE_S &&
                                                            (key.isCtrlPressed ||
                                                                key.isMetaPressed) ->
                                                            viewModel.flushNote(noteId)
                                                        key.keyCode == KeyEvent.KEYCODE_ENTER &&
                                                            titleValue.composition == null ->
                                                            focusRequester.requestFocus()
                                                        else -> return@onPreviewKeyEvent false
                                                    }
                                                    true
                                                }
                                                .fadeEdges(
                                                    start = fadeStart,
                                                    end = fadeEnd,
                                                    tailColor = editorColors.topBar,
                                                ),
                                        decorationBox = { innerTextField ->
                                            Box {
                                                if (titleValue.text.isEmpty()) {
                                                    Text(
                                                        text = strings.titlePlaceholder,
                                                        style = MochiTheme.textStyles.titleLarge,
                                                        color = editorColors.onBackgroundVariant,
                                                    )
                                                }
                                                innerTextField()
                                            }
                                        },
                                    )
                                    if (hintAlpha > 0.01f) {
                                        Text(
                                            text = saveHintText,
                                            style = MochiTheme.textStyles.labelLarge,
                                            color = saveHintColor,
                                            maxLines = 1,
                                            modifier =
                                                Modifier.align(Alignment.CenterStart)
                                                    .fillMaxWidth()
                                                    .alpha(hintAlpha),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // 內容區吃剩下的高度，Crossfade 在裡面照舊滿版。
            Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                MochiBlurCrossfade(
                    targetState = isPreview,
                    modifier = Modifier.fillMaxSize(),
                    transition = MochiBlurTransitions.Subtle,
                ) { preview ->
                    if (preview) {
                        MarkdownPreview(
                            markdown = source,
                            config = previewConfig,
                            palette = palette,
                            vertical = verticalLayout,
                            noteUri = note?.uriString,
                            // 橫排 HTML 自帶頁尾留白，直排則限制行高，避免最後一字壓到手勢列。
                            modifier =
                                if (verticalLayout)
                                    Modifier.fillMaxSize().appNavigationBarsPadding()
                                else Modifier.fillMaxSize(),
                        )
                    } else {
                        // 手勢期間不讓 Compose 自己把游標帶進畫面：長按選字時焦點先到、選取後到，
                        // 系統會拿「舊游標」去捲動，那就是跳到文件開頭的原因。
                        CompositionLocalProvider(
                            LocalBringIntoViewSpec provides bringIntoViewSpec
                        ) {
                            Box(
                                modifier =
                                    Modifier.fillMaxSize()
                                        .background(editorBackground)
                                        .onGloballyPositioned {
                                            editorOrigin = it.positionInWindow()
                                        }
                                        .onPreviewKeyEvent { event ->
                                            val key = event.nativeKeyEvent
                                            if (
                                                key.action == KeyEvent.ACTION_DOWN &&
                                                    !verticalLayout
                                            ) {
                                                keyboardMove =
                                                    key.keyCode in
                                                        KeyEvent.KEYCODE_DPAD_UP..KeyEvent
                                                                .KEYCODE_DPAD_RIGHT ||
                                                        key.keyCode == KeyEvent.KEYCODE_MOVE_HOME ||
                                                        key.keyCode == KeyEvent.KEYCODE_MOVE_END ||
                                                        key.keyCode == KeyEvent.KEYCODE_PAGE_UP ||
                                                        key.keyCode == KeyEvent.KEYCODE_PAGE_DOWN
                                            }
                                            false
                                        }
                                        .editorShortcuts(
                                            onSave = { viewModel.flushNote(noteId) },
                                            onUndo = {
                                                editHistory.undo()?.let { applyHistory(it) }
                                            },
                                            onRedo = {
                                                editHistory.redo()?.let { applyHistory(it) }
                                            },
                                            onMenu = {
                                                menuAnchor =
                                                    if (verticalLayout) Offset.Zero
                                                    else
                                                        Offset(
                                                            caretRect.left + bodyTextLeftPx,
                                                            (caretRect.bottom + bodyTextTopPx -
                                                                    bodyScroll.value)
                                                                .coerceIn(
                                                                    0f,
                                                                    bodyViewportPx.toFloat(),
                                                                ),
                                                        )
                                            },
                                            onLink = { quickAction(QuickAction.LINK) },
                                            onHeading = ::changeHeading,
                                            onFormat = ::applyFormat,
                                        )
                                        // 紙張與背景延伸到小白條下方，僅底欄按鈕與最後一行避讓。
                                        .imePadding()
                                        .onSizeChanged {
                                            if (bodyViewportPx != it.height)
                                                bodyViewportPx = it.height
                                        }
                                        .pointerInput(Unit) {
                                            try {
                                                awaitPointerEventScope {
                                                    while (true) {
                                                        val event =
                                                            awaitPointerEvent(
                                                                PointerEventPass.Initial
                                                            )
                                                        bringIntoViewSpec.gestureInProgress =
                                                            event.changes.any { it.pressed }
                                                        if (bringIntoViewSpec.gestureInProgress)
                                                            keyboardMove = false
                                                    }
                                                }
                                            } finally {
                                                // 手勢被系統打斷（切到別的視窗、節點被移除）時別把旗標留在 true。
                                                bringIntoViewSpec.gestureInProgress = false
                                            }
                                        }
                            ) {
                                // 留白手勢掛在編輯器父層，讓文字欄位與作文格先處理點擊。
                                // 同層滿版 clickable 會攔走正文觸控，只聚焦而無法移動游標。
                                val paperTap =
                                    Modifier.clickable(
                                        indication = null,
                                        interactionSource = remember { MutableInteractionSource() },
                                        onClick = ::requestEditing,
                                    )
                                if (backgroundBitmap != null) {
                                    Image(
                                        bitmap = backgroundBitmap,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                val bodyTextStyle =
                                    MochiTheme.textStyles.bodyLarge.copy(
                                        color = editorColors.onBackground,
                                        fontFamily = bodyFontFamily,
                                    )
                                fun openMenu(anchor: Offset, offset: Int) {
                                    if (bodyFieldValue.selection.collapsed) {
                                        bodyFieldValue =
                                            bodyFieldValue.copy(
                                                selection = TextRange(offset),
                                                composition = null,
                                            )
                                    }
                                    focusRequester.requestFocus()
                                    menuAnchor = anchor - editorOrigin
                                }
                                if (verticalLayout) {
                                    // 直排字欄自訂手勢不消耗按下事件，留白仍由下層接收。
                                    Box(Modifier.matchParentSize().then(paperTap))
                                    VerticalBodyEditor(
                                        value = bodyFieldValue,
                                        tasks = taskLines,
                                        onValueChange = ::onBodyInput,
                                        textStyle = bodyTextStyle,
                                        focusRequester = focusRequester,
                                        bottomReserve = editorBottomReserve,
                                        showLineNumbers = appSettings.showLineNumbers,
                                        writingGuide = writingGuide,
                                        onContextMenu = ::openMenu,
                                        hardwareKeyboard = hardwareKeyboard,
                                        placeholder = strings.bodyPlaceholder,
                                        accentColor = caretColor,
                                        variantColor = editorColors.onBackgroundVariant,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Column(
                                        modifier =
                                            Modifier.fillMaxSize()
                                                .then(paperTap)
                                                .verticalScroll(bodyScroll)
                                                .padding(
                                                    start = Space.s200,
                                                    end = Space.s200,
                                                    top = Space.s100,
                                                ),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        // 作文格的橫排改由我們自己排：一格一字、自己決定換行與位置。
                                        // 交給文字引擎就永遠差一點——它按比例排，格子是等寬的，
                                        // 兩套座標系放一起，誤差必定逐字累積。
                                        BoxWithConstraints(
                                            modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()
                                        ) {
                                            // 無與分隔線共用文字排版。只換底線時 BasicTextField 不一定會再次回呼
                                            // onTextLayout。
                                            val gridActive = writingGuide == WritingGuide.GRID
                                            var bodyLayout by
                                                remember(noteId, gridActive) {
                                                    mutableStateOf<TextLayoutResult?>(null)
                                                }
                                            // 版心只套在正文；背景、輔助線外框與工具列仍填滿視窗。
                                            // 三個尺寸分開：字身（1em）、列距（比字身寬）、行距（比格高）。
                                            val fontPx =
                                                with(density) { bodyTextStyle.fontSize.toPx() }
                                            val cellPx = fontPx * CELL_PITCH_EM
                                            val columns =
                                                max(1, floor(constraints.maxWidth / cellPx).toInt())
                                            val cellLayout =
                                                if (gridActive) {
                                                    remember(bodyFieldValue.text, columns) {
                                                        buildHCellLayout(
                                                            bodyFieldValue.text,
                                                            columns,
                                                        )
                                                    }
                                                } else null
                                            // 行距比格高多一些，字下方才有空隙。
                                            val rowPitchPx = fontPx * ROW_PITCH_EM
                                            val offset = bodyFieldValue.selection.end
                                            val currentRect =
                                                if (cellLayout != null) {
                                                    val point =
                                                        cellLayout.caretPosition(
                                                            offset,
                                                            cellPx,
                                                            rowPitchPx,
                                                        )
                                                    Rect(
                                                        point.x,
                                                        point.y,
                                                        point.x,
                                                        point.y + cellPx,
                                                    )
                                                } else {
                                                    bodyLayout
                                                        ?.takeIf {
                                                            it.layoutInput.text.text ==
                                                                bodyFieldValue.text
                                                        }
                                                        ?.getCursorRect(offset) ?: caretRect
                                                }
                                            LaunchedEffect(currentRect) { caretRect = currentRect }
                                            val nativeCursor = !gridActive && bodyLayout == null
                                            // 內層在 verticalScroll 裡，maxHeight 是無限大，拿不到可視高度，
                                            // 改用外層 Box 實測的高度，再扣掉上下內距與底部工具列的預留。
                                            val viewportPx =
                                                (bodyViewportPx -
                                                        with(density) {
                                                            (Space.s100 + editorBottomReserve)
                                                                .toPx()
                                                        })
                                                    .coerceAtLeast(1f)
                                            // 格子紙要鋪滿整個可視區，而不是只鋪到最後一行字：
                                            // 只鋪內容高度的話，短內容下面三分之二會是一片空白，
                                            // 看起來就像格子畫到一半斷掉。
                                            val editorHeightPx =
                                                max(
                                                    (cellLayout?.rows ?: 1) * rowPitchPx,
                                                    viewportPx,
                                                )
                                            val editorHeight =
                                                with(density) { editorHeightPx.toDp() }

                                            // 作文格時，選取底色與組字底線都由 Canvas 自己畫（見下方
                                            // HorizontalCellText），欄位要保持透明，否則字下會多印一層。
                                            // 但這組透明色不能套到一般橫排：BasicTextField 的選取底色與
                                            // 頭尾把手全由它決定，整組透明就只剩浮動工具列、看不出選了
                                            // 哪些字。非作文格改回 accent，數值與直排、作文格一致。
                                            val selectionColors =
                                                remember(editorColors.accent, gridActive) {
                                                    if (gridActive) {
                                                        TextSelectionColors(
                                                            handleColor = Color.Transparent,
                                                            backgroundColor = Color.Transparent,
                                                        )
                                                    } else {
                                                        TextSelectionColors(
                                                            handleColor = editorColors.accent,
                                                            backgroundColor =
                                                                editorColors.accent.copy(
                                                                    alpha = 0.32f
                                                                ),
                                                        )
                                                    }
                                                }
                                            CompositionLocalProvider(
                                                LocalTextSelectionColors provides selectionColors
                                            ) {
                                                BasicTextField(
                                                    value = bodyFieldValue,
                                                    onValueChange = ::onBodyInput,
                                                    // 作文格時文字由下面的 Canvas 自己畫，這裡只負責輸入，
                                                    // 所以字與游標都設成透明，避免出現兩份。
                                                    textStyle =
                                                        if (gridActive) {
                                                            bodyTextStyle.copy(
                                                                color = Color.Transparent
                                                            )
                                                        } else {
                                                            bodyTextStyle
                                                        },
                                                    // 作文格的字由 Canvas 自己畫，套 transformation 反而會多一層；
                                                    // 其餘情況把 `- [ ]` 藏起來、已勾選的行變灰加刪除線。
                                                    visualTransformation =
                                                        if (gridActive) {
                                                            VisualTransformation.None
                                                        } else {
                                                            taskTransformation
                                                        },
                                                    cursorBrush =
                                                        SolidColor(
                                                            if (nativeCursor) caretColor
                                                            else Color.Unspecified
                                                        ),
                                                    onTextLayout = {
                                                        if (!gridActive) bodyLayout = it
                                                    },
                                                    modifier =
                                                        Modifier.fillMaxWidth()
                                                            // 固定高度會把溢出可視區的段落直接裁掉，外層又因為
                                                            // 「內容就只有這麼高」而滑不動——結果就是只能看到上面一小段正文。
                                                            // 作文格是自己排版、行數已知，才用固定高度；其餘一律讓它跟著內容長。
                                                            .then(
                                                                if (gridActive) {
                                                                    Modifier.height(editorHeight)
                                                                } else {
                                                                    Modifier.heightIn(
                                                                        min = editorHeight
                                                                    )
                                                                }
                                                            )
                                                            .focusRequester(focusRequester)
                                                            .onFocusChanged {
                                                                bodyFocused = it.isFocused
                                                            }
                                                            .then(
                                                                if (cellLayout != null) {
                                                                    Modifier.cellNavigation(
                                                                        bodyFieldValue,
                                                                        cellLayout::moveCaret,
                                                                    ) {
                                                                        bodyFieldValue = it
                                                                    }
                                                                } else {
                                                                    Modifier.editorRightClick {
                                                                        anchor,
                                                                        local ->
                                                                        openMenu(
                                                                            anchor,
                                                                            bodyLayout
                                                                                ?.getOffsetForPosition(
                                                                                    local
                                                                                ) ?: offset,
                                                                        )
                                                                    }
                                                                }
                                                            )
                                                            .onGloballyPositioned { coords ->
                                                                // 相對滾動內容的起點，等於欄位上方那段內距。
                                                                val top =
                                                                    coords.positionInParent().y
                                                                if (top != bodyTextTopPx)
                                                                    bodyTextTopPx = top
                                                                bodyTextLeftPx =
                                                                    coords.positionInWindow().x -
                                                                        editorOrigin.x
                                                            },
                                                    decorationBox = { innerTextField ->
                                                        Box {
                                                            if (!gridActive) {
                                                                val layout = bodyLayout
                                                                if (
                                                                    writingGuide ==
                                                                        WritingGuide.RULED &&
                                                                        layout != null
                                                                ) {
                                                                    val measurer =
                                                                        rememberTextMeasurer()
                                                                    RuledBackground(
                                                                        layout,
                                                                        rememberGridInk(
                                                                                bodyTextStyle
                                                                            )
                                                                            .centerFromBaseline,
                                                                        measuredLineAdvance(
                                                                            measurer,
                                                                            bodyTextStyle,
                                                                        ) ?: fontPx,
                                                                        editorColors
                                                                            .onBackgroundVariant,
                                                                        Modifier.matchParentSize(),
                                                                    )
                                                                }
                                                                if (bodyFieldValue.text.isEmpty()) {
                                                                    Text(
                                                                        text =
                                                                            strings.bodyPlaceholder,
                                                                        style =
                                                                            MochiTheme.textStyles
                                                                                .bodyLarge,
                                                                        color =
                                                                            editorColors
                                                                                .onBackgroundVariant,
                                                                    )
                                                                }
                                                            }
                                                            innerTextField()
                                                            if (!gridActive) {
                                                                if (
                                                                    !nativeCursor &&
                                                                        bodyFocused &&
                                                                        bodyFieldValue.selection
                                                                            .collapsed
                                                                ) {
                                                                    val point by
                                                                        rememberSmoothCaret(
                                                                            currentRect.topLeft,
                                                                            currentRect !=
                                                                                Rect.Zero,
                                                                            bodyScroll
                                                                                .isScrollInProgress ||
                                                                                bodyFieldValue
                                                                                    .composition !=
                                                                                    null,
                                                                        )
                                                                    val glyphWidth =
                                                                        bodyLayout
                                                                            ?.takeIf {
                                                                                it.layoutInput.text
                                                                                    .text ==
                                                                                    bodyFieldValue
                                                                                        .text &&
                                                                                    offset <
                                                                                        bodyFieldValue
                                                                                            .text
                                                                                            .length &&
                                                                                    bodyFieldValue
                                                                                        .text[
                                                                                            offset] !=
                                                                                        '\n'
                                                                            }
                                                                            ?.getBoundingBox(offset)
                                                                            ?.width
                                                                            ?.takeIf { it > 0f }
                                                                            ?: fontPx
                                                                    Canvas(
                                                                        Modifier.matchParentSize()
                                                                    ) {
                                                                        val start =
                                                                            point ?: return@Canvas
                                                                        drawEditorCaret(
                                                                            start,
                                                                            Size(
                                                                                glyphWidth,
                                                                                currentRect.height,
                                                                            ),
                                                                            caretColor,
                                                                            appSettings.caret.shape,
                                                                        )
                                                                    }
                                                                }
                                                                TaskCheckboxOverlay(
                                                                    layout =
                                                                        bodyLayout ?: return@Box,
                                                                    tasks = taskLines,
                                                                    checkedColor = taskCheckedColor,
                                                                    onToggle = { task ->
                                                                        val next =
                                                                            TaskLines.toggle(
                                                                                bodyFieldValue.text,
                                                                                task,
                                                                            )
                                                                        bodyFieldValue =
                                                                            bodyFieldValue.copy(
                                                                                text = next,
                                                                                selection =
                                                                                    TextRange(
                                                                                        bodyFieldValue
                                                                                            .selection
                                                                                            .start
                                                                                            .coerceIn(
                                                                                                0,
                                                                                                next
                                                                                                    .length,
                                                                                            )
                                                                                    ),
                                                                                composition = null,
                                                                            )
                                                                        noteEdited(body = next)
                                                                        recordHistory()
                                                                    },
                                                                    modifier =
                                                                        Modifier.matchParentSize(),
                                                                )
                                                            }
                                                        }
                                                    },
                                                )
                                            }
                                            if (gridActive && cellLayout != null) {
                                                HorizontalCellText(
                                                    layout = cellLayout,
                                                    cellPx = cellPx,
                                                    fontPx = fontPx,
                                                    style = bodyTextStyle,
                                                    textColor = editorColors.onBackground,
                                                    caretColor = caretColor,
                                                    // 22% 在淺色紙上幾乎看不見；32% 才辨識得出範圍（見
                                                    // HorizontalCellText）。
                                                    selectionColor =
                                                        editorColors.accent.copy(alpha = 0.32f),
                                                    guideColor =
                                                        editorColors.onBackgroundVariant.copy(
                                                            alpha = 0.16f
                                                        ),
                                                    composing =
                                                        bodyFieldValue.composition != null ||
                                                            bodyScroll.isScrollInProgress,
                                                    selection = bodyFieldValue.selection,
                                                    caretVisible = bodyFocused,
                                                    rowPitchPx = rowPitchPx,
                                                    scrollState = bodyScroll,
                                                    viewportHeightPx = viewportPx,
                                                    modifier =
                                                        Modifier.fillMaxWidth()
                                                            .height(editorHeight)
                                                            .editorRightClick { anchor, local ->
                                                                openMenu(
                                                                    anchor,
                                                                    cellLayout.offsetAt(
                                                                        local.x,
                                                                        local.y,
                                                                        cellPx,
                                                                        rowPitchPx,
                                                                    ),
                                                                )
                                                            },
                                                    onTap = { offset ->
                                                        bodyFieldValue =
                                                            bodyFieldValue.copy(
                                                                selection = TextRange(offset),
                                                                composition = null,
                                                            )
                                                        requestEditing()
                                                    },
                                                    onSelect = { range ->
                                                        bodyFieldValue =
                                                            bodyFieldValue.copy(
                                                                selection = range,
                                                                composition = null,
                                                            )
                                                    },
                                                    onSelectionEnd = { position ->
                                                        menuAnchor =
                                                            position +
                                                                Offset(
                                                                    bodyTextLeftPx,
                                                                    bodyTextTopPx - bodyScroll.value,
                                                                )
                                                    },
                                                )
                                                if (bodyFieldValue.text.isEmpty()) {
                                                    Text(
                                                        text = strings.bodyPlaceholder,
                                                        style = MochiTheme.textStyles.bodyLarge,
                                                        color = editorColors.onBackgroundVariant,
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(editorBottomReserve))
                                    }
                                }

                                menuAnchor?.let { anchor ->
                                    EditorQuickMenu(
                                        anchor = anchor,
                                        selected = !bodyFieldValue.selection.collapsed,
                                        onDismiss = { menuAnchor = null },
                                        onAction = ::quickAction,
                                        onHeading = ::changeHeading,
                                        onFormat = ::applyFormat,
                                    )
                                }

                                BoxWithConstraints(
                                    Modifier.align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(editorColors.bottomBar)
                                        .appNavigationBarsPadding()
                                        .padding(Space.s100)
                                ) {
                                    // 保留七個固定的點擊區，復原／重做出現時不移動其他按鈕。
                                    val slot =
                                        Modifier.width(minOf(Space.s600, maxWidth / 7))
                                            .height(Space.s600)
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        EditorToolButton(
                                            modifier = slot,
                                            icon = AppIcons.Add,
                                            description = strings.insert,
                                            containerColor = editorColors.buttonContainer,
                                            contentColor = editorColors.buttonContent,
                                            onClick = { openSheet(EditorSheet.INSERT) },
                                        )
                                        EditorToolButton(
                                            modifier = slot,
                                            icon = AppIcons.Palette,
                                            description = strings.style,
                                            containerColor = editorColors.buttonContainer,
                                            contentColor = editorColors.buttonContent,
                                            onClick = { openSheet(EditorSheet.STYLE) },
                                        )
                                        EditorToolButton(
                                            modifier = slot,
                                            icon = AppIcons.FormatSize,
                                            description = strings.format,
                                            containerColor = editorColors.buttonContainer,
                                            contentColor = editorColors.buttonContent,
                                            onClick = { openSheet(EditorSheet.FORMAT) },
                                        )
                                        Spacer(Modifier.weight(1f))
                                        if (canUndo || canRedo) {
                                            EditorToolButton(
                                                modifier = slot,
                                                icon = AppIcons.Undo,
                                                description = strings.editorUndo,
                                                enabled = canUndo,
                                                containerColor = editorColors.buttonContainer,
                                                contentColor = editorColors.buttonContent,
                                                onClick = {
                                                    editHistory.undo()?.let { applyHistory(it) }
                                                },
                                            )
                                            EditorToolButton(
                                                modifier = slot,
                                                icon = AppIcons.Redo,
                                                description = strings.editorRedo,
                                                enabled = canRedo,
                                                containerColor = editorColors.buttonContainer,
                                                contentColor = editorColors.buttonContent,
                                                onClick = {
                                                    editHistory.redo()?.let { applyHistory(it) }
                                                },
                                            )
                                        }
                                        EditorToolButton(
                                            modifier = slot,
                                            icon =
                                                if (immersive) AppIcons.FullscreenExit
                                                else AppIcons.Fullscreen,
                                            description =
                                                if (immersive) strings.editorExitFullscreen
                                                else strings.editorEnterFullscreen,
                                            containerColor = editorColors.buttonContainer,
                                            contentColor =
                                                if (immersive) editorColors.accent
                                                else editorColors.buttonContent,
                                            onClick = { onImmersiveChange(!immersive) },
                                        )
                                        EditorToolButton(
                                            modifier = slot,
                                            icon = AppIcons.MoreVert,
                                            description = strings.more,
                                            containerColor = editorColors.buttonContainer,
                                            contentColor = editorColors.buttonContent,
                                            onClick = { openSheet(EditorSheet.MORE) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorToolButton(
    icon: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MochiTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MochiTheme.colorScheme.onSurfaceVariant,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val background =
        if (enabled && pressed) contentColor.copy(alpha = 0.12f).compositeOver(containerColor)
        else containerColor
    Box(
        modifier
            .size(Space.s600)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(Space.s500)
                .alpha(if (enabled) 1f else 0.38f)
                .background(background, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MochiIonicon(
                name = icon,
                contentDescription = description,
                tint = contentColor,
                modifier = Modifier.size(Space.s250),
            )
        }
    }
}

/** 背景色預覽圓點；「默認」用當前主題 surface，讓「跟隨主題」這件事看得出來。 */
@Composable
private fun BackgroundSwatch(preset: NoteBackground) {
    val color = preset.surface?.let { Color(it) } ?: MochiTheme.colorScheme.surface
    Box(
        modifier =
            Modifier.size(Space.s200)
                .background(color, CircleShape)
                .border(1.dp, MochiTheme.colorScheme.outlineVariant, CircleShape)
    )
}

/**
 * 編輯頁的一整套顏色。
 *
 * 固定色系（非「默認」）不會隨系統亮暗翻轉：文字、頂欄、底欄、按鈕、強調色 都由預設自己帶，對比度在定義時就固定下來，避免出現「淺底配白字」這種反色錯誤。
 */
private data class EditorColors(
    val background: Color,
    val onBackground: Color,
    val onBackgroundVariant: Color,
    val topBar: Color,
    val bottomBar: Color,
    val accent: Color,
    val error: Color,
    val buttonContainer: Color,
    val buttonContent: Color,
    val isDark: Boolean,
    val isFixed: Boolean,
)

@Composable
private fun rememberEditorColors(
    preset: NoteBackground,
    hasImage: Boolean = false,
    ink: NoteBackgroundInk = NoteBackgroundInk.AUTO,
): EditorColors {
    val scheme = MochiTheme.colorScheme
    return remember(preset, scheme, hasImage, ink) {
        val background = preset.surface?.let { Color(it) } ?: scheme.surface
        // 圖片背景時 preset 的文字色沒有意義（圖片自己決定底色），改用使用者指定的深淺。
        val forcedInk = if (hasImage && ink != NoteBackgroundInk.AUTO) ink else null
        val onBackground =
            when (forcedInk) {
                NoteBackgroundInk.DARK -> FixedColors.darkInk
                NoteBackgroundInk.LIGHT -> FixedColors.lightInk
                else -> preset.onSurface?.let { Color(it) } ?: scheme.onSurface
            }
        val onVariant =
            when (forcedInk) {
                // 次要文字是同一個墨色調淡，不要借用主題的 onSurfaceVariant：
                // 深色主題的淺灰放在照片上會直接消失。
                NoteBackgroundInk.DARK -> FixedColors.darkInk.copy(alpha = 0.66f)
                NoteBackgroundInk.LIGHT -> FixedColors.lightInk.copy(alpha = 0.72f)
                else -> preset.onSurfaceVariant?.let { Color(it) } ?: scheme.onSurfaceVariant
            }
        val fixedLook = preset.isFixed || forcedInk != null
        // 「底色是深是淺」在有圖片時取墨色本身：圖片亮度是隨機的，
        // 但使用者選了深字，就代表他認為底是淺的（狀態列圖標要跟著變黑）。
        val dark =
            when (forcedInk) {
                NoteBackgroundInk.DARK -> false
                NoteBackgroundInk.LIGHT -> true
                else -> background.luminance() < 0.5f
            }
        EditorColors(
            background = background,
            onBackground = onBackground,
            onBackgroundVariant = onVariant,
            topBar = preset.topBar?.let { Color(it) } ?: scheme.surfaceContainer,
            bottomBar = preset.bottomBar?.let { Color(it) } ?: Color.Transparent,
            accent = preset.accent?.let { Color(it) } ?: scheme.primary,
            // error 也要跟固定色系配對：深底用淺紅、淺底用深紅，
            // 不能借用相反主題的 error（深色主題的淺紅放在米紙上幾乎看不見）。
            error =
                when {
                    !fixedLook -> scheme.error
                    dark -> FixedColors.errorOnDark
                    else -> FixedColors.errorOnLight
                },
            buttonContainer =
                if (fixedLook) {
                    onBackground.copy(alpha = 0.08f)
                } else {
                    scheme.surfaceContainerHigh
                },
            buttonContent = onVariant,
            isDark = dark,
            isFixed = fixedLook,
        )
    }
}

/**
 * 格式面板的一顆 chip。
 *
 * 原本是固定 48dp 的圓，中文標籤（「一級標題」「螢光筆」）放不進 48dp 就被折成兩行、 衝出圓形。改成 **寬度跟著字走** 的膠囊——這正是 `MochiChip` 的作法
 * （label 單行、左右 14dp、`MochiChipDefaults.Height`）。
 *
 * 這裡改用 `MochiChip` 而不是自繪：換庫那一輪把 `label` 參數留在簽名裡， 但 `Box { }` 的內容是空的，整個 FORMAT 面板（14 個格式動作 + 11
 * 個數學符號） 因此畫成一排**空白圓**。改走 Mochi 原件後，內容與按壓回饋都由元件負責， 不會再出現「有外框、沒有字」這種只有裝機才看得出來的缺口。
 */
@Composable
private fun FormatChip(label: String, onClick: () -> Unit) {
    MochiChip(label = label, selected = false, onClick = onClick)
}

/** 「另存新檔」的契約：檔名與 MIME 由呼叫端帶進來。 內建的 CreateDocument 只有在建構時能指定 MIME，沒辦法一個 launcher 對應五種格式。 */
private class CreateDocumentContract : ActivityResultContract<DocumentRequest, Uri?>() {
    override fun createIntent(context: Context, input: DocumentRequest): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = input.mimeType
            putExtra(Intent.EXTRA_TITLE, input.fileName)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}
