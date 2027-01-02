package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 上传者 × 月份交叉统计 CSV（v1.7.21）：
 * 每位上传者在各上传月份（yyyy-MM，和 [Formats.monthOf] 同口径，上传时间缺失归「未知时间」）有多少文件、总大小，
 * 以及占该上传者文件数的比例（上传者内占比）。空上传者归「未知上传者」。
 * 排序：上传者合计文件数降序，同数量按上传者忽略大小写升序（再按原始名，未知上传者最后）；
 * 同一上传者内已知月份从新到旧，未知时间排最后。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object UploaderMonthCsv {
    const val UNKNOWN_UPLOADER = "未知上传者"
    const val UNKNOWN_MONTH = "未知时间"
    const val HEADER = "上传者,月份,文件数,总大小(字节),上传者内占比"

    data class Row(
        val uploader: String,
        val month: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val unknownMonth: Boolean = false,
    )

    private class Acc(
        val uploader: String,
        val month: String,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<String, String>, Acc>()
        val uploaderTotals = HashMap<String, Int>()
        for (m in matches) {
            val uploader = m.uploader.trim().ifEmpty { UNKNOWN_UPLOADER }
            val month = Formats.monthOf(m.uploadTimeSec)
            val a = map.getOrPut(uploader to month) { Acc(uploader, month) }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            uploaderTotals[uploader] = (uploaderTotals[uploader] ?: 0) + 1
        }
        return map.values.map { a ->
            val total = uploaderTotals[a.uploader] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                uploader = a.uploader,
                month = a.month,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                unknownMonth = a.month == UNKNOWN_MONTH,
            )
        }.sortedWith(
            compareByDescending<Row> { uploaderTotals[it.uploader] ?: it.count }
                .thenBy { if (it.uploader == UNKNOWN_UPLOADER) "\uFFFF" else it.uploader.lowercase(Locale.ROOT) }
                .thenBy { if (it.uploader == UNKNOWN_UPLOADER) "\uFFFF" else it.uploader }
                .thenBy { it.unknownMonth }
                .thenByDescending { if (it.unknownMonth) "" else it.month },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.uploader)).append(',')
            sb.append(ManifestCsv.escape(r.month)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
