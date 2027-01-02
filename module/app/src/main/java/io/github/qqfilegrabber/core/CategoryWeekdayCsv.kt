package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 文件类型 × 上传星期交叉统计 CSV（v1.7.31）：
 * 每个文件大类（文档/图片/视频/音频/压缩包/安装包/其他）按北京时间上传星期（周一~周日，
 * 上传时间缺失归「未知时间」）有多少文件、总大小，以及占该类型文件数的比例（类型内占比）。
 * 排序：类型合计文件数降序，同数量按类型枚举顺序（文档→图片→视频→音频→压缩包→安装包→其他）；
 * 同一类型内周一→周日，未知时间排最后。负数大小按 0 算。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object CategoryWeekdayCsv {
    const val UNKNOWN_WEEKDAY = "未知时间"
    const val HEADER = "文件类型,星期,文件数,总大小(字节),类型内占比"
    private val LABELS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    data class Row(
        val category: FileCategory,
        val weekday: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val weekdayOrder: Int,
    )

    private class Acc(
        val category: FileCategory,
        val weekday: String,
        val weekdayOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<FileCategory, Int>, Acc>()
        val categoryTotals = HashMap<FileCategory, Int>()
        for (m in matches) {
            val category = m.category
            val key = if (m.uploadTimeSec <= 0L) 8 else ScanConfig.beijingWeekday(m.uploadTimeSec).coerceIn(1, 7)
            val label = if (key == 8) UNKNOWN_WEEKDAY else LABELS[key - 1]
            val a = map.getOrPut(category to key) { Acc(category, label, key) }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            categoryTotals[category] = (categoryTotals[category] ?: 0) + 1
        }
        return map.values.map { a ->
            val total = categoryTotals[a.category] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                category = a.category,
                weekday = a.weekday,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                weekdayOrder = a.weekdayOrder,
            )
        }.sortedWith(
            compareByDescending<Row> { categoryTotals[it.category] ?: it.count }
                .thenBy { it.category.ordinal }
                .thenBy { it.weekdayOrder },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.category.label)).append(',')
            sb.append(ManifestCsv.escape(r.weekday)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
