package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 群聊 × 季度交叉统计 CSV（v1.7.35）：
 * 每个群里各上传季度（Q1~Q4，按北京时间，和 [Formats.beijingQuarterOf] / 上传季度统计同一口径，上传时间缺失归「未知时间」）
 * 有多少文件、总大小，以及占该群文件数的比例（群内占比）。空群名归「未知群名」；同一群号只要出现过非空群名，该群号所有季度行都用这个群名。
 * 排序：群号升序；同群内 Q1→Q4，未知时间排最后。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object GroupQuarterCsv {
    const val UNKNOWN_GROUP = "未知群名"
    const val UNKNOWN_QUARTER = "未知时间"
    const val HEADER = "群号,群名,季度,文件数,总大小(字节),群内占比"
    private val LABELS = arrayOf("Q1", "Q2", "Q3", "Q4")

    data class Row(
        val groupCode: Long,
        val groupName: String,
        val quarter: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val quarterOrder: Int,
    )

    private class Acc(
        val groupCode: Long,
        val groupName: String,
        val quarter: String,
        val quarterOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        // 同一群号先汇总第一个非空群名，所有季度行共用，避免同群不同行群名不一致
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
            val q = Formats.beijingQuarterOf(m.uploadTimeSec)
            val order = LABELS.indexOf(q).let { if (it >= 0) it + 1 else 5 }
            val label = if (order == 5) UNKNOWN_QUARTER else q
            val a = map.getOrPut(code to order) { Acc(code, groupNames[code] ?: UNKNOWN_GROUP, label, order) }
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
                quarter = a.quarter,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                quarterOrder = a.quarterOrder,
            )
        }.sortedWith(
            compareBy<Row> { it.groupCode }
                .thenBy { it.quarterOrder },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(r.groupCode).append(',')
            sb.append(ManifestCsv.escape(r.groupName)).append(',')
            sb.append(ManifestCsv.escape(r.quarter)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
