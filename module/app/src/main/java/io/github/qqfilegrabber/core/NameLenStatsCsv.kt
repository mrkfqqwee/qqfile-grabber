package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 按文件名长度统计 CSV（v1.7.10）：
 * 按文件名（去首尾空白后）的码点数分 5 档（8字及以下 / 9-16字 / 17-32字 / 33-64字 / 65字及以上），
 * 和「文件名最短/最长长度」「排除文件名长度」筛选用同一套长度口径（trim 后码点数）。
 * 汇总每档文件数、总大小、平均/最小/最大、文件数占比；固定输出 5 档（没命中的档位记 0），
 * 顺序固定从小到大；带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object NameLenStatsCsv {
    const val HEADER = "文件名长度,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"
    val BUCKETS: List<String> = listOf("8字及以下", "9-16字", "17-32字", "33-64字", "65字及以上")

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

    /** 文件名长度 → 档位标签（按 trim 后的码点数，和 ScanConfig 的文件名长度筛选一致）。 */
    fun bucketOf(name: String): String {
        val trimmed = name.trim()
        val len = trimmed.codePointCount(0, trimmed.length)
        return when {
            len <= 8 -> BUCKETS[0]
            len <= 16 -> BUCKETS[1]
            len <= 32 -> BUCKETS[2]
            len <= 64 -> BUCKETS[3]
            else -> BUCKETS[4]
        }
    }

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = LinkedHashMap<String, Acc>()
        for (b in BUCKETS) map[b] = Acc()
        for (m in matches) {
            val sz = m.size.coerceAtLeast(0L)
            val a = map[bucketOf(m.name)] ?: continue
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
