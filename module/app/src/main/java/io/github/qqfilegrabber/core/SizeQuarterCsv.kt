package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 大小档 × 上传季度交叉统计 CSV（v1.7.33）：
 * 四个大小档按北京时间上传季度（Q1~Q4，v1.7.34 起和 [Formats.beijingQuarterOf] / 上传季度统计同口径，缺失归「未知时间」）
 * 统计文件数、总大小、大小档内占比；负数大小按 0 算（归「小于1MB」）。
 * 排序：大小档合计文件数降序 → 大小档固定顺序 → Q1~Q4 / 未知时间。
 * 带 UTF-8 BOM。
 */
object SizeQuarterCsv {
    val BUCKETS: List<String> = SizeStatsCsv.BUCKETS
    const val UNKNOWN_QUARTER = "未知时间"
    const val HEADER = "大小档,季度,文件数,总大小(字节),大小档内占比"
    private val LABELS = arrayOf("Q1", "Q2", "Q3", "Q4")

    data class Row(
        val bucket: String,
        val quarter: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val quarterOrder: Int,
    )

    private class Acc(
        val bucket: String,
        val quarter: String,
        val quarterOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<String, Int>, Acc>()
        val bucketTotals = HashMap<String, Int>()
        for (m in matches) {
            val size = m.size.coerceAtLeast(0L)
            val bucket = Formats.sizeBucket(size)
            val q = Formats.beijingQuarterOf(m.uploadTimeSec)
            val order = LABELS.indexOf(q).let { if (it >= 0) it + 1 else 5 }
            val label = if (order == 5) UNKNOWN_QUARTER else q
            val a = map.getOrPut(bucket to order) { Acc(bucket, label, order) }
            a.count++
            a.totalBytes += size
            bucketTotals[bucket] = (bucketTotals[bucket] ?: 0) + 1
        }
        return map.values.map { a ->
            val total = bucketTotals[a.bucket] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                bucket = a.bucket,
                quarter = a.quarter,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                quarterOrder = a.quarterOrder,
            )
        }.sortedWith(
            compareByDescending<Row> { bucketTotals[it.bucket] ?: it.count }
                .thenBy { BUCKETS.indexOf(it.bucket).let { i -> if (i >= 0) i else BUCKETS.size } }
                .thenBy { it.quarterOrder },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.bucket)).append(',')
            sb.append(ManifestCsv.escape(r.quarter)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
