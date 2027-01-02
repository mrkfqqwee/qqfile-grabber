package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 上传者 × 星期交叉统计 CSV（v1.7.27）：
 * 每位上传者按北京时间上传星期（周一~周日，上传时间缺失归「未知时间」）有多少文件、总大小，
 * 以及占该上传者文件数的比例（上传者内占比）。空上传者归「未知上传者」。
 * 排序：上传者合计文件数降序，同数量按上传者忽略大小写升序（再按原始名，未知上传者最后）；
 * 同一上传者内 周一→周日，未知时间排最后。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object UploaderWeekdayCsv {
    const val UNKNOWN_UPLOADER = "未知上传者"
    const val UNKNOWN_WEEKDAY = "未知时间"
    const val HEADER = "上传者,星期,文件数,总大小(字节),上传者内占比"
    private val LABELS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    data class Row(
        val uploader: String,
        val weekday: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val weekdayOrder: Int,
    )

    private class Acc(
        val rawUploader: String,
        val uploader: String,
        val weekday: String,
        val weekdayOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<String, Int>, Acc>()
        val uploaderTotals = HashMap<String, Int>()
        for (m in matches) {
            // v1.7.28 修复：按真实上传者（空白为空串）分组，真实名字「未知上传者」不再和空上传者合并
            val rawUploader = m.uploader.trim()
            val key = if (m.uploadTimeSec <= 0L) 8 else ScanConfig.beijingWeekday(m.uploadTimeSec).coerceIn(1, 7)
            val label = if (key == 8) UNKNOWN_WEEKDAY else LABELS[key - 1]
            val a = map.getOrPut(rawUploader to key) {
                Acc(rawUploader, rawUploader.ifEmpty { UNKNOWN_UPLOADER }, label, key)
            }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            uploaderTotals[rawUploader] = (uploaderTotals[rawUploader] ?: 0) + 1
        }
        return map.values.sortedWith(
            compareByDescending<Acc> { uploaderTotals[it.rawUploader] ?: it.count }
                .thenBy { if (it.rawUploader.isEmpty()) "\uFFFF" else it.rawUploader.lowercase(Locale.ROOT) }
                .thenBy { if (it.rawUploader.isEmpty()) "\uFFFF" else it.rawUploader }
                .thenBy { it.weekdayOrder },
        ).map { a ->
            val total = uploaderTotals[a.rawUploader] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                uploader = a.uploader,
                weekday = a.weekday,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                weekdayOrder = a.weekdayOrder,
            )
        }
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(ManifestCsv.escape(r.uploader)).append(',')
            sb.append(ManifestCsv.escape(r.weekday)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
