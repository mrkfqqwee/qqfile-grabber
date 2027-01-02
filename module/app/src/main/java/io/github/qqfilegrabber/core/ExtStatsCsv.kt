package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/**
 * 扩展名统计 CSV（v1.4.8）：
 * 把当前命中列表按扩展名汇总成一张表（文件数、总大小、平均/最小/最大、文件数占比），
 * 排序：文件数从多到少，同数量按扩展名升序；无后缀归到 [ScanStats.NO_EXT_LABEL]。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object ExtStatsCsv {
    const val HEADER = "扩展名,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比"

    data class Row(
        val ext: String,
        val count: Int,
        val totalBytes: Long,
        val avgBytes: Long,
        val minBytes: Long,
        val maxBytes: Long,
        val percent: String,
        val noExt: Boolean = false,
    )

    /**
     * @param nfkc v1.4.9：和上次扫描的「NFKC 归一化」开关保持一致。开启时先对文件名做 NFKC 再取扩展名，
     *   否则「报告．ＰＤＦ」（全角点 + 全角字母）在扫描命中的类型里算 PDF，导出的统计表里却被算成「无后缀」。
     */
    fun rows(matches: List<MatchEntry>, nfkc: Boolean = false): List<Row> {
        if (matches.isEmpty()) return emptyList()
        class Acc(var count: Int = 0, var total: Long = 0L, var min: Long = Long.MAX_VALUE, var max: Long = Long.MIN_VALUE)
        val map = HashMap<String, Acc>()
        for (m in matches) {
            val name = if (nfkc) Normalizer.normalize(m.name, Normalizer.Form.NFKC) else m.name
            // v1.7.28 修复：按真实扩展名（无后缀为空串）分组，真实扩展名「无后缀」不再和无后缀文件合并
            val rawExt = FileClassifier.extensionOf(name).lowercase(Locale.ROOT)
            val a = map.getOrPut(rawExt) { Acc() }
            val sz = m.size.coerceAtLeast(0L)
            a.count++
            a.total += sz
            if (sz < a.min) a.min = sz
            if (sz > a.max) a.max = sz
        }
        val totalCount = matches.size
        return map.entries.map { (rawExt, a) ->
            Row(
                ext = rawExt.ifEmpty { ScanStats.NO_EXT_LABEL },
                count = a.count,
                totalBytes = a.total,
                avgBytes = a.total / a.count,
                minBytes = if (a.min == Long.MAX_VALUE) 0L else a.min,
                maxBytes = if (a.max == Long.MIN_VALUE) 0L else a.max,
                percent = String.format(Locale.US, "%.1f%%", a.count * 100.0 / totalCount),
                noExt = rawExt.isEmpty(),
            )
        }.sortedWith(
            compareByDescending<Row> { it.count }
                .thenBy { it.ext }
                .thenBy { it.noExt },
        )
    }

    fun build(matches: List<MatchEntry>, nfkc: Boolean = false): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches, nfkc)) {
            sb.append(ManifestCsv.escape(r.ext)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.avgBytes).append(',')
            sb.append(r.minBytes).append(',')
            sb.append(r.maxBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
