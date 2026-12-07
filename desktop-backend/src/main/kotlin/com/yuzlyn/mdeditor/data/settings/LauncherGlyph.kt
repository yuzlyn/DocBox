package com.yuzlyn.mdeditor.data.settings

/**
 * 桌面图标字形。
 *
 * 手机版每个字形都对应一份 drawable 资源；桌面端的图标由前端负责，
 * 后端只需要保存“用户选了哪一个”，因此这里只留下 id 与别名。
 * id 与手机版保持一致，设定档可以互通。
 */
enum class LauncherGlyph(val id: String, val aliasTag: String) {
    XIA("xia", "Xia"),
    WEIBO("weibo", "Weibo"),
    ZENGZHONG("zengzhong", "Zengzhong"),
    LUSITU("lusitu", "Lusitu"),
    SHUOWENGU("shuowengu", "Shuowengu"),
    SHUOWENZHU("shuowenzhu", "Shuowenzhu");

    companion object {
        fun fromId(id: String?): LauncherGlyph =
            entries.firstOrNull { it.id == id } ?: XIA
    }
}
