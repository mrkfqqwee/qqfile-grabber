package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 上传月份统计 CSV（v1.4.9）：
 * 把当前命中列表按上传年月（yyyy-MM，按设备本地时区，和 [Formats.monthOf] 一致）汇总成一张表。
 * 排序：已知月份从新到旧，上传时间未知（「未知时间」）排最后；带 UTF-8 BOM。
 */
object MonthStatsCsv {
    const val HEADER = "上传年月,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"
    const val UNKNOWN_MONTH = "未知时间"

    data class Row(
        val month: String,
        val count: Int,
        val totalBytes: Long,
        val avgBytes: Long,
        val minBytes: Long,
        val maxBytes: Long,
        val percent: String,
        val unknown: Boolean = false,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        class Acc(var count: Int = 0, var total: Long = 0L, var min: Long = Long.MAX_VALUE, var max: Long = Long.MIN_VALUE)
        val map = HashMap<String, Acc>()
        for (m in matches) {
            val month = Formats.monthOf(m.uploadTimeSec)
            val a = map.getOrPut(month) { Acc() }
            val sz = m.size.coerceAtLeast(0L)
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        return map.entries.map { (month, a) ->
            Row(
                month = month,
                count = a.count,
                totalBytes = a.total,
                avgBytes = a.total / a.count,
                minBytes = if (a.min == Long.MAX_VALUE) 0L else a.min,
                maxBytes = if (a.max == Long.MIN_VALUE) 0L else a.max,
                percent = String.format(Locale.US, "%.1f%%", a.count * 100.0 / totalCount),
                unknown = month == UNKNOWN_MONTH,
            )
        }.sortedWith(
            compareBy<Row> { it.unknown }
                .thenByDescending { if (it.unknown) "" else it.month },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.month)).append(',')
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
