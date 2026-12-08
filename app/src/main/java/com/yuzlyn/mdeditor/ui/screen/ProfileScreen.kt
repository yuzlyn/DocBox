package com.yuzlyn.mdeditor.ui.screen

import com.yuzlyn.mdeditor.ui.component.BackNavigationIcon
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import com.yuzlyn.mdeditor.ui.theme.AppIcons
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.basic.MochiAvatar
import ui.feice.mochi.basic.MochiButtonDefaults
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import com.yuzlyn.mdeditor.ui.theme.AppSurface
import com.yuzlyn.mdeditor.ui.theme.AppSurfaceFill
import com.yuzlyn.mdeditor.ui.theme.contentColorFor
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yuzlyn.mdeditor.data.profile.ProfileData
import com.yuzlyn.mdeditor.ui.component.ConstrainedContent
import com.yuzlyn.mdeditor.data.profile.githubHandle
import com.yuzlyn.mdeditor.ui.component.PRESSED_SCALE
import com.yuzlyn.mdeditor.ui.i18n.LocalAppStrings
import com.yuzlyn.mdeditor.ui.theme.Space
import com.yuzlyn.mdeditor.ui.theme.AppScaffold

/** 讀取本地頭像檔案為 ImageBitmap；路徑為空或解碼失敗時回傳 null。 */
@Composable
fun rememberAvatarBitmap(avatarPath: String): ImageBitmap? = remember(avatarPath) {
    avatarPath.takeIf { it.isNotBlank() }?.let { path ->
        runCatching { BitmapFactory.decodeFile(path) }.getOrNull()?.asImageBitmap()
    }
}

/**
 * 頭像按下去是**縮小**，和其他按鈕相反。
 *
 * 這是刻意的區分，不是漏改：
 *  - 側欄／頂欄那些「展開、前往」的圓鈕走 Mochi 的預設手感（`pressScale = 1.08`，按住放大）；
 *  - 頭像是「我這個人」的形象，按下去是**縮進來**（`pressScale = 0.88`），
 *    和「點開一份內容」的語義一致，也跟本專案的 `PRESSED_SCALE` 同一個數字。
 *
 * 實作一律走 Mochi 原件：`MochiIconButton` 提供 48dp 的圓形熱區、指尖發光、
 * 跟手形變與回彈（`MochiButtonDefaults.behavior(pressScale = …)` 只換縮放方向），
 * `MochiAvatar` 負責「圓形 + 裁切 + 內容置中」。不要再用 `AppSurface` + 自繪波紋，
 * 那會變成 App 裡第二套按壓語義。
 *
 * **頂欄那顆是例外**：它靜止時就縮到 `48dp × PRESSED_SCALE`，按住才放大回 48dp
 * （倍率 `1 / PRESSED_SCALE`）。縮小比例、回彈曲線都跟其他地方的頭像同一個數字，
 * 差的只有「哪一邊是常態」。這不是第二套按壓語義，是同一套手感的另一種起點。
 *
 * @param size 圓形直徑。注意 Mochi 的按鈕**視覺尺寸就是熱區**（它只做 `size()`，
 *   沒有 M3 那種 `minimumInteractiveComponentSize` 外擴），所以這裡同時決定命中範圍。
 * @param touchSize 熱區下限。頭像預設抬到 48dp（側欄的 40dp 圓形也因此有 48dp 熱區）；
 *   頂欄把它降到跟圓形一樣大，兩顆小鈕才會一起縮小。
 * @param pressScale 按壓縮放倍率。頭像預設 0.88（縮進來）；
 *   頂欄傳 `1 / 0.88`，按住就回到原本的 48dp。
 * @param maxGrow 每邊最多長出多少；Mochi 用它把 [pressScale] 鉗在 `1 + 2 × maxGrow / 鈕寬`。
 */
@Composable
fun Avatar(
    avatarPath: String,
    size: Dp,
    contentDescription: String?,
    onClick: () -> Unit,
    touchSize: Dp = Space.s600,
    pressScale: Float = PRESSED_SCALE,
    maxGrow: Dp = 2.dp
) {
    val bitmap = rememberAvatarBitmap(avatarPath)
    // 熱區下限只作用在按鈕容器；圓形本身照呼叫端給的 size 畫。
    val buttonSize = size.coerceAtLeast(touchSize)
    MochiIconButton(
        onClick = onClick,
        // 觸控區至少 48dp：頭像在側欄只有 40dp，熱區仍要夠大（頂欄例外，
        // 那裡的頭像要跟展開鈕一起縮小，兩顆才對稱）。
        // 無障礙說明掛在按鈕上，圓形本身不重複報讀（讀屏只念一次）。
        modifier = Modifier
            .size(buttonSize)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                }
            ),
        colors = MochiButtonDefaults.barColors(),
        size = buttonSize,
        behavior = MochiButtonDefaults.behavior(
            pressScale = pressScale,
            // 圓形按鈕按下放大時不該長出邊角，限制每邊最多 maxGrow（預設 2dp）。
            maxGrow = maxGrow,
        ),
    ) {
        MochiAvatar(size = size) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                MochiIonicon(
                    name = AppIcons.Person,
                    contentDescription = null,
                    modifier = Modifier.size(size / 2),
                    tint = MochiTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

/** 個人名片頁：上傳頭像、自訂暱稱與個人資訊（Email、GitHub）。 */
@Composable
fun ProfileScreen(
    profile: ProfileData,
    onProfileChange: ((ProfileData) -> ProfileData) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current

    var nickname by remember { mutableStateOf(profile.nickname) }
    var email by remember { mutableStateOf(profile.email) }
    var github by remember { mutableStateOf(profile.github) }
    var avatarPath by remember { mutableStateOf(profile.avatarPath) }

    fun persist() {
        onProfileChange {
            it.copy(nickname = nickname, email = email, github = github, avatarPath = avatarPath)
        }
    }

    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val dest = java.io.File(context.filesDir, "avatar.jpg")
            val copied = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                    true
                } ?: false
            }.getOrDefault(false)
            if (copied) {
                avatarPath = dest.absolutePath
                persist()
            }
        }
    }

    fun launchPicker() {
        pickImage.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    AppScaffold(title = strings.profileTitle,navigationIcon = {
                    BackNavigationIcon(onBack = onBack, description = strings.back)
                },containerColor = MochiTheme.colorScheme.surface) { innerPadding ->
        ConstrainedContent(
            maxWidth = 560.dp,
            // `imePadding()` 只在鍵盤開著時抬高內容；鍵盤收起時它什麼都不做，
            // 所以還需要 navigationBarsPadding 才能讓最後一個欄位離開系統手勢列。
            // 兩者串接不會疊加：鍵盤開著時 IME inset 已包含導覽列高度，
            // Compose 的 inset 消費機制會把重複的部分扣掉。
            modifier = Modifier.padding(innerPadding).navigationBarsPadding().imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Space.s300),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.s200)
            ) {
            Spacer(modifier = Modifier.height(Space.s200))
            Avatar(
                avatarPath = avatarPath,
                size = Space.s900 * 2f,
                contentDescription = strings.avatar,
                onClick = { launchPicker() }
            )
            MochiButton(onClick = { launchPicker() }, style = MochiButtonStyle.Text) {
                Text(strings.uploadAvatar)
            }
            ProfileField(
                value = nickname,
                label = strings.nickname,
                onValueChange = { value -> nickname = value; persist() }
            )
            ProfileField(
                value = email,
                label = strings.email,
                onValueChange = { value -> email = value; persist() }
            )
            ProfileField(
                value = github,
                label = strings.github,
                // 使用者只填 yuzlyn，欄位下方就即時顯示名片上會長成什麼樣：
                // 「自動補 github.com」這件事必須看得見，不然他會自己再貼一次完整網址。
                supporting = githubHandle(github)
                    ?.let { handle -> strings.githubPreview(handle) }
                    ?: strings.githubHint,
                onValueChange = { value -> github = value; persist() }
            )
            Spacer(modifier = Modifier.height(Space.s300))
            }
        }
    }
}

@Composable
private fun ProfileField(
    value: String,
    label: String,
    supporting: String? = null,
    onValueChange: (String) -> Unit
) {
    // M3 的 OutlinedTextField 用 `label` 當框內浮動標籤、`supportingText` 當欄位下方說明。
    // Mochi 的 MochiTextField 沒有 label 槽位，但有 `placeholder`（未輸入時顯示在框內）
    // 與 `supportingText`（下方說明）。
    //
    // 這裡刻意**不**在欄位上另加一行 Text 當標籤：那會多出一行高度，版面就變了。
    // 改把 label 交給 placeholder——M3 的浮動標籤在「空且未聚焦」時本來就畫在框內同一個位置，
    // 所以靜止狀態的畫面一模一樣；差別只在「已輸入後標籤不再浮到上緣」。
    // supportingText 原樣接上，仍是同一段小字、同一個位置。
    MochiTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = label,
        singleLine = true,
        supportingText = supporting
    )
}
