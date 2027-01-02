package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 文件类型 × 大小档交叉统计 CSV（v1.7.24）：
 * 每个大类（文档/图片/视频/音频/压缩包/安装包/其他）在小于 1MB / 1-10MB / 10-100MB / 100MB 以上
 * 四档各有多少文件、合计个数、总大小，以及占全部命中文件数的比例。
 * 档位沿用 [Formats.sizeBucket]（和大小统计 CSV 同口径）；负数大小按 0 算。
 * 排序：合计个数从多到少，同数量按类型枚举顺序（文档→图片→视频→音频→压缩包→安装包→其他）。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object CategorySizeCsv {
    val BUCKETS: List<String> = SizeStatsCsv.BUCKETS
    val HEADER: String = "文件类型," +
        BUCKETS.joinToString(",") +
        ",合计,总大小(字节),文件数占比"

    data class Row(
        val category: FileCategory,
        val counts: Map<String, Int>,
        val total: Int,
        val totalBytes: Long,
        val percent: String,
    )

    private class Acc(val category: FileCategory) {
        var total: Int = 0
        var totalBytes: Long = 0L
        val counts: MutableMap<String, Int> = HashMap()
    }

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<FileCategory, Acc>()
        for (m in matches) {
            val cat = m.category
            val a = map.getOrPut(cat) { Acc(cat) }
            val sz = m.size.coerceAtLeast(0L)
            val bucket = Formats.sizeBucket(sz)
            a.total++
            a.totalBytes += sz
            a.counts[bucket] = (a.counts[bucket] ?: 0) + 1
        }
        val totalCount = matches.size
        return map.values.map { a ->
            Row(
                category = a.category,
                counts = BUCKETS.associateWith { a.counts[it] ?: 0 },
                total = a.total,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", a.total * 100.0 / totalCount),
            )
        }.sortedWith(
            compareByDescending<Row> { it.total }
                .thenBy { it.category.ordinal },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.category.label)).append(',')
            for (b in BUCKETS) {
                sb.append(r.counts[b] ?: 0).append(',')
            }
            sb.append(r.total).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
