package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 群聊 × 大小档交叉统计 CSV（v1.7.21）：
 * 每个群里小于 1MB / 1-10MB / 10-100MB / 100MB 以上四档各有多少文件、合计个数、总大小，
 * 以及占全部命中文件数的比例。档位沿用 [Formats.sizeBucket]（和大小统计 CSV 同口径）；
 * 空群名归「未知群名」；同一群号只要出现过非空群名，整行都用这个群名。
 * 排序：合计个数从多到少，同数量按群号升序、群名升序。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object GroupSizeCsv {
    const val UNKNOWN_GROUP = "未知群名"
    val BUCKETS: List<String> = SizeStatsCsv.BUCKETS
    val HEADER: String = "群号,群名," +
        BUCKETS.joinToString(",") +
        ",合计,总大小(字节),文件数占比"

    data class Row(
        val groupCode: Long,
        val groupName: String,
        val counts: Map<String, Int>,
        val total: Int,
        val totalBytes: Long,
        val percent: String,
    )

    private class Acc(
        val groupCode: Long,
        val groupName: String,
        var total: Int = 0,
        var totalBytes: Long = 0L,
    ) {
        val counts: MutableMap<String, Int> = HashMap()
    }

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        // v1.7.22 修复：同一群号先取第一个非空群名，所有行共用（和 GroupExtCsv / GroupMonthCsv 一致）。
        // 之前逐条覆盖成「最后一个非空群名」，同群号出现不同群名（如扫描中群改名）时结果依赖命中顺序。
        val groupNames = HashMap<Long, String>()
        for (m in matches) {
            val n = m.groupName.trim()
            if (n.isNotEmpty() && groupNames[m.groupCode].isNullOrEmpty()) {
                groupNames[m.groupCode] = n
            }
        }
        val map = HashMap<Long, Acc>()
        for (m in matches) {
            val a = map.getOrPut(m.groupCode) {
                Acc(m.groupCode, groupNames[m.groupCode] ?: UNKNOWN_GROUP)
            }
            val sz = m.size.coerceAtLeast(0L)
            val bucket = Formats.sizeBucket(sz)
            a.total++
            a.totalBytes += sz
            a.counts[bucket] = (a.counts[bucket] ?: 0) + 1
        }
        val totalCount = matches.size
        return map.values.map { a ->
            Row(
                groupCode = a.groupCode,
                groupName = a.groupName,
                counts = BUCKETS.associateWith { a.counts[it] ?: 0 },
                total = a.total,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", a.total * 100.0 / totalCount),
            )
        }.sortedWith(
            compareByDescending<Row> { it.total }
                .thenBy { it.groupCode }
                .thenBy { it.groupName },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(r.groupCode).append(',')
            sb.append(ManifestCsv.escape(r.groupName)).append(',')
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
