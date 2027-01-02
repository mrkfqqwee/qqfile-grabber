package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 文件类型 × 下载次数档交叉统计 CSV（v1.7.39）：
 * 每个文件大类（文档/图片/视频/音频/压缩包/安装包/其他）按下载次数档
 * （0次 / 1-5次 / 6-20次 / 21-50次 / 51-100次 / 101次以上，和 [DownloadBandStatsCsv] 同一口径，负数按 0 次算）
 * 有多少文件、总大小，以及占该类型文件数的比例（类型内占比）。没有命中的档位不输出；负数大小按 0 算。
 * 排序：类型合计文件数降序 → 类型枚举顺序（文档→图片→视频→音频→压缩包→安装包→其他）→
 * 同一类型内下载次数档从少到多。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object CategoryDownloadCsv {
    const val HEADER = "文件类型,下载次数档,文件数,总大小(字节),类型内占比"

    data class Row(
        val category: FileCategory,
        val bucket: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val bucketOrder: Int,
    )

    private class Acc(
        val category: FileCategory,
        val bucket: String,
        val bucketOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<FileCategory, Int>, Acc>()
        val categoryTotals = HashMap<FileCategory, Int>()
        for (m in matches) {
            val bucket = DownloadBandStatsCsv.bucketOf(m.downloadTimes)
            val order = DownloadBandStatsCsv.BUCKETS.indexOf(bucket).let {
                if (it >= 0) it + 1 else DownloadBandStatsCsv.BUCKETS.size
            }
            val a = map.getOrPut(m.category to order) { Acc(m.category, bucket, order) }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            categoryTotals[m.category] = (categoryTotals[m.category] ?: 0) + 1
        }
        return map.values.map { a ->
            val total = categoryTotals[a.category] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                category = a.category,
                bucket = a.bucket,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                bucketOrder = a.bucketOrder,
            )
        }.sortedWith(
            compareByDescending<Row> { categoryTotals[it.category] ?: it.count }
                .thenBy { it.category.ordinal }
                .thenBy { it.bucketOrder },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.category.label)).append(',')
            sb.append(ManifestCsv.escape(r.bucket)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
