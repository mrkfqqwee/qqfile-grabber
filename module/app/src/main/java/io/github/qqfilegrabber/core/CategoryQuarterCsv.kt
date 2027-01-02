package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 文件类型 × 上传季度交叉统计 CSV（v1.7.33）：
 * 每个文件大类按北京时间上传季度（Q1~Q4，v1.7.34 起和 [Formats.beijingQuarterOf] / 上传季度统计同口径，上传时间缺失归「未知时间」）
 * 统计文件数、总大小、类型内占比；负数大小按 0 算。
 * 排序：类型合计文件数降序 → 类型枚举顺序 → Q1~Q4 / 未知时间。
 * 带 UTF-8 BOM。
 */
object CategoryQuarterCsv {
    const val UNKNOWN_QUARTER = "未知时间"
    const val HEADER = "文件类型,季度,文件数,总大小(字节),类型内占比"
    private val LABELS = arrayOf("Q1", "Q2", "Q3", "Q4")

    data class Row(
        val category: FileCategory,
        val quarter: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val quarterOrder: Int,
    )

    private class Acc(
        val category: FileCategory,
        val quarter: String,
        val quarterOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<FileCategory, Int>, Acc>()
        val categoryTotals = HashMap<FileCategory, Int>()
        for (m in matches) {
            val category = m.category
            val q = Formats.beijingQuarterOf(m.uploadTimeSec)
            val order = LABELS.indexOf(q).let { if (it >= 0) it + 1 else 5 }
            val label = if (order == 5) UNKNOWN_QUARTER else q
            val a = map.getOrPut(category to order) { Acc(category, label, order) }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            categoryTotals[category] = (categoryTotals[category] ?: 0) + 1
        }
        return map.values.map { a ->
            val total = categoryTotals[a.category] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                category = a.category,
                quarter = a.quarter,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                quarterOrder = a.quarterOrder,
            )
        }.sortedWith(
            compareByDescending<Row> { categoryTotals[it.category] ?: it.count }
                .thenBy { it.category.ordinal }
                .thenBy { it.quarterOrder },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.category.label)).append(',')
            sb.append(ManifestCsv.escape(r.quarter)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
