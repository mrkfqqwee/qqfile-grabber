package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/**
 * 扩展名 × 星期交叉统计 CSV（v1.7.29）：
 * 每种扩展名（小写；无后缀归「无后缀」，NFKC 开关和上次扫描保持一致）按北京时间上传星期
 * （周一~周日，上传时间缺失归「未知时间」）有多少文件、总大小，以及占该扩展名文件数的比例（扩展名内占比）。
 * 负数大小按 0 算；按真实扩展名分组，真实扩展名恰好叫「无后缀」的不会和无后缀文件合并。
 * 排序：扩展名合计文件数降序，同数量带扩展名在前、无后缀最后，再按扩展名升序；
 * 同一扩展名内周一→周日，未知时间排最后。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object ExtWeekdayCsv {
    const val NO_EXT = ScanStats.NO_EXT_LABEL
    const val UNKNOWN_WEEKDAY = "未知时间"
    const val HEADER = "扩展名,星期,文件数,总大小(字节),扩展名内占比"
    private val LABELS = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    data class Row(
        val ext: String,
        val weekday: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val noExt: Boolean = false,
        val weekdayOrder: Int,
    )

    private class Acc(
        val rawExt: String,
        val ext: String,
        val noExt: Boolean,
        val weekday: String,
        val weekdayOrder: Int,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>, nfkc: Boolean = false): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<String, Int>, Acc>()
        val extTotals = HashMap<Pair<String, Boolean>, Int>()
        for (m in matches) {
            val name = if (nfkc) Normalizer.normalize(m.name, Normalizer.Form.NFKC) else m.name
            val rawExt = FileClassifier.extensionOf(name).lowercase(Locale.ROOT)
            val noExt = rawExt.isEmpty()
            val ext = rawExt.ifEmpty { NO_EXT }
            val key = if (m.uploadTimeSec <= 0L) 8 else ScanConfig.beijingWeekday(m.uploadTimeSec).coerceIn(1, 7)
            val label = if (key == 8) UNKNOWN_WEEKDAY else LABELS[key - 1]
            val a = map.getOrPut(rawExt to key) { Acc(rawExt, ext, noExt, label, key) }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            val bucketKey = ext to noExt
            extTotals[bucketKey] = (extTotals[bucketKey] ?: 0) + 1
        }
        return map.values.map { a ->
            val total = extTotals[a.ext to a.noExt] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                ext = a.ext,
                weekday = a.weekday,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                noExt = a.noExt,
                weekdayOrder = a.weekdayOrder,
            )
        }.sortedWith(
            compareByDescending<Row> { extTotals[it.ext to it.noExt] ?: it.count }
                .thenBy { it.noExt }
                .thenBy { it.ext }
                .thenBy { it.weekdayOrder },
        )
    }

    fun build(matches: List<MatchEntry>, nfkc: Boolean = false): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches, nfkc)) {
            sb.append(ManifestCsv.escape(r.ext)).append(',')
            sb.append(ManifestCsv.escape(r.weekday)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
