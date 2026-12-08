package com.yuzlyn.mdeditor.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.yuzlyn.mdeditor.ui.component.pressRipple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.backgrounds.BackgroundStore
import com.yuzlyn.mdeditor.data.settings.AppSettings
import com.yuzlyn.mdeditor.data.settings.NoteBackground
import com.yuzlyn.mdeditor.data.settings.NoteBackgroundInk
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.i18n.label
import com.yuzlyn.mdeditor.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.yuzlyn.mdeditor.ui.theme.AppAlertDialog
import com.yuzlyn.mdeditor.ui.theme.appMinimumTouchTarget

/**
 * 筆記背景：預設（莫奈）／純色／圖片，三者互斥。
 *
 * 「默認」交還給主題（Monet 取色、深色模式會跟著翻），純色與圖片則是使用者
 * 明確指定的結果，不隨系統亮暗改變。選了圖片就自動把純色清掉，
 * 不會出現「圖片底下還藏著一個米紙色」這種曖昧狀態。
 */
@Composable
fun NoteBackgroundSettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var images by remember { mutableStateOf(BackgroundStore.list(context)) }
    var pendingDelete by remember { mutableStateOf<File?>(null) }

    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val path = withContext(Dispatchers.IO) { BackgroundStore.import(context, uri) }
            images = BackgroundStore.list(context)
            if (path != null) {
                onChange(
                    settings.copy(
                        noteBackground = path,
                        noteBackgroundPreset = NoteBackground.DEFAULT.id
                    )
                )
            }
        }
    }

    SettingsDetailScaffold(title = strings.noteBackgroundPage, onBack = onBack) {
        DetailSection(strings.cardShapeDefault) {
            val defaultSelected = settings.noteBackground.isBlank() &&
                settings.background == NoteBackground.DEFAULT
            SettingsRadioRow(
                selected = defaultSelected,
                onClick = {
                    if (!defaultSelected) {
                        onChange(
                            settings.copy(
                                noteBackground = "",
                                noteBackgroundPreset = NoteBackground.DEFAULT.id
                            )
                        )
                    }
                }
            ) {
                RadioLabel(strings.noteBackgroundDefault, defaultSelected)
            }
        }

        DetailSection(strings.noteBackgroundColor) {
            NoteBackground.entries
                .filter { it != NoteBackground.DEFAULT }
                .forEach { preset ->
                    val selected = settings.noteBackground.isBlank() &&
                        settings.background == preset
                    SettingsRadioRow(
                        selected = selected,
                        onClick = {
                            onChange(
                                settings.copy(
                                    noteBackground = "",
                                    noteBackgroundPreset = preset.id
                                )
                            )
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.s150)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(Space.s300)
                                    .clip(MochiRoundedRectangle(Space.s100))
                                    .background(Color(preset.surface ?: 0xFF000000))
                                    .border(
                                        width = 1.dp,
                                        color = MochiTheme.colorScheme.outlineVariant,
                                        shape = MochiRoundedRectangle(Space.s100)
                                    )
                            )
                            RadioLabel(preset.label(strings), selected)
                        }
                    }
                }
        }

        DetailSection(strings.noteBackground) {
            if (images.isEmpty()) {
                Text(
                    text = strings.noteBackgroundEmpty,
                    style = MochiTheme.textStyles.bodyMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Space.s200, vertical = Space.s150)
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s150),
                verticalArrangement = Arrangement.spacedBy(Space.s150)
            ) {
                images.forEach { file ->
                    ImageThumb(
                        file = file,
                        selected = settings.noteBackground == file.absolutePath,
                        onClick = {
                            onChange(
                                settings.copy(
                                    noteBackground = file.absolutePath,
                                    noteBackgroundPreset = NoteBackground.DEFAULT.id
                                )
                            )
                        },
                        onDelete = { pendingDelete = file }
                    )
                }
                val addTileShape = MochiRoundedRectangle(Space.s200)
                val addTileInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        // 這是一顆「加號按鈕」：裸 clickable 的預設 indication 是不跟圓角的
                        // 平黑矩形，按下去會看到方塊壓在圓角上。改用與外框同形狀的自繪波紋。
                        .pressRipple(
                            interactionSource = addTileInteraction,
                            shape = addTileShape
                        )
                        .clip(addTileShape)
                        .border(
                            width = 1.dp,
                            color = MochiTheme.colorScheme.outlineVariant,
                            shape = addTileShape
                        )
                        .clickable(
                            interactionSource = addTileInteraction,
                            indication = null
                        ) {
                            pickImage.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    MochiIonicon(
name = AppIcons.Add,
                        contentDescription = strings.noteBackgroundImport,
                        tint = MochiTheme.colorScheme.primary
)
                }
            }
            Text(
                text = strings.noteBackgroundImport,
                style = MochiTheme.textStyles.bodySmall,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Space.s100)
            )
        }

        // 文字深淺：只有選了圖片才需要——純色與默認都有配好的對比度。
        // 圖片自己決定底色，只有使用者知道那張照片偏亮還是偏暗。
        if (settings.noteBackground.isNotBlank()) {
            DetailSection(strings.noteBackgroundInk) {
                val ink = settings.backgroundInk
                listOf(
                    NoteBackgroundInk.AUTO to strings.noteBackgroundInkAuto,
                    NoteBackgroundInk.DARK to strings.noteBackgroundInkDark,
                    NoteBackgroundInk.LIGHT to strings.noteBackgroundInkLight
                ).forEach { (option, label) ->
                    SettingsRadioRow(
                        selected = ink == option,
                        onClick = { onChange(settings.copy(noteBackgroundInk = option.id)) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.s150)
                        ) {
                            // 用「紙色 + 墨色」的小樣張表示結果，比三個文字標籤更快看懂差在哪。
                            InkSwatch(option)
                            RadioLabel(label, ink == option)
                        }
                    }
                }
                Text(
                    text = strings.noteBackgroundInkHint,
                    style = MochiTheme.textStyles.bodySmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Space.s200, vertical = Space.s100)
                )
            }
        }
    }

    pendingDelete?.let { file ->
        AppAlertDialog(onDismissRequest = { pendingDelete = null },confirmButton = {
                MochiButton(onClick = {
                    BackgroundStore.delete(file.absolutePath)
                    onChange(
                        if (settings.noteBackground == file.absolutePath) {
                            settings.copy(
                                noteBackground = "",
                                noteBackgroundPreset = NoteBackground.DEFAULT.id
                            )
                        } else {
                            settings
                        }
                    )
                    images = BackgroundStore.list(context)
                    pendingDelete = null
                },style = MochiButtonStyle.Text) { Text(strings.delete) }
            },dismissButton = {
                MochiButton(onClick = { pendingDelete = null },style = MochiButtonStyle.Text) { Text(strings.cancel) }
            },title = { Text(strings.noteBackgroundDeleteTitle) },text = { Text(strings.noteBackgroundDeleteMessage(file.name)) })
    }
}

@Composable
private fun InkSwatch(option: NoteBackgroundInk) {
    // 跟隨主題畫成棋盤格（＝交給主題），深／淺各畫一個對應的小方塊。
    val box = when (option) {
        NoteBackgroundInk.AUTO -> MochiTheme.colorScheme.surfaceContainerHigh
        NoteBackgroundInk.DARK -> Color(0xFFF3EFE8)
        NoteBackgroundInk.LIGHT -> Color(0xFF232527)
    }
    val ink = when (option) {
        NoteBackgroundInk.AUTO -> MochiTheme.colorScheme.onSurfaceVariant
        NoteBackgroundInk.DARK -> Color(0xFF1C1B1F)
        NoteBackgroundInk.LIGHT -> Color(0xFFF7F5F2)
    }
    Box(
        modifier = Modifier
            .size(Space.s300)
            .clip(MochiRoundedRectangle(Space.s100))
            .background(box)
            .border(
                width = 1.dp,
                color = MochiTheme.colorScheme.outlineVariant,
                shape = MochiRoundedRectangle(Space.s100)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "字",
            style = MochiTheme.textStyles.labelSmall,
            color = ink
        )
    }
}

@Composable
private fun ImageThumb(
    file: File,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val bitmap = rememberAvatarBitmap(file.absolutePath)
    val shape = MochiRoundedRectangle(Space.s200)
    val thumbInteraction = remember { MutableInteractionSource() }
    Box(modifier = Modifier.size(96.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // 縮圖是一顆按鈕（選取這張背景）：波紋與外框同一個圓角，
                // 而不是預設 indication 那塊不跟圓角的平黑矩形。
                .pressRipple(interactionSource = thumbInteraction, shape = shape)
                .clip(shape)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) {
                        MochiTheme.colorScheme.primary
                    } else {
                        MochiTheme.colorScheme.outlineVariant
                    },
                    shape = shape
                )
                .clickable(
                    interactionSource = thumbInteraction,
                    indication = null,
                    onClick = onClick
                )
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = file.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(Space.s75)
                        .size(Space.s300)
                        .clip(CircleShape)
                        .background(MochiTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    MochiIonicon(
name = AppIcons.Check,
                        contentDescription = null,
                        tint = MochiTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(Space.s200)
)
                }
            }
        }
        // 刪除角標：視覺 24dp，但按鈕本體要是 48dp 才點得到。
        // 用 `MochiIconButton` 直接拿到 48dp 的圓形按壓區（自帶 Mochi 的按壓回饋），
        // 再自己疊一個 24dp 的半透明圓底——先前的 `.size(24.dp)` + `appMinimumTouchTarget()`
        // 順序寫反了，固定尺寸贏過最小尺寸約束，實際只有 24dp 可點。
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(Space.s50),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(Space.s300)
                    .clip(CircleShape)
                    .background(MochiTheme.colorScheme.surface.copy(alpha = 0.82f)),
                contentAlignment = Alignment.Center
            ) {
                MochiIonicon(
                    name = AppIcons.Close,
                    contentDescription = null,
                    tint = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier.size(Space.s200)
                )
            }
            MochiIconButton(
                onClick = onDelete,
                style = MochiButtonStyle.Text,
                modifier = Modifier.size(Space.s600),
            ) {
                // 圖示畫在下面的圓底上，這裡只留空的內容佔位以維持 48dp 熱區。
            }
        }
    }
}
