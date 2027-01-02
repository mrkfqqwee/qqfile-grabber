package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 大小档 × 上传星期交叉统计 CSV（v1.7.31）：
 * 四个大小档（小于1MB / 1-10MB / 10-100MB / 100MB以上）按北京时间上传星期（周一~周日，
 * 上传时间缺失归「未知时间」）有多少文件、总大小，以及占该大小档文件数的比例（大小档内占比）。
 * 负数大小按 0 算（归「小于1MB」）。
 * 排序：大小档合计文件数降序，同数量按大小档固定顺序（小于1MB→1-10MB→10-100MB→100MB以上）；
 * 同一大小档内周一→周日，未知时间排最后。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object SizeWeekdayCsv {
    val BUCKETS: List<String> = SizeStatsCsv.BUCKETS
    const val UNKNOWN_WEEKDAY = "未知时间"
    const val HEADER = "大小档,星期,文件数,总大小(字节),大小档内占比"
    private val LABELS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    data class Row(
        val bucket: String,
        val weekday: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val weekdayOrder: Int,
    )

    private class Acc(
        val bucket: String,
        val weekday: String,
        val weekdayOrder: Int,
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
            val key = if (m.uploadTimeSec <= 0L) 8 else ScanConfig.beijingWeekday(m.uploadTimeSec).coerceIn(1, 7)
            val label = if (key == 8) UNKNOWN_WEEKDAY else LABELS[key - 1]
            val a = map.getOrPut(bucket to key) { Acc(bucket, label, key) }
            a.count++
            a.totalBytes += size
            bucketTotals[bucket] = (bucketTotals[bucket] ?: 0) + 1
        }
        return map.values.map { a ->
            val total = bucketTotals[a.bucket] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                bucket = a.bucket,
                weekday = a.weekday,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                weekdayOrder = a.weekdayOrder,
            )
        }.sortedWith(
            compareByDescending<Row> { bucketTotals[it.bucket] ?: it.count }
                .thenBy { BUCKETS.indexOf(it.bucket).let { i -> if (i >= 0) i else BUCKETS.size } }
                .thenBy { it.weekdayOrder },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.bucket)).append(',')
            sb.append(ManifestCsv.escape(r.weekday)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
