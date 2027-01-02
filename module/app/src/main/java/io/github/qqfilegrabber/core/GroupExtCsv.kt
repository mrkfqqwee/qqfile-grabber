package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/**
 * 群聊 × 扩展名交叉统计 CSV（v1.7.19）：
 * 每个群里各扩展名（扩展名小写；无后缀归「无后缀」，NFKC 开关和上次扫描保持一致）有多少文件、总大小，
 * 以及占该群文件数的比例（群内占比）。空群名归「未知群名」；同一群号只要出现过非空群名，该群号所有扩展名行都用这个群名。
 * 排序：群号升序；同群内文件数从多到少，同数量按扩展名升序（无后缀排最后）。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object GroupExtCsv {
    const val UNKNOWN_GROUP = "未知群名"
    const val NO_EXT = ScanStats.NO_EXT_LABEL
    const val HEADER = "群号,群名,扩展名,文件数,总大小(字节),群内占比"

    data class Row(
        val groupCode: Long,
        val groupName: String,
        val ext: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
        val noExt: Boolean = false,
    )

    private class Acc(
        val groupCode: Long,
        val groupName: String,
        val rawExt: String,
        val ext: String,
        val noExt: Boolean,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>, nfkc: Boolean = false): List<Row> {
        if (matches.isEmpty()) return emptyList()
        // 同一群号先汇总第一个非空群名，所有扩展名行共用，避免同群不同行群名不一致
        val groupNames = HashMap<Long, String>()
        for (m in matches) {
            val n = m.groupName.trim()
            if (n.isNotEmpty() && groupNames[m.groupCode].isNullOrEmpty()) {
                groupNames[m.groupCode] = n
            }
        }
        val map = HashMap<Pair<Long, String>, Acc>()
        val groupTotals = HashMap<Long, Int>()
        for (m in matches) {
            val code = m.groupCode
            val name = if (nfkc) Normalizer.normalize(m.name, Normalizer.Form.NFKC) else m.name
            // v1.7.26 修复：按真实扩展名（无后缀为空串）分组，真实扩展名「无后缀」不再和无后缀文件合并
            val rawExt = FileClassifier.extensionOf(name).lowercase(Locale.ROOT)
            val key = code to rawExt
            val a = map.getOrPut(key) {
                Acc(code, groupNames[code] ?: UNKNOWN_GROUP, rawExt, rawExt.ifEmpty { NO_EXT }, rawExt.isEmpty())
            }
            a.count++
            a.totalBytes += m.size.coerceAtLeast(0L)
            groupTotals[code] = (groupTotals[code] ?: 0) + 1
        }
        return map.values.map { a ->
            val groupTotal = groupTotals[a.groupCode] ?: a.count
            val pct = if (groupTotal > 0) a.count * 100.0 / groupTotal else 0.0
            Row(
                groupCode = a.groupCode,
                groupName = a.groupName,
                ext = a.ext,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
                noExt = a.noExt,
            )
        }.sortedWith(
            compareBy<Row> { it.groupCode }
                .thenByDescending { it.count }
                .thenBy { it.noExt }
                .thenBy { it.ext },
        )
    }

    fun build(matches: List<MatchEntry>, nfkc: Boolean = false): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches, nfkc)) {
            sb.append(r.groupCode).append(',')
            sb.append(ManifestCsv.escape(r.groupName)).append(',')
            sb.append(ManifestCsv.escape(r.ext)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
