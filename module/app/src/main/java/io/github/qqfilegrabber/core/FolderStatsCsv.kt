package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 按文件夹统计 CSV（v1.5.0）：
 * 把当前命中按「群 + 所在文件夹」归组汇总（根目录显示 /），用来快速看出哪个群、哪个文件夹文件最多。
 * 排序：命中文件数从多到少；同数量按群号升序、文件夹路径升序。带 UTF-8 BOM。
 */
object FolderStatsCsv {
    const val HEADER = "群号,群名,所在文件夹,命中文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"
    const val ROOT_FOLDER = "/"

    data class Row(
        val groupCode: Long,
        val groupName: String,
        val folder: String,
        val count: Int,
        val totalBytes: Long,
        val avgBytes: Long,
        val minBytes: Long,
        val maxBytes: Long,
        val percent: String,
    )

    private data class Key(val groupCode: Long, val groupName: String, val folder: String)

    private class Acc(
        var count: Int = 0,
        var total: Long = 0L,
        var min: Long = Long.MAX_VALUE,
        var max: Long = Long.MIN_VALUE,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Key, Acc>()
        for (m in matches) {
            val folder = m.folderPath.ifBlank { ROOT_FOLDER }
            val key = Key(m.groupCode, m.groupName.trim(), folder)
            val a = map.getOrPut(key) { Acc() }
            val sz = m.size.coerceAtLeast(0L)
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        return map.entries.map { (key, a) ->
            Row(
                groupCode = key.groupCode,
                groupName = key.groupName,
                folder = key.folder,
                count = a.count,
                totalBytes = a.total,
                avgBytes = a.total / a.count,
                minBytes = if (a.min == Long.MAX_VALUE) 0L else a.min,
                maxBytes = if (a.max == Long.MIN_VALUE) 0L else a.max,
                percent = String.format(Locale.US, "%.1f%%", a.count * 100.0 / totalCount),
            )
        }.sortedWith(
            compareByDescending<Row> { it.count }
                .thenBy { it.groupCode }
                .thenBy { it.folder }
                .thenBy { it.groupName },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(r.groupCode).append(',')
            sb.append(ManifestCsv.escape(r.groupName)).append(',')
            sb.append(ManifestCsv.escape(r.folder)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.avgBytes).append(',')
            sb.append(r.minBytes).append(',')
            sb.append(r.maxBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
