package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/**
 * 扩展名 × 大小档交叉统计 CSV（v1.7.23）：
 * 每种扩展名（小写；无后缀归「无后缀」，NFKC 开关和上次扫描保持一致）在小于 1MB / 1-10MB /
 * 10-100MB / 100MB 以上四档各有多少文件、合计个数、总大小，以及占全部命中文件数的比例。
 * 档位沿用 [Formats.sizeBucket]（和大小统计 CSV 同口径）。
 * 排序：合计个数从多到少，同数量按扩展名升序（无后缀排最后）。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object ExtSizeCsv {
    const val NO_EXT = ScanStats.NO_EXT_LABEL
    val BUCKETS: List<String> = SizeStatsCsv.BUCKETS
    val HEADER: String = "扩展名," +
        BUCKETS.joinToString(",") +
        ",合计,总大小(字节),文件数占比"

    data class Row(
        val ext: String,
        val counts: Map<String, Int>,
        val total: Int,
        val totalBytes: Long,
        val percent: String,
        val noExt: Boolean = false,
    )

    private class Acc(
        val rawExt: String,
        val ext: String,
        val noExt: Boolean,
        var total: Int = 0,
        var totalBytes: Long = 0L,
    ) {
        val counts: MutableMap<String, Int> = HashMap()
    }

    fun rows(matches: List<MatchEntry>, nfkc: Boolean = false): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<String, Acc>()
        for (m in matches) {
            val name = if (nfkc) Normalizer.normalize(m.name, Normalizer.Form.NFKC) else m.name
            // v1.7.26 修复：按真实扩展名分组，真实扩展名「无后缀」不再和无后缀文件合并
            val rawExt = FileClassifier.extensionOf(name).lowercase(Locale.ROOT)
            val a = map.getOrPut(rawExt) { Acc(rawExt, rawExt.ifEmpty { NO_EXT }, rawExt.isEmpty()) }
            val sz = m.size.coerceAtLeast(0L)
            val bucket = Formats.sizeBucket(sz)
            a.total++
            a.totalBytes += sz
            a.counts[bucket] = (a.counts[bucket] ?: 0) + 1
        }
        val totalCount = matches.size
        return map.values.map { a ->
            Row(
                ext = a.ext,
                counts = BUCKETS.associateWith { a.counts[it] ?: 0 },
                total = a.total,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", a.total * 100.0 / totalCount),
                noExt = a.noExt,
            )
        }.sortedWith(
            compareByDescending<Row> { it.total }
                .thenBy { it.noExt }
                .thenBy { it.ext },
        )
    }

    fun build(matches: List<MatchEntry>, nfkc: Boolean = false): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches, nfkc)) {
            sb.append(ManifestCsv.escape(r.ext)).append(',')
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
