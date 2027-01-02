package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 群聊 × 上传者交叉统计 CSV（v1.7.16）：
 * 每个群里每位上传者各有多少文件、总大小，以及占该群文件数的比例（群内占比）。
 * 空群名归「未知群名」（v1.7.17 修复：同一群号只要出现过非空群名，该群号的所有上传者行都用这个群名，
 * 不再只在单个上传者自己的记录里回填）；空上传者归「未知上传者」。
 * 排序：群号升序；同群内文件数从多到少，同数量按上传者名字升序。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object GroupUploaderCsv {
    const val UNKNOWN_GROUP = "未知群名"
    const val UNKNOWN_UPLOADER = "未知上传者"
    const val HEADER = "群号,群名,上传者,文件数,总大小(字节),群内占比"

    data class Row(
        val groupCode: Long,
        val groupName: String,
        val uploader: String,
        val count: Int,
        val totalBytes: Long,
        val percent: String,
    )

    private class Acc(
        val groupCode: Long,
        val groupName: String,
        val rawUploader: String,
        val uploader: String,
        var count: Int = 0,
        var totalBytes: Long = 0L,
    )

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        // v1.7.17 修复：先按群号汇总一个非空群名（同一群号下不同上传者共用），
        // 避免 uploader A 只有空群名、uploader B 有群名时 A 的行显示「未知群名」。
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
            // v1.7.28 修复：按真实上传者（空白为空串）分组，真实名字「未知上传者」不再和空上传者合并
            val rawUploader = m.uploader.trim()
            val key = code to rawUploader
            val a = map.getOrPut(key) {
                Acc(code, groupNames[code] ?: UNKNOWN_GROUP, rawUploader, rawUploader.ifEmpty { UNKNOWN_UPLOADER })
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
                uploader = a.uploader,
                count = a.count,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", pct),
            ) to a.rawUploader
        }.sortedWith(
            compareBy<Pair<Row, String>> { it.first.groupCode }
                .thenByDescending { it.first.count }
                .thenBy { it.first.uploader }
                .thenBy { it.second },
        ).map { it.first }
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(r.groupCode).append(',')
            sb.append(ManifestCsv.escape(r.groupName)).append(',')
            sb.append(ManifestCsv.escape(r.uploader)).append(',')
            sb.append(r.count).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
