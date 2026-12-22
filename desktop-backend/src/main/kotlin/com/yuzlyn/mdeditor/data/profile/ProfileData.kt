package com.yuzlyn.mdeditor.data.profile

/** 个人名片资料：头像、昵称与联络信息。 */
data class ProfileData(
    val nickname: String = "",
    val email: String = "",
    val github: String = "",
    val avatarPath: String = "",
) {
    /**
     * 用户只会填“用户名称”，名片上要的是完整网址。
     *
     * 三种输入都吃：`yuzlyn`、`@yuzlyn`、`https://github.com/yuzlyn`。
     */
    val githubUrl: String?
        get() = githubHandle(github)?.let { "github.com/$it" }
}

/** 从任意形式的 GitHub 输入取出用户名称；空字符串或只有网域时回 null。 */
internal fun githubHandle(raw: String): String? {
    var value = raw.trim()
    if (value.isEmpty()) return null
    value = value.removePrefix("https://").removePrefix("http://").removePrefix("www.")
    if (value.startsWith("github.com/", ignoreCase = true)) {
        value = value.substring("github.com/".length)
    }
    value = value.trim().removePrefix("@").trim('/').trim()
    return value.takeIf { it.isNotEmpty() }
}
