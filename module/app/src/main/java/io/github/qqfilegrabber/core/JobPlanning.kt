package io.github.qqfilegrabber.core

import java.util.Locale

/** 下载顺序（v1.0.8；v1.3.0 新增按类型 / 按上传者；v1.3.2 新增按扩展名 / 按文件夹）。 */
enum class SortMode(val key: String, val label: String) {
    DEFAULT("", "默认顺序"),
    SIZE_DESC("size_desc", "大到小"),
    SIZE_ASC("size_asc", "小到大"),
    TIME_DESC("time_desc", "新到旧"),
    TYPE("type", "按类型"),
    UPLOADER("uploader", "按上传者"),
    EXT("ext", "按扩展名"),
    PATH("path", "按文件夹");

    companion object {
        val KEYS: List<String> = values().map { it.key }

        fun fromKey(key: String?): SortMode = values().firstOrNull { it.key == key } ?: DEFAULT

        fun labelOf(key: String?): String = fromKey(key).label
    }
}

/**
 * 下载计划（v1.0.8 新增）：命中列表 → 去重 → 排序 → 体积预算，纯逻辑可单测。
 */
object JobPlanner {

    /** 按选择的方式排序（不改原列表；并列时按文件名）。 */
    fun sort(matches: List<MatchEntry>, mode: String): List<MatchEntry> = when (SortMode.fromKey(mode)) {
        SortMode.SIZE_DESC -> matches.sortedWith(compareByDescending<MatchEntry> { it.size }.thenBy { it.name })
        SortMode.SIZE_ASC -> matches.sortedWith(compareBy<MatchEntry> { it.size }.thenBy { it.name })
        SortMode.TIME_DESC -> matches.sortedWith(compareByDescending<MatchEntry> { it.uploadTimeSec }.thenBy { it.name })
        SortMode.TYPE -> matches.sortedWith(compareBy<MatchEntry> { it.category.ordinal }.thenBy { it.name })
        // 按上传者：名字忽略大小写升序，没上传者的排最后；同一上传者再按文件名
        SortMode.UPLOADER -> matches.sortedWith(
            compareBy<MatchEntry> { it.uploader.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                .thenBy { it.name },
        )
        // v1.3.2 按扩展名：扩展名升序（无后缀排最后），同后缀再按文件名
        SortMode.EXT -> matches.sortedWith(
            compareBy<MatchEntry> { FileClassifier.extensionOf(it.name).ifEmpty { "\uFFFF" } }
                .thenBy { it.name },
        )
        // v1.3.2 按文件夹：所在目录路径忽略大小写升序（根目录 "" 排最前），同目录再按文件名
        SortMode.PATH -> matches.sortedWith(
            compareBy<MatchEntry> { it.folderPath.trim().lowercase(Locale.ROOT) }
                .thenBy { it.name },
        )
        SortMode.DEFAULT -> matches
    }

    /**
     * 重复文件去重：有 MD5 按 MD5（忽略大小写）；没 MD5 按「文件名(忽略大小写)+大小」；
     * 只保留先出现的那一条。
     */
    fun dedupe(matches: List<MatchEntry>): List<MatchEntry> {
        val seen = HashSet<String>()
        val out = ArrayList<MatchEntry>(matches.size)
        for (m in matches) {
            val key = if (m.md5.isNotBlank()) {
                "md5:" + m.md5.trim().lowercase()
            } else {
                "ns:" + m.name.lowercase() + "|" + m.size
            }
            if (seen.add(key)) out.add(m)
        }
        return out
    }

    /**
     * 单次下载体积预算：按顺序累加，装不下的那一个跳过、继续试后面的（maxBytes <= 0 = 不限）。
     * 例：预算 100，顺序 [80, 30, 10] → 取 [80, 10]（30 装不下跳过）。
     *
     * [isAlready] 为 true 的任务（本地已有、下载时会被「跳过已下载」直接跳过）原样保留且**不占预算**
     * （v1.0.9 修复：之前已下载过的文件也被算进预算，会把真正要下的文件挤出预算）。
     */
    fun applyBudget(
        tasks: List<DownloadTask>,
        maxBytes: Long,
        isAlready: (DownloadTask) -> Boolean = { false },
    ): List<DownloadTask> {
        if (maxBytes <= 0L) return tasks
        var sum = 0L
        val out = ArrayList<DownloadTask>()
        for (t in tasks) {
            if (isAlready(t)) {
                out.add(t)
                continue
            }
            val sz = t.match.size.coerceAtLeast(0L)
            if (sum + sz > maxBytes) continue
            out.add(t)
            sum += sz
        }
        return out
    }

    /**
     * 真正需要写盘的字节数（v1.2.1）：下载前空间检查用。
     * [isAlready] 为 true 的任务（本地已有、下载队列会直接跳过）不占新空间，不能算进去；
     * 否则「已经下过大半再重抓一遍」时，会把跳过的部分也算成需要的空间，误报「存储空间不足」。
     */
    fun downloadBytes(tasks: List<DownloadTask>, isAlready: (DownloadTask) -> Boolean = { false }): Long {
        var sum = 0L
        for (t in tasks) {
            if (isAlready(t)) continue
            sum += t.match.size.coerceAtLeast(0L)
        }
        return sum
    }

    /**
     * 重试失败项（v1.1.0）：从上次下载任务里挑出「现在本地还没有」的任务（= 上次没下成功的：失败 / 取消没下完）。
     * [isDone] 为 true 表示文件已经在本地（已完成或被跳过）。保持原任务顺序。
     */
    fun retryPending(tasks: List<DownloadTask>, isDone: (DownloadTask) -> Boolean): List<DownloadTask> =
        tasks.filter { !isDone(it) }

    /**
     * 重试失败项（v1.3.3）：[failedIds] 是上一次下载快照里失败项的 fileId 集合。
     * 这些文件哪怕旧文件还在盘上（开了「强制重新下载」覆盖失败时很常见）也必须重试；
     * 其余任务按 [isDone] 判断是否已经在本地（已完成/跳过）。保持原任务顺序。
     */
    fun retryPending(
        tasks: List<DownloadTask>,
        failedIds: Set<String>,
        isDone: (DownloadTask) -> Boolean,
    ): List<DownloadTask> =
        tasks.filter { it.match.fileId in failedIds || !isDone(it) }
}
