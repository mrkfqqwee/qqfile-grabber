package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 上传者 × 大小档交叉统计 CSV（v1.7.25）：
 * 每位上传者在小于 1MB / 1-10MB / 10-100MB / 100MB 以上四档各有多少文件、合计个数、总大小，
 * 以及占全部命中文件数的比例。空上传者归「未知上传者」；负数大小按 0 算。
 * 排序：合计文件数降序，同数量按上传者忽略大小写升序（再按原始名，未知上传者最后）。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object UploaderSizeCsv {
    const val UNKNOWN_UPLOADER = "未知上传者"
    val BUCKETS: List<String> = SizeStatsCsv.BUCKETS
    val HEADER: String = "上传者," +
        BUCKETS.joinToString(",") +
        ",合计,总大小(字节),文件数占比"

    data class Row(
        val uploader: String,
        val counts: Map<String, Int>,
        val total: Int,
        val totalBytes: Long,
        val percent: String,
    )

    private class Acc(val rawUploader: String, val uploader: String) {
        var total: Int = 0
        var totalBytes: Long = 0L
        val counts: MutableMap<String, Int> = HashMap()
    }

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<String, Acc>()
        for (m in matches) {
            // v1.7.28 修复：按真实上传者（空白为空串）分组，真实名字「未知上传者」不再和空上传者合并
            val raw = m.uploader.trim()
            val a = map.getOrPut(raw) { Acc(raw, raw.ifEmpty { UNKNOWN_UPLOADER }) }
            val sz = m.size.coerceAtLeast(0L)
            val bucket = Formats.sizeBucket(sz)
            a.total++
            a.totalBytes += sz
            a.counts[bucket] = (a.counts[bucket] ?: 0) + 1
        }
        val totalCount = matches.size
        return map.values.sortedWith(
            compareByDescending<Acc> { it.total }
                .thenBy { if (it.rawUploader.isEmpty()) "\uFFFF" else it.rawUploader.lowercase(Locale.ROOT) }
                .thenBy { if (it.rawUploader.isEmpty()) "\uFFFF" else it.rawUploader },
        ).map { a ->
            Row(
                uploader = a.uploader,
                counts = BUCKETS.associateWith { a.counts[it] ?: 0 },
                total = a.total,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", a.total * 100.0 / totalCount),
            )
        }
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.uploader)).append(',')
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
