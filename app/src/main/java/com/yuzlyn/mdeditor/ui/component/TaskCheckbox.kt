package com.yuzlyn.mdeditor.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import ui.feice.mochi.theme.MochiTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.note.TaskLine
import kotlin.math.roundToInt
import com.yuzlyn.mdeditor.ui.theme.AppMotion

/** 方框的可視尺寸與觸控區。行內控制項搆不到 48dp，40dp 是可點又不會壓到上下行的上限。 */
private val BOX_SIZE = 18.dp
private val TOUCH_SIZE = 40.dp

/**
 * 把 `- [ ]` 這段語法藏起來，並把已勾選那行變灰、加刪除線。
 *
 * 只加 SpanStyle、不改字串長度，所以位移對映可以用 [OffsetMapping.Identity]：
 * 游標、選取、輸入法組字都還對得回原始文字，不必自己維護一張容易錯的換算表。
 *
 * 方框本身不是文字，由 [TaskCheckboxOverlay] 畫在同樣的位置上——文字藏起來但保留寬度，
 * 版面因此不會因為勾選而跳動。
 */
class TaskListTransformation(
    private val tasks: List<TaskLine>,
    /** 已勾選那行的文字色，通常是 `onSurfaceVariant` 再淡一點。 */
    private val checkedColor: Color
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        if (tasks.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val builder = AnnotatedString.Builder(text)
        for (task in tasks) {
            // 語法本體（`- ` 與 `[ ]`）隱形；後面那個空白留著，當作方框與文字的間距。
            builder.addStyle(
                SpanStyle(color = Color.Transparent),
                task.lineStart.coerceIn(0, text.length),
                task.boxEnd.coerceIn(0, text.length)
            )
            if (task.checked) {
                builder.addStyle(
                    SpanStyle(
                        color = checkedColor,
                        textDecoration = TextDecoration.LineThrough
                    ),
                    task.contentStart.coerceIn(0, text.length),
                    task.lineEnd.coerceIn(0, text.length)
                )
            }
        }
        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }
}

/**
 * 把方框畫在每一行待辦的語法位置上。
 *
 * 位置從 [layout] 算：`[` 與 `]` 的 bounding box 取中點，正好是藏起來的 `[ ]` 的位置。
 * 點整塊（含 40dp 觸控區）就翻狀態，並帶 `Role.Checkbox`，TalkBack 會唸出勾選與否。
 */
@Composable
fun TaskCheckboxOverlay(
    layout: TextLayoutResult,
    tasks: List<TaskLine>,
    checkedColor: Color,
    onToggle: (TaskLine) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tasks.isEmpty()) return
    val density = LocalDensity.current
    val touchPx = with(density) { TOUCH_SIZE.toPx() }
    val textLength = layout.layoutInput.text.length
    val borderColor = MochiTheme.colorScheme.onSurfaceVariant
    val fillColor = MochiTheme.colorScheme.primary
    val markColor = MochiTheme.colorScheme.onPrimary

    Box(modifier) {
        tasks.forEach { task ->
            if (task.boxEnd > textLength) return@forEach
            val left = layout.getBoundingBox(task.boxStart.coerceIn(0, textLength - 1))
            val right = layout.getBoundingBox((task.boxEnd - 1).coerceIn(0, textLength - 1))
            val centerX = (left.left + right.right) / 2f
            val centerY = (left.top + left.bottom) / 2f
            // 觸控熱區是 40dp，但畫出來的方框只有 18dp。若用預設 indication，
            // 按住時會出現一整塊 40dp 的黑色方塊——形狀與大小都跟看得見的方框無關，
            // 而且它不跟方框的圓角。這裡改用自繪波紋並裁成同一個圓角方框，
            // 波紋只畫在 18dp 的框上（波紋跟手勢共用同一個 InteractionSource）。
            val interactionSource = remember { MutableInteractionSource() }
            val boxShape = RoundedCornerShape(TASK_PRESS_CORNER)
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (centerX - touchPx / 2f).roundToInt(),
                            (centerY - touchPx / 2f).roundToInt()
                        )
                    }
                    .size(TOUCH_SIZE)
                    .toggleable(
                        value = task.checked,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Checkbox,
                        onValueChange = { onToggle(task) }
                    )
                    .padding((TOUCH_SIZE - BOX_SIZE) / 2)
                    .pressRipple(
                        interactionSource = interactionSource,
                        shape = boxShape,
                        pressedAlpha = 0.12f
                    ),
                contentAlignment = Alignment.Center
            ) {
                TaskCheckMark(
                    checked = task.checked,
                    borderColor = borderColor,
                    fillColor = fillColor,
                    markColor = markColor
                )
            }
        }
    }
}

/**
 * 任務方框按壓波紋的圓角。
 *
 * `pressRipple` 排在 `.padding((TOUCH_SIZE - BOX_SIZE) / 2)` **之後**，所以它拿到的
 * 繪製區域就是 18dp 的方框本身（不是外層 40dp 的熱區）。圓角因此直接取方框
 * `CornerRadius(min * 0.22f)` 同一個比例，遮罩邊緣才會跟畫出來的框貼在同一個位置。
 */
private val TASK_PRESS_CORNER = (BOX_SIZE.value * 0.22f).dp

/**
 * 一個小方框：未勾選是 2dp 描邊，勾選後填主色並畫出勾。
 *
 * 顏色走 effects spring——這是狀態變化，不該彈跳；勾本身走 spatial，
 * 像 designbookmark 的 Checkbox list：筆畫由起點「寫」到終點，不是整條淡入。
 * 筆畫長度夾在 0..1，彈簧的過衝只表現在勾的尺寸上（0.85→1），
 * 不會畫過終點再縮回來——那看起來會像抖了一下。
 *
 * 尺寸不變，所以同一行的文字不會因此重排。
 */
@Composable
private fun TaskCheckMark(
    checked: Boolean,
    borderColor: Color,
    fillColor: Color,
    markColor: Color
) {
    // 動效 token 一定要在組合期讀（MochiTheme.motionScheme 是 @Composable）；
    // 這裡先取成 val，協程／繪製回呼才能安全使用同一份規格。
    // 動效 token 一定要在組合期讀（MochiTheme.motionScheme 是 @Composable）；
    // 這裡先取成 val，協程／繪製回呼才能安全使用同一份規格。
    val motion = MochiTheme.motionScheme
    val fill by animateColorAsState(
        targetValue = if (checked) fillColor else Color.Transparent,
        animationSpec = AppMotion.defaultEffects<androidx.compose.ui.graphics.Color>(),
        label = "task-fill"
    )
    val stroke by animateColorAsState(
        targetValue = if (checked) fillColor else borderColor,
        animationSpec = AppMotion.defaultEffects<androidx.compose.ui.graphics.Color>(),
        label = "task-stroke"
    )
    val mark by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = AppMotion.fastSpatial<Float>(),
        label = "task-mark"
    )

    Canvas(modifier = Modifier.size(BOX_SIZE)) {
        val radius = CornerRadius(size.minDimension * 0.22f)
        drawRoundRect(color = fill, cornerRadius = radius)
        drawRoundRect(
            color = stroke,
            cornerRadius = radius,
            style = Stroke(width = size.minDimension * 0.12f)
        )
        // 未勾選時 mark 停在 0（或 0 附近的彈簧餘量），沒有筆畫要畫。
        if (mark <= 0.01f) return@Canvas
        val progress = mark.coerceIn(0f, 1f)
        val w = size.width
        val h = size.height
        val start = Offset(w * 0.27f, h * 0.52f)
        val corner = Offset(w * 0.44f, h * 0.69f)
        val end = Offset(w * 0.75f, h * 0.32f)
        val firstLength = (corner - start).getDistance()
        val secondLength = (end - corner).getDistance()
        val drawn = (firstLength + secondLength) * progress
        val pathEffect = PathEffect.cornerPathEffect(size.minDimension * 0.12f)
        val strokeWidth = size.minDimension * 0.14f
        val pop = mark.coerceIn(0f, 1.08f)
        scale(scale = 0.85f + 0.15f * pop, pivot = Offset(w / 2f, h / 2f)) {
            val firstPart = (drawn / firstLength).coerceIn(0f, 1f)
            drawLine(
                color = markColor,
                start = start,
                end = start + (corner - start) * firstPart,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
                pathEffect = pathEffect
            )
            if (drawn > firstLength + 0.01f) {
                val secondPart = ((drawn - firstLength) / secondLength).coerceIn(0f, 1f)
                drawLine(
                    color = markColor,
                    start = corner,
                    end = corner + (end - corner) * secondPart,
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                    pathEffect = pathEffect
                )
            }
        }
    }
}
