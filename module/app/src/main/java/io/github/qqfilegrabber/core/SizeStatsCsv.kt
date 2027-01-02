package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 按文件大小档位统计 CSV（v1.7.0）：
 * 沿用 [Formats.sizeBucket] 的四档（小于1MB / 1-10MB / 10-100MB / 100MB以上），
 * 汇总每档文件数、总大小、平均/最小/最大、文件数占比。固定输出 4 档（没命中的档位记 0），
 * 顺序固定从小到大；带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object SizeStatsCsv {
    const val HEADER = "大小档位,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"
    val BUCKETS: List<String> = listOf("小于1MB", "1-10MB", "10-100MB", "100MB以上")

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

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = LinkedHashMap<String, Acc>()
        for (b in BUCKETS) map[b] = Acc()
        for (m in matches) {
            val sz = m.size.coerceAtLeast(0L)
            val b = Formats.sizeBucket(sz)
            val a = map[b] ?: map.getOrPut(b) { Acc() }
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        val out = ArrayList<Row>(map.size)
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
