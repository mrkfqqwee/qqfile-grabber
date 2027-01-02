package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 命中预览排序（v1.5.0；v1.6.0 新增自然顺序）：
 * 只改「命中文件预览」列表的展示顺序，不改扫描结果和下载顺序。
 * 空 / 不认识的 key 一律按默认（扫描原顺序）。
 */
object PreviewSort {
    const val DEFAULT = "default"
    const val SIZE_DESC = "size_desc"
    const val SIZE_ASC = "size_asc"
    const val TIME_DESC = "time_desc"
    const val NAME_ASC = "name_asc"
    const val NATURAL_ASC = "natural_asc"

    data class Option(val key: String, val label: String)

    val OPTIONS: List<Option> = listOf(
        Option(DEFAULT, "默认顺序"),
        Option(SIZE_DESC, "大到小"),
        Option(SIZE_ASC, "小到大"),
        Option(TIME_DESC, "新到旧"),
        Option(NAME_ASC, "按名字"),
        Option(NATURAL_ASC, "自然顺序"),
    )

    fun fromKey(raw: String?): Option {
        val k = raw?.trim()?.lowercase(Locale.ROOT) ?: ""
        return OPTIONS.firstOrNull { it.key == k } ?: OPTIONS[0]
    }

    fun keyOf(raw: String?): String = fromKey(raw).key

    fun sort(matches: List<MatchEntry>, key: String?): List<MatchEntry> {
        return when (fromKey(key).key) {
            SIZE_DESC -> matches.sortedWith(
                compareByDescending<MatchEntry> { it.size }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
            SIZE_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.size }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
            TIME_DESC -> matches.sortedWith(
                compareByDescending<MatchEntry> { it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
            NAME_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.6.0：自然顺序（第2课排在 第10课 前；数字段按数值比较，忽略大小写；同名按大小）
            NATURAL_ASC -> matches.sortedWith(Comparator { a, b ->
                val c = JobPlanner.naturalCompare(a.name, b.name)
                if (c != 0) c else a.size.compareTo(b.size)
            })
            else -> matches
        }
    }
}
