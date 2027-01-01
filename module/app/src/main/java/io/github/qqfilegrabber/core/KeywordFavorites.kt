package io.github.qqfilegrabber.core

/**
 * 常用关键词（「自定义名称/搜索关键词」的快捷词）的纯逻辑：存取、增删、去重。
 * 存储格式：一行一个关键词（`\n` 分隔），由界面层写进 App 自己的 SharedPreferences。
 */
object KeywordFavorites {
    /** 最多存这么多个常用关键词（超出时挤掉最旧的）。 */
    const val MAX_COUNT = 30

    /** App 侧 SharedPreferences 文件名与 key（与 QQ 侧台账无关）。 */
    const val PREFS_NAME = "qqfilegrab_prefs"
    const val PREFS_KEY = "fav_keywords"

    /** 解析存储串：按行切分、去空白、去空行、去重（忽略大小写，保留先出现的写法）、限个数。 */
    fun parse(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<String>()
        for (line in raw.split('\n', '\r')) {
            val kw = line.trim()
            if (kw.isEmpty()) continue
            if (out.any { it.equals(kw, ignoreCase = true) }) continue
            out.add(kw)
            if (out.size >= MAX_COUNT) break
        }
        return out
    }

    /** 序列化为存储串（一行一个）。 */
    fun serialize(items: List<String>): String = items.joinToString("\n")

    /** 是否已存在（忽略大小写与首尾空白）。 */
    fun contains(items: List<String>, keyword: String): Boolean {
        val kw = keyword.trim()
        if (kw.isEmpty()) return false
        return items.any { it.equals(kw, ignoreCase = true) }
    }

    /** 添加一个常用关键词：去首尾空白；已存在（忽略大小写）则挪到最前面（用新写法）；超出 [MAX_COUNT] 丢最旧的。 */
    fun add(items: List<String>, keyword: String): List<String> {
        val kw = keyword.trim()
        if (kw.isEmpty()) return items
        val rest = items.filter { !it.equals(kw, ignoreCase = true) }
        return (listOf(kw) + rest).take(MAX_COUNT)
    }

    /** 删除一个常用关键词（忽略大小写与首尾空白）。 */
    fun remove(items: List<String>, keyword: String): List<String> {
        val kw = keyword.trim()
        if (kw.isEmpty()) return items
        return items.filter { !it.equals(kw, ignoreCase = true) }
    }
}
