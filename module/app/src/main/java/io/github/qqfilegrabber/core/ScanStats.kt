package io.github.qqfilegrabber.core

import java.util.Locale

/** 扫描命中结果的补充统计（v1.2.0）：纯字符串逻辑，不碰 Android。 */
object ScanStats {
    /** 没有扩展名（如 README、Makefile）统一记成这个标签。 */
    const val NO_EXT_LABEL = "无后缀"

    /** 没填上传者的文件统一记成这个标签（v1.3.0）。 */
    const val UNKNOWN_UPLOADER_LABEL = "未知上传者"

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

    /**
     * 命中文件的上传者 Top（v1.3.0）：按上传者分组计数，次数降序、次数相同按名字升序，取前 [limit] 个。
     * 上传者为空（或只有空白）统一记作「未知上传者」；名字忽略首尾空白，保留原大小写归并。
     */
    fun topUploaders(matches: List<MatchEntry>, limit: Int = 8): List<Pair<String, Int>> {
        if (matches.isEmpty() || limit <= 0) return emptyList()
        val counts = HashMap<String, Int>()
        for (m in matches) {
            val u = m.uploader.trim().ifEmpty { UNKNOWN_UPLOADER_LABEL }
            counts[u] = (counts[u] ?: 0) + 1
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit)
            .map { it.key to it.value }
    }

    /**
     * 预览只看未下载（v1.3.2）：按 [isDone] 过滤掉本地已经有的命中，保持原顺序。
     */
    fun onlyUndone(matches: List<MatchEntry>, isDone: (MatchEntry) -> Boolean): List<MatchEntry> =
        matches.filter { !isDone(it) }
}
