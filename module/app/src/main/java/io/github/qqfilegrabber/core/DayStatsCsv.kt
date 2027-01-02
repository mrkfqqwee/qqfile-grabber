package io.github.qqfilegrabber.core

import java.util.Locale
import java.util.TreeMap

/**
 * 按上传日期统计 CSV（v1.7.12）：
 * 按上传日期（Formats.dateOf → yyyy-MM-dd）分桶，上传时间缺失归「未知时间」。
 * 只输出有文件的桶：已知日期按 yyyy-MM-dd 从早到晚，未知时间排最后；
 * 列含文件数、总大小、平均/最小/最大、文件数占比；带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object DayStatsCsv {
    const val HEADER = "上传日期,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"
    const val UNKNOWN = "未知时间"

    data class Row(
        val day: String,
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
        val known = TreeMap<String, Acc>()
        var unknown: Acc? = null
        for (m in matches) {
            val key = Formats.dateOf(m.uploadTimeSec)
            val a = if (key == UNKNOWN) {
                unknown ?: Acc().also { unknown = it }
            } else {
                known.getOrPut(key) { Acc() }
            }
            val sz = m.size.coerceAtLeast(0L)
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        val out = ArrayList<Row>(known.size + 1)
        fun add(label: String, a: Acc) {
            out.add(
                Row(
                    day = label,
                    count = a.count,
                    totalBytes = a.total,
                    avgBytes = if (a.count > 0) a.total / a.count else 0L,
                    minBytes = if (a.min == Long.MAX_VALUE) 0L else a.min,
                    maxBytes = if (a.max == Long.MIN_VALUE) 0L else a.max,
                    percent = String.format(Locale.US, "%.1f%%", a.count * 100.0 / totalCount),
                ),
            )
        }
        for ((k, a) in known) add(k, a)
        unknown?.let { add(UNKNOWN, it) }
        return out
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.day)).append(',')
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
