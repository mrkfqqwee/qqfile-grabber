package io.github.qqfilegrabber.core

/**
 * 星标常用群（v1.1.0）：把常抓的群标记成「常用群」，群列表里排在最前面并带 ★。
 * 存 App 自己的 SharedPreferences（[PREFS_KEY]），格式：一行一个群号（最近星标的在最前），最多 [MAX_COUNT] 个。
 */
object FavoriteGroups {
    const val PREFS_KEY = "fav_groups"
    const val MAX_COUNT = 100

    /** 解析存储串：按行/逗号切分，只留正整数，去重（保留先出现的），限个数。 */
    fun parse(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<Long>()
        for (part in raw.split('\n', '\r', ',', ' ')) {
            val code = part.trim().toLongOrNull() ?: continue
            if (code <= 0L || out.contains(code)) continue
            out.add(code)
            if (out.size >= MAX_COUNT) break
        }
        return out
    }

    fun serialize(items: List<Long>): String = items.joinToString("\n")

    fun contains(items: List<Long>, code: Long): Boolean = items.contains(code)

    /** 切换星标：没星标 → 加到最前（超出上限挤掉最旧的）；已星标 → 取消。 */
    fun toggle(items: List<Long>, code: Long): List<Long> {
        if (code <= 0L) return items
        if (items.contains(code)) return items.filter { it != code }
        return (listOf(code) + items).take(MAX_COUNT)
    }

    /** 排序：星标的排最前面（两组内部都保持原来的先后顺序），不改原列表。 */
    fun <T> order(items: List<T>, favorites: Collection<Long>, codeOf: (T) -> Long): List<T> {
        if (favorites.isEmpty()) return items
        val favSet = favorites.toSet()
        val fav = ArrayList<T>()
        val rest = ArrayList<T>()
        for (it in items) {
            if (codeOf(it) in favSet) fav.add(it) else rest.add(it)
        }
        return fav + rest
    }
}
