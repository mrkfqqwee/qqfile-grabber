package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/**
 * 文件类型 × 扩展名交叉统计 CSV（v1.7.37）：
 * 每个文件大类（文档/图片/视频/音频/压缩包/安装包/其他）下各扩展名（小写；无后缀归「无后缀」，
 * NFKC 开关和上次扫描保持一致）有多少文件、总大小，以及占该类型文件数的比例（类型内占比）。
 * 按真实扩展名分组，真实扩展名恰好叫「无后缀」的不会和无后缀文件合并；负数大小按 0 算。
 * 排序：类型合计文件数降序 → 类型枚举顺序（文档→图片→视频→音频→压缩包→安装包→其他）→
 * 同一类型内扩展名升序（带扩展名在前、无后缀最后）。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object CategoryExtCsv {
    const val NO_EXT = ScanStats.NO_EXT_LABEL
    const val HEADER = "文件类型,扩展名,文件数,总大小(字节),类型内占比"

    data class Row(
        val category: FileCategory,
        val ext: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val noExt: Boolean = false,
    )

    private class Acc(
        val category: FileCategory,
        val rawExt: String,
        val ext: String,
        val noExt: Boolean,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>, nfkc: Boolean = false): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Pair<FileCategory, String>, Acc>()
        val categoryTotals = HashMap<FileCategory, Int>()
        for (m in matches) {
            val name = if (nfkc) Normalizer.normalize(m.name, Normalizer.Form.NFKC) else m.name
            val rawExt = FileClassifier.extensionOf(name).lowercase(Locale.ROOT)
            val noExt = rawExt.isEmpty()
            val a = map.getOrPut(m.category to rawExt) {
                Acc(m.category, rawExt, rawExt.ifEmpty { NO_EXT }, noExt)
            }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            categoryTotals[m.category] = (categoryTotals[m.category] ?: 0) + 1
        }
        return map.values.map { a ->
            val total = categoryTotals[a.category] ?: a.count
            val pct = if (total > 0) a.count * 100.0 / total else 0.0
            Row(
                category = a.category,
                ext = a.ext,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                noExt = a.noExt,
            )
        }.sortedWith(
            compareByDescending<Row> { categoryTotals[it.category] ?: it.count }
                .thenBy { it.category.ordinal }
                .thenBy { it.noExt }
                .thenBy { it.ext },
        )
    }

    fun build(matches: List<MatchEntry>, nfkc: Boolean = false): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches, nfkc)) {
            sb.append(ManifestCsv.escape(r.category.label)).append(',')
            sb.append(ManifestCsv.escape(r.ext)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
