package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/**
 * 扩展名 × 上传季度交叉统计 CSV（v1.7.33）：
 * 每种扩展名（小写；无后缀归「无后缀」，NFKC 开关跟随上次扫描）按北京时间上传季度
 * （Q1~Q4，v1.7.34 起和 [Formats.beijingQuarterOf] / 上传季度统计同口径，缺失归「未知时间」）统计文件数、总大小、扩展名内占比。
 * 按真实扩展名分组，真实扩展名「无后缀」与空后缀分开；负数大小按 0 算。
 * 排序：扩展名合计文件数降序 → 同数量真实扩展名在前（含真实叫「无后缀」的扩展名）、空后缀最后，再按扩展名升序 → Q1~Q4 / 未知时间。
 * 带 UTF-8 BOM。
 */
object ExtQuarterCsv {
    const val NO_EXT = ScanStats.NO_EXT_LABEL
    const val UNKNOWN_QUARTER = "未知时间"
    const val HEADER = "扩展名,季度,文件数,总大小(字节),扩展名内占比"
    private val LABELS = arrayOf("Q1", "Q2", "Q3", "Q4")

    data class Row(
        val ext: String,
        val quarter: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val noExt: Boolean = false,
        val quarterOrder: Int = 5,
    )

    private class Acc(
        val ext: String,
        val noExt: Boolean,
        val quarter: String,
        val quarterOrder: Int,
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
            val q = Formats.beijingQuarterOf(m.uploadTimeSec)
            val order = LABELS.indexOf(q).let { if (it >= 0) it + 1 else 5 }
            val label = if (order == 5) UNKNOWN_QUARTER else q
            val a = map.getOrPut(rawExt to order) { Acc(ext, noExt, label, order) }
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
                quarter = a.quarter,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                noExt = a.noExt,
                quarterOrder = a.quarterOrder,
            )
        }.sortedWith(
            compareByDescending<Row> { extTotals[it.ext to it.noExt] ?: it.count }
                .thenBy { it.noExt }
                .thenBy { it.ext }
                .thenBy { it.quarterOrder },
        )
    }

    fun build(matches: List<MatchEntry>, nfkc: Boolean = false): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches, nfkc)) {
            sb.append(ManifestCsv.escape(r.ext)).append(',')
            sb.append(ManifestCsv.escape(r.quarter)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
