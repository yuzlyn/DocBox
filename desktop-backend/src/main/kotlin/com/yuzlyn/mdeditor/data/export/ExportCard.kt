package com.yuzlyn.mdeditor.data.export

import com.yuzlyn.mdeditor.data.profile.ProfileData

/**
 * 名片贴在正文的哪一侧。
 *
 * 两种场合都真实存在：发到社群时名片压在最后像签名； 但当作“自我介绍”转发时，名片放最前面才有人看。
 */
enum class CardPosition(val id: String) {
    BEFORE("before"),
    AFTER("after");

    companion object {
        fun fromId(id: String?): CardPosition = entries.firstOrNull { it.id == id } ?: AFTER
    }
}

/**
 * 导出时附在正文旁的名片。
 *
 * 只带“已经决定好要印什么”的结果，不再回头看设定： 导出的东西一旦产出就该是用户当下看到的那一份， 把 [ProfileData] 与开关一路传进渲染器，只会让同一张名片在不同格式里长得不一样。
 *
 * [avatarPath] 只有图片格式吃得到——Markdown／纯文字没有“图”这个概念， PDF 也不在这里嵌入（见 [NoteDocumentRenderer] 的说明）。
 */
class ExportCard(val lines: List<String>, val avatarPath: String?, val position: CardPosition) {
    val isEmpty: Boolean
        get() = lines.isEmpty()

    /** 纯文字体态的名片；一行一项，贴在正文前后。 */
    val text: String
        get() = lines.joinToString("\n")
}

/**
 * 由个人资料与各开关组出名片；一项都没勾就回 null（等于不附名片）。
 *
 * GitHub 只存用户名称，这里才补成完整网址（见 [ProfileData.githubUrl]）； 补不出来（只填了 `github.com/`）就当作没填，不印半条坏连结。
 */
fun buildExportCard(
    profile: ProfileData,
    position: CardPosition = CardPosition.AFTER,
    showAvatar: Boolean = true,
    showNickname: Boolean = true,
    showEmail: Boolean = true,
    showGithub: Boolean = true,
): ExportCard? {
    val lines = buildList {
        if (showNickname) profile.nickname.trim().takeIf { it.isNotEmpty() }?.let(::add)
        if (showEmail) profile.email.trim().takeIf { it.isNotEmpty() }?.let(::add)
        if (showGithub) profile.githubUrl?.let(::add)
    }
    if (lines.isEmpty()) return null
    val avatar =
        if (showAvatar) {
            profile.avatarPath.trim().takeIf { it.isNotEmpty() }
        } else {
            null
        }
    return ExportCard(
        lines = lines,
        // 头像跟著名片走：勾了才带，路径不存在时渲染端自己会退回纯文字。
        avatarPath = avatar,
        position = position,
    )
}
