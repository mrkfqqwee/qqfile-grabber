package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 群聊 × 星期交叉统计 CSV（v1.7.25）：
 * 每个群里按北京时间上传星期（周一~周日，上传时间缺失归「未知时间」）有多少文件、总大小，
 * 以及占该群文件数的比例（群内占比）。空群名归「未知群名」；同一群号只要出现过非空群名，该群号所有行共用这个群名。
 * 排序：群号升序；同群内 周一→周日，未知时间排最后。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object GroupWeekdayCsv {
    const val UNKNOWN_GROUP = "未知群名"
    const val UNKNOWN_WEEKDAY = "未知时间"
    const val HEADER = "群号,群名,星期,文件数,总大小(字节),群内占比"
    private val LABELS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    data class Row(
        val groupCode: Long,
        val groupName: String,
        val weekday: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val weekdayOrder: Int,
    )

    private class Acc(
        val groupCode: Long,
        val groupName: String,
        val weekday: String,
        val weekdayOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val groupNames = HashMap<Long, String>()
        for (m in matches) {
            val n = m.groupName.trim()
            if (n.isNotEmpty() && groupNames[m.groupCode].isNullOrEmpty()) {
                groupNames[m.groupCode] = n
            }
        }
        val map = HashMap<Pair<Long, Int>, Acc>()
        val groupTotals = HashMap<Long, Int>()
        for (m in matches) {
            val code = m.groupCode
            val key = if (m.uploadTimeSec <= 0L) 8 else ScanConfig.beijingWeekday(m.uploadTimeSec).coerceIn(1, 7)
            val label = if (key == 8) UNKNOWN_WEEKDAY else LABELS[key - 1]
            val a = map.getOrPut(code to key) { Acc(code, groupNames[code] ?: UNKNOWN_GROUP, label, key) }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            groupTotals[code] = (groupTotals[code] ?: 0) + 1
        }
        return map.values.map { a ->
            val groupTotal = groupTotals[a.groupCode] ?: a.count
            val pct = if (groupTotal > 0) a.count * 100.0 / groupTotal else 0.0
            Row(
                groupCode = a.groupCode,
                groupName = a.groupName,
                weekday = a.weekday,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                weekdayOrder = a.weekdayOrder,
            )
        }.sortedWith(
            compareBy<Row> { it.groupCode }
                .thenBy { it.weekdayOrder },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(r.groupCode).append(',')
            sb.append(ManifestCsv.escape(r.groupName)).append(',')
            sb.append(ManifestCsv.escape(r.weekday)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
