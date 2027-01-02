package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 上传时段 × 上传星期交叉统计 CSV（v1.7.39）：
 * 按北京时间上传小时（0~23 点整点桶）与上传星期（周一~周日）统计文件数、总大小、时段内占比；
 * 上传时间缺失（<=0）归「未知时间」；小时与星期口径和 [HourStatsCsv] / [WeekdayStatsCsv] 一致；负数大小按 0 算。
 * 排序：小时固定按 0→23 时，未知时间排最后；同一小时内星期按 周一→周日，未知时间排最后。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object HourWeekdayCsv {
    const val UNKNOWN = "未知时间"
    const val HEADER = "上传时段,星期,文件数,总大小(字节),时段内占比"
    private val WEEKDAYS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    data class Row(
        val hourLabel: String,
        val weekday: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val hourOrder: Int,
        val weekdayOrder: Int,
    )

    private class Acc(
        val hourLabel: String,
        val weekday: String,
        val hourOrder: Int,
        val weekdayOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<Int, Int>, Acc>()
        // key: 0..23 = 北京时间整点，24 = 未知时间
        val hourTotals = IntArray(25)
        for (m in matches) {
            val known = m.uploadTimeSec > 0L
            val hourOrder = if (!known) 24 else ScanConfig.beijingHour(m.uploadTimeSec).coerceIn(0, 23)
            val weekdayOrder = if (!known) 8 else ScanConfig.beijingWeekday(m.uploadTimeSec).coerceIn(1, 7)
            val hourLabel = if (hourOrder == 24) UNKNOWN else "${hourOrder}时"
            val weekday = if (weekdayOrder == 8) UNKNOWN else WEEKDAYS[weekdayOrder - 1]
            val a = map.getOrPut(hourOrder to weekdayOrder) {
                Acc(hourLabel, weekday, hourOrder, weekdayOrder)
            }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            hourTotals[hourOrder]++
        }
        return map.values.map { a ->
            val total = hourTotals[a.hourOrder]
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                hourLabel = a.hourLabel,
                weekday = a.weekday,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                hourOrder = a.hourOrder,
                weekdayOrder = a.weekdayOrder,
            )
        }.sortedWith(
            compareBy<Row> { it.hourOrder }
                .thenBy { it.weekdayOrder },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.hourLabel)).append(',')
            sb.append(ManifestCsv.escape(r.weekday)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
