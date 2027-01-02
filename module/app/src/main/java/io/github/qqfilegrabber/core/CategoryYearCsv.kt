package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 文件类型 × 年份交叉统计 CSV（v1.7.29）：
 * 每个文件大类（文档/图片/视频/音频/压缩包/安装包/其他）在各上传年份（yyyy，v1.7.34 起按北京时间，和 [Formats.beijingYearOf] / 上传年份统计同口径，
 * 上传时间缺失归「未知时间」）有多少文件、总大小，以及占该类型文件数的比例（类型内占比）。
 * 排序：类型合计文件数降序，同数量按类型枚举顺序（文档→图片→视频→音频→压缩包→安装包→其他）；
 * 同一类型内已知年份从新到旧，未知时间排最后。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object CategoryYearCsv {
    const val UNKNOWN_YEAR = "未知时间"
    const val HEADER = "文件类型,年份,文件数,总大小(字节),类型内占比"

    data class Row(
        val category: FileCategory,
        val year: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val unknownYear: Boolean = false,
    )

    private class Acc(
        val category: FileCategory,
        val year: String,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<FileCategory, String>, Acc>()
        val categoryTotals = HashMap<FileCategory, Int>()
        for (m in matches) {
            val cat = m.category
            val year = Formats.beijingYearOf(m.uploadTimeSec)
            val a = map.getOrPut(cat to year) { Acc(cat, year) }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            categoryTotals[cat] = (categoryTotals[cat] ?: 0) + 1
        }
        return map.values.map { a ->
            val total = categoryTotals[a.category] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                category = a.category,
                year = a.year,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                unknownYear = a.year == UNKNOWN_YEAR,
            )
        }.sortedWith(
            compareByDescending<Row> { categoryTotals[it.category] ?: it.count }
                .thenBy { it.category.ordinal }
                .thenBy { it.unknownYear }
                .thenByDescending { if (it.unknownYear) "" else it.year },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.category.label)).append(',')
            sb.append(ManifestCsv.escape(r.year)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
