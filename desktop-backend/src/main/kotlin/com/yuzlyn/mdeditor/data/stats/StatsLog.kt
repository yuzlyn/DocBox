package com.yuzlyn.mdeditor.data.stats

import java.time.LocalDate
import java.util.Base64

/**
 * 阅读／编辑纪录的**纯资料层**。
 *
 * 这里只有字符串与数字，不碰 Android：整份统计能不能算对，靠 JVM 单测守着， 不必上真机翻页才能验。
 *
 * 储存形式是“一天一格”的追加式文字档（见 [StatRow.encode]）：同一本书同一天 只会有一行，重复纪录就累加。之所有不用 JSON：
 * - 追加不必整档重写，写到一半被杀也不会坏掉（最多掉最后一行）；
 * - 旧版读不懂新字段时可以整行跳过，不会把整份统计弄成空白。
 */

/** 统计纪录的三种事件。 */
enum class StatKind(val id: String) {
    /** 阅读电子书；`value` 是秒数。 */
    READ("r"),

    /** 打开一份文件（笔记）；`value` 是次数。 */
    OPEN("o"),

    /** 编辑一份文件；`value` 是存档次数。 */
    EDIT("e");

    companion object {
        fun fromId(id: String): StatKind? = entries.firstOrNull { it.id == id }
    }
}

/**
 * 一行纪录：某一天、某一本书或某一份文件、某一种事件。
 *
 * [key] 是书的 Uri 或笔记的 id（同一个对象跨天要不变，排行榜才合得起来）； [name] 是显示用的名字，**取最新一次**——书名或标题改过之后，排行榜要跟着改。
 */
data class StatRow(
    val day: String,
    val kind: StatKind,
    val key: String,
    val name: String,
    val value: Long,
) {
    /** 合并用的键：同一天、同一种事件、同一个对象就是要叠在一起。 */
    val slot: Slot
        get() = Slot(day, kind, key)

    data class Slot(val day: String, val kind: StatKind, val key: String)

    /**
     * 一行文字：`日期 \t 种类 \t 数值 \t key \t 名字`。
     *
     * key 与名字走 base64url：书名里有 tab、换行、逗号都很正常， 直接塞进分隔格式迟早会把一整行拆错。
     */
    fun encode(): String = buildString {
        append(day).append('\t')
        append(kind.id).append('\t')
        append(value).append('\t')
        append(encodeText(key)).append('\t')
        append(encodeText(name))
    }

    companion object {
        fun decode(line: String): StatRow? {
            if (line.isBlank()) return null
            val parts = line.split('\t')
            if (parts.size < 5) return null
            val kind = StatKind.fromId(parts[1]) ?: return null
            val value = parts[2].toLongOrNull() ?: return null
            // 0 或负数没有意义（旧版可能写过 0 秒的阅读），直接丢掉。
            if (value <= 0) return null
            if (!StatsDates.isDay(parts[0])) return null
            return StatRow(
                day = parts[0],
                kind = kind,
                key = decodeText(parts[3]),
                name = decodeText(parts[4]),
                value = value,
            )
        }
    }
}

private fun encodeText(text: String): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray(Charsets.UTF_8))

private fun decodeText(text: String): String =
    runCatching {
            if (text.isEmpty()) {
                ""
            } else {
                String(Base64.getUrlDecoder().decode(text), Charsets.UTF_8)
            }
        }
        .getOrDefault("")

/** 一段期间的总量。 */
data class StatsTotals(
    val readSeconds: Long = 0,
    /** 期间内读过的书（不重复）。 */
    val booksRead: Int = 0,
    /** 打开过的文件的次数。 */
    val docsOpened: Int = 0,
    /** 编辑过的文件份数（不重复）。 */
    val docsEdited: Int = 0,
    /** 存档次数。 */
    val editCount: Int = 0,
) {
    val isEmpty: Boolean
        get() = readSeconds == 0L && docsOpened == 0 && editCount == 0
}

/** 排行榜的一列：一本书或一份文件。 */
data class StatsItem(
    val key: String,
    val name: String,
    /** 书是阅读秒数；文件是编辑次数。 */
    val value: Long,
    val firstDay: String,
    val lastDay: String,
    val opens: Int = 0,
)

/** 某一天的活跃度（热力图一格）。 */
data class StatsDay(val day: String, val score: Long, val readSeconds: Long)

/**
 * 统计快照：一份不可变的聚合结果。
 *
 * 不可变是刻意的——统计页直接吃它，换一份就是换一份，不会出现“列表读到一半 资料被改掉”这种只有真机偶尔才重现的问题。
 */
data class StatsSnapshot(val rows: Map<StatRow.Slot, StatRow> = emptyMap()) {
    companion object {
        /** 直接消費檔案的行序列，壞行不影響後續紀錄。 */
        internal fun fromLines(lines: Sequence<String>): StatsSnapshot =
            fromRows(lines.mapNotNull(StatRow::decode))

        internal fun fromRows(rows: Sequence<StatRow>): StatsSnapshot =
            StatsSnapshot().accumulate(rows)
    }

    fun with(row: StatRow): StatsSnapshot = accumulate(sequenceOf(row))

    fun merge(other: StatsSnapshot): StatsSnapshot =
        if (other.isEmpty) this else accumulate(other.rows.values.asSequence())

    private fun accumulate(incoming: Sequence<StatRow>): StatsSnapshot {
        val merged =
            buildMap<StatRow.Slot, StatRow>(rows.size) {
                putAll(rows)
                for (row in incoming) {
                    val slot = row.slot
                    val old = get(slot)
                    put(
                        slot,
                        row.copy(
                            value = (old?.value ?: 0L) + row.value,
                            name = row.name.ifBlank { old?.name.orEmpty() },
                        ),
                    )
                }
            }
        return StatsSnapshot(merged)
    }

    val isEmpty: Boolean
        get() = rows.isEmpty()

    /** 期间内（含头尾）的所有纪录。日期是 ISO 格式，字符串比较就等于时间比较。 */
    fun between(from: String, to: String): List<StatRow> =
        rows.values.filter { it.day >= from && it.day <= to }

    fun totals(from: String, to: String): StatsTotals {
        var readSeconds = 0L
        var opens = 0
        var edits = 0
        val books = mutableSetOf<String>()
        val documents = mutableSetOf<String>()
        for (row in rows.values) {
            if (row.day !in from..to) continue
            when (row.kind) {
                StatKind.READ -> {
                    readSeconds += row.value
                    books += row.key
                }
                StatKind.OPEN -> opens += row.value.toInt()
                StatKind.EDIT -> {
                    edits += row.value.toInt()
                    documents += row.key
                }
            }
        }
        return StatsTotals(readSeconds, books.size, opens, documents.size, edits)
    }

    /** 排行榜：[kind] 是 READ 就是书，EDIT 就是文件。 */
    fun ranking(from: String, to: String, kind: StatKind, limit: Int = 20): List<StatsItem> =
        rows.values
            .asSequence()
            .filter { it.kind == kind && it.day in from..to }
            .groupBy { it.key }
            .map { (key, list) ->
                StatsItem(
                    key = key,
                    // 名字取最后一天那一笔：改过标题要显示新的。
                    name = list.maxByOrNull { it.day }?.name.orEmpty().ifBlank { key },
                    value = list.sumOf { it.value },
                    firstDay = list.minOf { it.day },
                    lastDay = list.maxOf { it.day },
                    opens = list.sumOf { it.value.toInt() },
                )
            }
            .sortedWith(compareByDescending<StatsItem> { it.value }.thenByDescending { it.lastDay })
            .take(limit)

    /**
     * 热力图用的每日活跃度：把“读多久”与“打了几次字”折算成一条可比的量。
     *
     * 一分钟阅读 = 一次存档：两者都算“有在动”。纯看时长的话，只写笔记的那天 会被算成空白；纯看次数的话，静静读两小时反而输给随手改五个字。
     */
    fun activity(from: String, to: String): Map<String, StatsDay> {
        val map = mutableMapOf<String, StatsDay>()
        for (row in rows.values) {
            if (row.day !in from..to) continue
            val score =
                when (row.kind) {
                    StatKind.READ -> row.value / 60
                    else -> row.value
                }
            val old = map[row.day]
            map[row.day] =
                StatsDay(
                    day = row.day,
                    score = (old?.score ?: 0) + score,
                    readSeconds =
                        (old?.readSeconds ?: 0) + if (row.kind == StatKind.READ) row.value else 0,
                )
        }
        return map
    }
}

/** 日期工具：全部走 ISO 字符串，跨时区问题留给 [today]。 */
object StatsDates {

    fun today(): String = LocalDate.now().toString()

    fun daysAgo(days: Long): String = LocalDate.now().minusDays(days).toString()

    fun isDay(text: String): Boolean = runCatching { LocalDate.parse(text) }.isSuccess

    fun plusDays(day: String, days: Long): String =
        runCatching { LocalDate.parse(day).plusDays(days).toString() }.getOrDefault(day)

    /** 星期几，0 = 周一。热力图的列就是它。 */
    fun weekday(day: String): Int =
        runCatching { LocalDate.parse(day).dayOfWeek.value - 1 }.getOrDefault(0)

    /** 从 [day] 往回推到那一周的周一。 */
    fun startOfWeek(day: String): String = plusDays(day, -weekday(day).toLong())

    /** 两个日期之间的天数（含头不含尾）；用来配版面。 */
    fun daysBetween(from: String, to: String): Int =
        runCatching {
                java.time.temporal.ChronoUnit.DAYS.between(
                        LocalDate.parse(from),
                        LocalDate.parse(to),
                    )
                    .toInt()
            }
            .getOrDefault(0)

    /** `2026-11-15` → `11/15`。 */
    fun shortLabel(day: String): String =
        runCatching {
                val date = LocalDate.parse(day)
                "%02d/%02d".format(date.monthValue, date.dayOfMonth)
            }
            .getOrDefault(day)

    /**
     * `2026-11-15` → `11月`（中文）／`Nov`（英文）／`nov.`（法文）。
     *
     * 用 [java.time.format.DateTimeFormatter] 的 `MMM` 而不是自己拼“${month}月”： 这个字符串会直接印在热力图上，语言一换就得跟着换。
     */
    fun monthLabel(day: String, locale: java.util.Locale = java.util.Locale.getDefault()): String =
        runCatching {
                val date = LocalDate.parse(day)
                java.time.format.DateTimeFormatter.ofPattern("MMM", locale).format(date)
            }
            .getOrDefault(day)
}
