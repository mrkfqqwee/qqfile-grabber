package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 按文件类型（大类）统计 CSV（v1.6.0）：
 * 把当前命中按 文档/图片/视频/音频/压缩包/安装包/其他 汇总文件数、总大小、平均/最小/最大、文件数占比。
 * 只输出出现过的类型；排序：文件数从多到少，同数量按类型名称升序。带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object CategoryStatsCsv {
    const val HEADER = "文件类型,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"

    data class Row(
        val category: FileCategory,
        val count: Int,
        val totalBytes: Long,
        val avgBytes: Long,
        val minBytes: Long,
        val maxBytes: Long,
        val percent: String,
    )

    private class Acc(
        var count: Int = 0,
        var total: Long = 0L,
        var min: Long = Long.MAX_VALUE,
        var max: Long = Long.MIN_VALUE,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<FileCategory, Acc>()
        for (m in matches) {
            val a = map.getOrPut(m.category) { Acc() }
            val sz = m.size.coerceAtLeast(0L)
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        return map.entries.map { (category, a) ->
            Row(
                category = category,
                count = a.count,
                totalBytes = a.total,
                avgBytes = a.total / a.count,
                minBytes = if (a.min == Long.MAX_VALUE) 0L else a.min,
                maxBytes = if (a.max == Long.MIN_VALUE) 0L else a.max,
                percent = String.format(Locale.US, "%.1f%%", a.count * 100.0 / totalCount),
            )
        }.sortedWith(
            compareByDescending<Row> { it.count }.thenBy { it.category.label },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.category.label)).append(',')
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
