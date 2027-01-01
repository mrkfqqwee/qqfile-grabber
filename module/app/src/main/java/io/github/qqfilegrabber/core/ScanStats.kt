package io.github.qqfilegrabber.core

import java.util.Locale

/** 扫描命中结果的补充统计（v1.2.0）：纯字符串逻辑，不碰 Android。 */
object ScanStats {
    /** 没有扩展名（如 README、Makefile）统一记成这个标签。 */
    const val NO_EXT_LABEL = "无后缀"

    /**
     * 命中文件的扩展名 Top：按出现次数降序、次数相同按扩展名升序，取前 [limit] 个。
     * 扩展名取文件名的最后一段后缀（小写）；没有后缀的记作「无后缀」。
     */
    fun topExtensions(matches: List<MatchEntry>, limit: Int = 8): List<Pair<String, Int>> {
        if (matches.isEmpty() || limit <= 0) return emptyList()
        val counts = HashMap<String, Int>()
        for (m in matches) {
            val ext = FileClassifier.extensionOf(m.name).lowercase(Locale.ROOT).ifEmpty { NO_EXT_LABEL }
            counts[ext] = (counts[ext] ?: 0) + 1
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { it.key to it.value }
    }
}
