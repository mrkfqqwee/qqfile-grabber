package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 上传者统计 CSV（v1.4.9）：
 * 把当前命中列表按上传者汇总成一张表（文件数、总大小、平均/最小/最大、文件数占比），
 * 排序：文件数从多到少，同数量按上传者名字升序；空上传者归到 [ScanStats.UNKNOWN_UPLOADER_LABEL]。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object UploaderStatsCsv {
    const val HEADER = "上传者,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"

    data class Row(
        val uploader: String,
        val count: Int,
        val totalBytes: Long,
        val avgBytes: Long,
        val minBytes: Long,
        val maxBytes: Long,
        val percent: String,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        class Acc(var count: Int = 0, var total: Long = 0L, var min: Long = Long.MAX_VALUE, var max: Long = Long.MIN_VALUE)
        val map = HashMap<String, Acc>()
        for (m in matches) {
            val name = m.uploader.trim().ifEmpty { ScanStats.UNKNOWN_UPLOADER_LABEL }
            val a = map.getOrPut(name) { Acc() }
            val sz = m.size.coerceAtLeast(0L)
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        return map.entries.map { (uploader, a) ->
            Row(
                uploader = uploader,
                count = a.count,
                totalBytes = a.total,
                avgBytes = a.total / a.count,
                minBytes = if (a.min == Long.MAX_VALUE) 0L else a.min,
                maxBytes = if (a.max == Long.MIN_VALUE) 0L else a.max,
                percent = String.format(Locale.US, "%.1f%%", a.count * 100.0 / totalCount),
            )
        }.sortedWith(compareByDescending<Row> { it.count }.thenBy { it.uploader })
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.uploader)).append(',')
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
