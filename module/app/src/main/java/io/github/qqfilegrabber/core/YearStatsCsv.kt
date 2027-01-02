package io.github.qqfilegrabber.core

import java.util.Locale
import java.util.TreeMap

/**
 * 按上传年份统计 CSV（v1.7.1）：
 * 按北京时间年份分桶，上传时间缺失归「未知时间」。
 * 只输出有文件的桶：已知年份从新到旧（降序），「未知时间」排最后；
 * 列含文件数、总大小、平均/最小/最大、文件数占比；带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object YearStatsCsv {
    const val HEADER = "上传年份,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"
    const val UNKNOWN = "未知时间"

    data class Row(
        val yearLabel: String,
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

    private const val UNKNOWN_KEY = -1

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        // 先按 key 升序收集，输出时年份倒序、未知放最后
        val map = TreeMap<Int, Acc>()
        for (m in matches) {
            val year = if (m.uploadTimeSec <= 0L) 0 else ScanConfig.beijingYear(m.uploadTimeSec)
            val key = if (year <= 0) UNKNOWN_KEY else year
            val a = map.getOrPut(key) { Acc() }
            val sz = m.size.coerceAtLeast(0L)
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        val orderedKeys = map.keys.filter { it != UNKNOWN_KEY }.sortedDescending() +
            (if (map.containsKey(UNKNOWN_KEY)) listOf(UNKNOWN_KEY) else emptyList())
        val out = ArrayList<Row>(orderedKeys.size)
        for (key in orderedKeys) {
            val a = map[key] ?: continue
            out.add(
                Row(
                    yearLabel = if (key == UNKNOWN_KEY) UNKNOWN else key.toString(),
                    count = a.count,
                    totalBytes = a.total,
                    avgBytes = if (a.count > 0) a.total / a.count else 0L,
                    minBytes = if (a.min == Long.MAX_VALUE) 0L else a.min,
                    maxBytes = if (a.max == Long.MIN_VALUE) 0L else a.max,
                    percent = String.format(Locale.US, "%.1f%%", a.count * 100.0 / totalCount),
                ),
            )
        }
        return out
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.yearLabel)).append(',')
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
