package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 上传者 × 文件分类交叉统计 CSV（v1.5.0）：
 * 每位上传者各贡献了多少文档/图片/视频/音频/压缩包/安装包/其他，以及合计个数、总大小和占比。
 * 空上传者归「未知上传者」；排序：合计个数从多到少，同数量按上传者名字升序。带 UTF-8 BOM。
 */
object UploaderCategoryCsv {
    const val UNKNOWN_UPLOADER = "未知上传者"
    val HEADER: String = "上传者," +
        FileCategory.values().joinToString(",") { it.label } +
        ",合计,总大小(字节),文件数占比"

    data class Row(
        val uploader: String,
        val counts: Map<FileCategory, Int>,
        val total: Int,
        val totalBytes: Long,
        val percent: String,
    )

    private class Acc(var total: Int = 0, var totalBytes: Long = 0L) {
        val counts: MutableMap<FileCategory, Int> = HashMap()
    }

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<String, Acc>()
        for (m in matches) {
            // v1.7.28 修复：按真实上传者（空白为空串）分组，真实名字「未知上传者」不再和空上传者合并
            val raw = m.uploader.trim()
            val a = map.getOrPut(raw) { Acc() }
            a.total++
            a.totalBytes += m.size.coerceAtLeast(0L)
            a.counts[m.category] = (a.counts[m.category] ?: 0) + 1
        }
        val totalCount = matches.size
        return map.entries.map { (raw, a) ->
            Row(
                uploader = raw.ifEmpty { UNKNOWN_UPLOADER },
                counts = a.counts.toMap(),
                total = a.total,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", a.total * 100.0 / totalCount),
            ) to raw
        }.sortedWith(
            compareByDescending<Pair<Row, String>> { it.first.total }
                .thenBy { it.first.uploader }
                .thenBy { it.second },
        ).map { it.first }
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.uploader)).append(',')
            for (cat in FileCategory.values()) {
                sb.append(r.counts[cat] ?: 0).append(',')
            }
            sb.append(r.total).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
