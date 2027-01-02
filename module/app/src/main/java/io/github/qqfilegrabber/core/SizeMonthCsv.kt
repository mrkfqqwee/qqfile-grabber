package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 大小档 × 月份交叉统计 CSV（v1.7.37）：
 * 四个大小档（小于1MB / 1-10MB / 10-100MB / 100MB以上）按北京时间上传月份（yyyy-MM，和 [Formats.beijingMonthOf] /
 * 上传月份筛选同口径，上传时间缺失归「未知时间」）统计文件数、总大小、大小档内占比；
 * 负数大小按 0 算（归「小于1MB」）。
 * 排序：大小档合计文件数降序 → 大小档固定顺序 → 已知月份从新到旧，未知时间排最后。
 * 带 UTF-8 BOM。
 */
object SizeMonthCsv {
    val BUCKETS: List<String> = SizeStatsCsv.BUCKETS
    const val UNKNOWN_MONTH = "未知时间"
    const val HEADER = "大小档,月份,文件数,总大小(字节),大小档内占比"

    data class Row(
        val bucket: String,
        val month: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val unknownMonth: Boolean = false,
    )

    private class Acc(
        val bucket: String,
        val month: String,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<String, String>, Acc>()
        val bucketTotals = HashMap<String, Int>()
        for (m in matches) {
            val size = m.size.coerceAtLeast(0L)
            val bucket = Formats.sizeBucket(size)
            val month = Formats.beijingMonthOf(m.uploadTimeSec)
            val a = map.getOrPut(bucket to month) { Acc(bucket, month) }
            a.count++
            a.totalBytes += size
            bucketTotals[bucket] = (bucketTotals[bucket] ?: 0) + 1
        }
        return map.values.map { a ->
            val total = bucketTotals[a.bucket] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                bucket = a.bucket,
                month = a.month,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                unknownMonth = a.month == UNKNOWN_MONTH,
            )
        }.sortedWith(
            compareByDescending<Row> { bucketTotals[it.bucket] ?: it.count }
                .thenBy { BUCKETS.indexOf(it.bucket).let { i -> if (i >= 0) i else BUCKETS.size } }
                .thenBy { it.unknownMonth }
                .thenByDescending { if (it.unknownMonth) "" else it.month },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.bucket)).append(',')
            sb.append(ManifestCsv.escape(r.month)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
