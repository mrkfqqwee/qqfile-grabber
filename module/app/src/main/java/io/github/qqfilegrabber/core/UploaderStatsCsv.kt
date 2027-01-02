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
            // v1.7.28 修复：按真实上传者（空白为空串）分组，真实名字「未知上传者」不再和空上传者合并
            val raw = m.uploader.trim()
            val a = map.getOrPut(raw) { Acc() }
            val sz = m.size.coerceAtLeast(0L)
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        return map.entries.map { (raw, a) ->
            Row(
                uploader = raw.ifEmpty { ScanStats.UNKNOWN_UPLOADER_LABEL },
                count = a.count,
                totalBytes = a.total,
                avgBytes = a.total / a.count,
                minBytes = if (a.min == Long.MAX_VALUE) 0L else a.min,
                maxBytes = if (a.max == Long.MIN_VALUE) 0L else a.max,
                percent = String.format(Locale.US, "%.1f%%", a.count * 100.0 / totalCount),
            ) to raw
        }.sortedWith(
            compareByDescending<Pair<Row, String>> { it.first.count }
                .thenBy { it.first.uploader }
                .thenBy { it.second },
        ).map { it.first }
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
