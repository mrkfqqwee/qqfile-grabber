package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/** 重复文件统计结果（v1.4.6）：[groups] 重复组数（组内 ≥2 条），[files] 这些重复组里的文件总数。 */
data class DuplicateStats(val groups: Int = 0, val files: Int = 0)

/** 已下载 / 未下载数量统计（v1.4.6）。 */
data class DoneCounts(val done: Int = 0, val undone: Int = 0)

/** 扫描命中结果的补充统计（v1.2.0）：纯字符串逻辑，不碰 Android。 */
object ScanStats {
    /** 没有扩展名（如 README、Makefile）统一记成这个标签。 */
    const val NO_EXT_LABEL = "无后缀"

    /** 没填上传者的文件统一记成这个标签（v1.3.0）。 */
    const val UNKNOWN_UPLOADER_LABEL = "未知上传者"

    /**
     * 命中文件的扩展名 Top：按出现次数降序、次数相同按扩展名升序，取前 [limit] 个。
     * 扩展名取文件名的最后一段后缀（小写）；没有后缀的记作「无后缀」。
     * v1.7.9：新增 [nfkc] 参数，和上次扫描的「全半角归一化」开关保持一致——开启时先 NFKC 再取扩展名，
     * 避免「报告．ＰＤＦ」在扫描分类/扩展名统计 CSV 里算 pdf，扫描汇总的扩展名 Top 却算成「无后缀」。
     */
    fun topExtensions(matches: List<MatchEntry>, limit: Int = 8, nfkc: Boolean = false): List<Pair<String, Int>> {
        if (matches.isEmpty() || limit <= 0) return emptyList()
        val counts = HashMap<String, Int>()
        for (m in matches) {
            val name = if (nfkc) Normalizer.normalize(m.name, Normalizer.Form.NFKC) else m.name
            // v1.7.28 修复：按真实扩展名（无后缀为空串）分组，真实扩展名「无后缀」不再和无后缀文件合并
            val rawExt = FileClassifier.extensionOf(name).lowercase(Locale.ROOT)
            counts[rawExt] = (counts[rawExt] ?: 0) + 1
        }
        return counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { it.key.ifEmpty { NO_EXT_LABEL } }
                    .thenBy { it.key.isEmpty() },
            )
            .take(limit)
            .map { (it.key.ifEmpty { NO_EXT_LABEL }) to it.value }
    }

    /**
     * 命中文件的上传者 Top（v1.3.0）：按上传者分组计数，次数降序、次数相同按名字升序，取前 [limit] 个。
     * 上传者为空（或只有空白）统一记作「未知上传者」；名字忽略首尾空白，保留原大小写归并。
     */
    fun topUploaders(matches: List<MatchEntry>, limit: Int = 8): List<Pair<String, Int>> {
        if (matches.isEmpty() || limit <= 0) return emptyList()
        val counts = HashMap<String, Int>()
        for (m in matches) {
            // v1.7.28 修复：按真实上传者（空白为空串）分组，真实名字「未知上传者」不再和空上传者合并
            val raw = m.uploader.trim()
            counts[raw] = (counts[raw] ?: 0) + 1
        }
        return counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { it.key.ifEmpty { UNKNOWN_UPLOADER_LABEL } }
                    .thenBy { it.key.isEmpty() },
            )
            .take(limit)
            .map { (it.key.ifEmpty { UNKNOWN_UPLOADER_LABEL }) to it.value }
    }

    /**
     * 预览只看未下载（v1.3.2）：按 [isDone] 过滤掉本地已经有的命中，保持原顺序。
     */
    fun onlyUndone(matches: List<MatchEntry>, isDone: (MatchEntry) -> Boolean): List<MatchEntry> =
        matches.filter { !isDone(it) }

    /**
     * 预览只看已下载（v1.7.0）：只保留本地已经有的命中，保持原顺序；和 onlyUndone 同一套 [isDone] 口径。
     */
    fun onlyDownloaded(matches: List<MatchEntry>, isDone: (MatchEntry) -> Boolean): List<MatchEntry> =
        matches.filter { isDone(it) }

    /**
     * 重复文件统计（v1.4.6）：和「只抓重复文件」同一套归组口径——
     * [byMd5] = false 按文件名（去首尾空白、忽略大小写）；= true 按 MD5（空 MD5 不参与）。
     * 只统计出现 ≥2 次的组；空列表/没有重复返回 (0, 0)。
     */
    fun duplicateStats(matches: List<MatchEntry>, byMd5: Boolean = false): DuplicateStats {
        if (matches.isEmpty()) return DuplicateStats()
        val counts = HashMap<String, Int>()
        for (m in matches) {
            val key = (if (byMd5) m.md5 else m.name).trim().lowercase(Locale.ROOT)
            if (key.isEmpty()) continue
            counts[key] = (counts[key] ?: 0) + 1
        }
        var groups = 0
        var files = 0
        for (c in counts.values) {
            if (c >= 2) {
                groups++
                files += c
            }
        }
        return DuplicateStats(groups, files)
    }

    /**
     * 已下载 / 未下载数量统计（v1.4.6）：对每条命中调一次 [isDone]，保持和预览「已下载」标记同一口径。
     * undone = 总数 - done，空列表返回 (0, 0)。
     */
    fun doneCounts(matches: List<MatchEntry>, isDone: (MatchEntry) -> Boolean): DoneCounts {
        var done = 0
        for (m in matches) if (isDone(m)) done++
        return DoneCounts(done, matches.size - done)
    }

    /**
     * 最大文件 Top（v1.4.9）：按文件大小从大到小，大小相同按文件名升序，取前 [limit] 个。
     * 纯函数，不改原列表；空列表或 limit <= 0 返回空。
     */
    fun topLargest(matches: List<MatchEntry>, limit: Int = 5): List<MatchEntry> {
        if (matches.isEmpty() || limit <= 0) return emptyList()
        return matches.sortedWith(
            compareByDescending<MatchEntry> { it.size.coerceAtLeast(0L) }.thenBy { it.name },
        ).take(limit)
    }

    /** 命中文件数最多的文件夹（v1.5.0；按 群号 + 所在文件夹 归组）。 */
    data class FolderCount(
        val groupCode: Long,
        val groupName: String,
        val folder: String,
        val count: Int,
    )

    /** 热门文件（v1.6.0）：按群文件条目里的下载次数排序。 */
    data class DownloadCount(
        val name: String,
        val groupCode: Long,
        val groupName: String,
        val downloadTimes: Int,
    )

    /**
     * 下载次数 Top（v1.6.0）：只看 downloadTimes > 0 的命中文件，按下载次数从多到少；
     * 同次数按文件名升序、群号升序、群名升序；群名去首尾空白。空列表或 limit <= 0 返回空；纯函数不改原列表。
     */
    fun topDownloads(matches: List<MatchEntry>, limit: Int = 5): List<DownloadCount> {
        if (matches.isEmpty() || limit <= 0) return emptyList()
        return matches.asSequence()
            .filter { it.downloadTimes > 0 }
            .map {
                DownloadCount(
                    name = it.name,
                    groupCode = it.groupCode,
                    groupName = it.groupName.trim(),
                    downloadTimes = it.downloadTimes,
                )
            }
            .sortedWith(
                compareByDescending<DownloadCount> { it.downloadTimes }
                    .thenBy { it.name }
                    .thenBy { it.groupCode }
                    .thenBy { it.groupName },
            )
            .take(limit)
            .toList()
    }

    /**
     * 文件夹 Top（v1.5.0）：按 群号 + 所在文件夹 归组计数，数量从多到少；同数量按群号升序、文件夹升序。
     * 根目录（folderPath 为空）归一成 "/"；空列表或 limit <= 0 返回空；纯函数不改原列表。
     */
    fun topFolders(matches: List<MatchEntry>, limit: Int = 5): List<FolderCount> {
        if (matches.isEmpty() || limit <= 0) return emptyList()
        val counts = HashMap<Pair<Long, String>, Int>()
        val names = HashMap<Pair<Long, String>, String>()
        for (m in matches) {
            val key = m.groupCode to m.folderPath.ifBlank { "/" }
            counts[key] = (counts[key] ?: 0) + 1
            if (m.groupName.isNotBlank() && names[key].isNullOrBlank()) names[key] = m.groupName.trim()
        }
        return counts.entries.map { (key, n) ->
            FolderCount(
                groupCode = key.first,
                groupName = names[key] ?: "",
                folder = key.second,
                count = n,
            )
        }.sortedWith(
            compareByDescending<FolderCount> { it.count }
                .thenBy { it.groupCode }
                .thenBy { it.folder },
        ).take(limit)
    }
}
