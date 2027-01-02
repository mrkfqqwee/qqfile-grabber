package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 按下载次数分档统计 CSV（v1.7.14）：
 * 按群文件条目的下载次数（downloadTimes）分 6 档：0次 / 1-5次 / 6-20次 / 21-50次 / 51-100次 / 101次以上；
 * 汇总每档文件数、总大小、平均/最小/最大、文件数占比。固定输出 6 档（没命中的档位记 0），
 * 顺序固定从少到多；带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object DownloadBandStatsCsv {
    const val HEADER = "下载次数档,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"
    val BUCKETS: List<String> = listOf("0次", "1-5次", "6-20次", "21-50次", "51-100次", "101次以上")

    data class Row(
        val bucket: String,
        val count: Int,
        val totalBytes: Long,
        val avgBytes: Long,
        val minBytes: Long,
        val maxBytes: Long,
        val percent: String,
    )

    private class Acc(
        var count: Int = 0,
        var total: Long = 0L,
        var min: Long = Long.MAX_VALUE,
        var max: Long = Long.MIN_VALUE,
    )

    /** 下载次数 → 档位标签（负数/缺失按 0 次算）。 */
    fun bucketOf(downloadTimes: Int): String {
        val n = downloadTimes.coerceAtLeast(0)
        return when {
            n == 0 -> BUCKETS[0]
            n <= 5 -> BUCKETS[1]
            n <= 20 -> BUCKETS[2]
            n <= 50 -> BUCKETS[3]
            n <= 100 -> BUCKETS[4]
            else -> BUCKETS[5]
        }
    }

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = LinkedHashMap<String, Acc>()
        for (b in BUCKETS) map[b] = Acc()
        for (m in matches) {
            val sz = m.size.coerceAtLeast(0L)
            val a = map[bucketOf(m.downloadTimes)] ?: continue
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        val out = ArrayList<Row>(BUCKETS.size)
        for ((bucket, a) in map) {
            out.add(
                Row(
                    bucket = bucket,
                    count = a.count,
                    totalBytes = a.total,
                    avgBytes = if (a.count > 0) a.total / a.count else 0L,
                    minBytes = if (a.min == Long.MAX_VALUE) 0L else a.min,
                    maxBytes = if (a.max == Long.MIN_VALUE) 0L else a.max,
                    percent = String.format(Locale.US, "%.1f%%", a.count * 100.0 / totalCount),
                ),
            )
        }
        return out
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.bucket)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.avgBytes).append(',')
            sb.append(r.minBytes).append(',')
            sb.append(r.maxBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
