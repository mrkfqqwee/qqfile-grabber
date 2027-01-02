package io.github.qqfilegrabber.core

import java.util.Locale
import java.util.TreeMap

/**
 * 按上传时段统计 CSV（v1.7.1）：
 * 按北京时间小时分桶（0~23 点整点桶），上传时间缺失归「未知时间」。
 * 只输出有文件的桶：已知小时按 0→23 升序排列，「未知时间」排最后；
 * 列含文件数、总大小、平均/最小/最大、文件数占比；带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object HourStatsCsv {
    const val HEADER = "上传时段,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"
    const val UNKNOWN = "未知时间"

    data class Row(
        val hourLabel: String,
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
        // key: 0..23 = 北京时间整点，24 = 未知时间（排最后）
        val map = TreeMap<Int, Acc>()
        for (m in matches) {
            val key = if (m.uploadTimeSec <= 0L) 24 else ScanConfig.beijingHour(m.uploadTimeSec).coerceIn(0, 23)
            val a = map.getOrPut(key) { Acc() }
            val sz = m.size.coerceAtLeast(0L)
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        val out = ArrayList<Row>(map.size)
        for ((key, a) in map) {
            out.add(
                Row(
                    hourLabel = if (key == 24) UNKNOWN else "${key}时",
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
            sb.append(ManifestCsv.escape(r.hourLabel)).append(',')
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
