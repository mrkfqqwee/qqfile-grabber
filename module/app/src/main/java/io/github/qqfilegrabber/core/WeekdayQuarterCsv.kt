package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 星期 × 季度交叉统计 CSV（v1.7.37）：
 * 按北京时间上传星期（周一~周日，上传时间缺失归「未知时间」）与上传季度（Q1~Q4，北京时间，缺失归「未知时间」）
 * 统计文件数、总大小、星期内占比；负数大小按 0 算。
 * 排序：星期固定按 周一→周日，未知时间排最后；同一星期内 Q1→Q4，未知时间排最后。
 * 带 UTF-8 BOM。
 */
object WeekdayQuarterCsv {
    const val UNKNOWN_WEEKDAY = "未知时间"
    const val UNKNOWN_QUARTER = "未知时间"
    const val HEADER = "星期,季度,文件数,总大小(字节),星期内占比"
    private val WEEKDAYS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private val QUARTERS = arrayOf("Q1", "Q2", "Q3", "Q4")

    data class Row(
        val weekday: String,
        val quarter: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val weekdayOrder: Int,
        val quarterOrder: Int,
    )

    private class Acc(
        val weekday: String,
        val quarter: String,
        val weekdayOrder: Int,
        val quarterOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<Int, Int>, Acc>()
        val weekdayTotals = IntArray(8)
        for (m in matches) {
            val q = Formats.beijingQuarterOf(m.uploadTimeSec)
            val qOrder = QUARTERS.indexOf(q).let { if (it >= 0) it + 1 else 5 }
            val qLabel = if (qOrder == 5) UNKNOWN_QUARTER else q
            // 季度未知通常是时间缺失或极端大时间戳（日期无法换算），此时星期也归「未知时间」
            val wdKey = if (qOrder == 5) 8 else ScanConfig.beijingWeekday(m.uploadTimeSec).coerceIn(1, 7)
            val wdLabel = if (wdKey == 8) UNKNOWN_WEEKDAY else WEEKDAYS[wdKey - 1]
            val a = map.getOrPut(wdKey to qOrder) { Acc(wdLabel, qLabel, wdKey, qOrder) }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            weekdayTotals[wdKey - 1]++
        }
        return map.values.map { a ->
            val total = weekdayTotals[a.weekdayOrder - 1]
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                weekday = a.weekday,
                quarter = a.quarter,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                weekdayOrder = a.weekdayOrder,
                quarterOrder = a.quarterOrder,
            )
        }.sortedWith(
            compareBy<Row> { it.weekdayOrder }
                .thenBy { it.quarterOrder },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.weekday)).append(',')
            sb.append(ManifestCsv.escape(r.quarter)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
