package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 上传者 × 季度交叉统计 CSV（v1.7.35）：
 * 每位上传者在各上传季度（Q1~Q4，按北京时间，和 [Formats.beijingQuarterOf] / 上传季度统计同一口径，上传时间缺失归「未知时间」）
 * 有多少文件、总大小，以及占该上传者文件数的比例（上传者内占比）。空上传者归「未知上传者」；按真实上传者分组，
 * 真实名字就叫「未知上传者」的不会和空上传者合并。
 * 排序：上传者合计文件数降序，同数量按上传者忽略大小写升序（再按原始名，空上传者最后）；
 * 同一上传者内 Q1→Q4，未知时间排最后。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object UploaderQuarterCsv {
    const val UNKNOWN_UPLOADER = "未知上传者"
    const val UNKNOWN_QUARTER = "未知时间"
    const val HEADER = "上传者,季度,文件数,总大小(字节),上传者内占比"
    private val LABELS = arrayOf("Q1", "Q2", "Q3", "Q4")

    data class Row(
        val uploader: String,
        val quarter: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val quarterOrder: Int,
    )

    private class Acc(
        val rawUploader: String,
        val uploader: String,
        val quarter: String,
        val quarterOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<String, Int>, Acc>()
        val uploaderTotals = HashMap<String, Int>()
        for (m in matches) {
            // 按真实上传者（空白为空串）分组，真实名字「未知上传者」不和空上传者合并
            val rawUploader = m.uploader.trim()
            val q = Formats.beijingQuarterOf(m.uploadTimeSec)
            val order = LABELS.indexOf(q).let { if (it >= 0) it + 1 else 5 }
            val label = if (order == 5) UNKNOWN_QUARTER else q
            val a = map.getOrPut(rawUploader to order) {
                Acc(rawUploader, rawUploader.ifEmpty { UNKNOWN_UPLOADER }, label, order)
            }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            uploaderTotals[rawUploader] = (uploaderTotals[rawUploader] ?: 0) + 1
        }
        return map.values.sortedWith(
            compareByDescending<Acc> { uploaderTotals[it.rawUploader] ?: it.count }
                .thenBy { if (it.rawUploader.isEmpty()) "\uFFFF" else it.rawUploader.lowercase(Locale.ROOT) }
                .thenBy { if (it.rawUploader.isEmpty()) "\uFFFF" else it.rawUploader }
                .thenBy { it.quarterOrder },
        ).map { a ->
            val total = uploaderTotals[a.rawUploader] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                uploader = a.uploader,
                quarter = a.quarter,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                quarterOrder = a.quarterOrder,
            )
        }
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.uploader)).append(',')
            sb.append(ManifestCsv.escape(r.quarter)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
