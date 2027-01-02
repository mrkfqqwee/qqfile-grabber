package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/**
 * 扩展名 × 月份交叉统计 CSV（v1.7.24）：
 * 每种扩展名（小写；无后缀归「无后缀」，NFKC 开关和上次扫描保持一致）在各上传月份
 * （yyyy-MM，和 [Formats.monthOf] 同口径，上传时间缺失归「未知时间」）有多少文件、总大小，
 * 以及占该扩展名文件数的比例（扩展名内占比）；负数大小按 0 算。
 * 排序：扩展名合计文件数降序，同数量带扩展名在前、无后缀最后，再按扩展名升序；
 * 同一扩展名内已知月份从新到旧，未知时间排最后。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object ExtMonthCsv {
    const val NO_EXT = ScanStats.NO_EXT_LABEL
    const val UNKNOWN_MONTH = "未知时间"
    const val HEADER = "扩展名,月份,文件数,总大小(字节),扩展名内占比"

    data class Row(
        val ext: String,
        val month: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val noExt: Boolean = false,
        val unknownMonth: Boolean = false,
    )

    private class Acc(
        val rawExt: String,
        val ext: String,
        val noExt: Boolean,
        val month: String,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>, nfkc: Boolean = false): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<String, String>, Acc>()
        // v1.7.26 修复：按真实扩展名（无后缀为空串）分组，不再用显示名「无后缀」当分组键，
        // 否则真实扩展名恰好叫「无后缀」的文件（如 a.无后缀）会和无后缀文件混在一起、noExt 标志与占比都算错
        val extTotals = HashMap<Pair<String, Boolean>, Int>()
        for (m in matches) {
            val name = if (nfkc) Normalizer.normalize(m.name, Normalizer.Form.NFKC) else m.name
            val rawExt = FileClassifier.extensionOf(name).lowercase(Locale.ROOT)
            val noExt = rawExt.isEmpty()
            val ext = rawExt.ifEmpty { NO_EXT }
            val month = Formats.monthOf(m.uploadTimeSec)
            val a = map.getOrPut(rawExt to month) { Acc(rawExt, ext, noExt, month) }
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
                month = a.month,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                noExt = a.noExt,
                unknownMonth = a.month == UNKNOWN_MONTH,
            )
        }.sortedWith(
            compareByDescending<Row> { extTotals[it.ext to it.noExt] ?: it.count }
                .thenBy { it.noExt }
                .thenBy { it.ext }
                .thenBy { it.unknownMonth }
                .thenByDescending { if (it.unknownMonth) "" else it.month },
        )
    }

    fun build(matches: List<MatchEntry>, nfkc: Boolean = false): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches, nfkc)) {
            sb.append(ManifestCsv.escape(r.ext)).append(',')
            sb.append(ManifestCsv.escape(r.month)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
