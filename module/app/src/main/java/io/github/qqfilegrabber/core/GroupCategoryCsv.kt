package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 群聊 × 文件分类交叉统计 CSV（v1.7.14）：
 * 每个群各贡献了多少文档/图片/视频/音频/压缩包/安装包/其他，以及合计个数、总大小和文件数占比。
 * 群名空归「未知群名」；同一群号归一组；排序：合计个数从多到少，同数量按群号升序（群号相同按群名）。
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object GroupCategoryCsv {
    const val UNKNOWN_GROUP = "未知群名"
    val HEADER: String = "群号,群名," +
        FileCategory.values().joinToString(",") { it.label } +
        ",合计,总大小(字节),文件数占比"

    data class Row(
        val groupCode: Long,
        val groupName: String,
        val counts: Map<FileCategory, Int>,
        val total: Int,
        val totalBytes: Long,
        val percent: String,
    )

    private class Acc(
        val groupCode: Long,
        var groupName: String,
        var total: Int = 0,
        var totalBytes: Long = 0L,
    ) {
        val counts: MutableMap<FileCategory, Int> = HashMap()
    }

    fun rows(matches: List<MatchEntry>): List<Row> {
        if (matches.isEmpty()) return emptyList()
        val map = HashMap<Long, Acc>()
        for (m in matches) {
            val a = map.getOrPut(m.groupCode) {
                Acc(m.groupCode, m.groupName.trim().ifEmpty { UNKNOWN_GROUP })
            }
            // 同一群号如果先遇到空群名、后面有非空群名，用非空的展示
            if (a.groupName == UNKNOWN_GROUP) {
                val n = m.groupName.trim()
                if (n.isNotEmpty()) a.groupName = n
            }
            a.total++
            a.totalBytes += m.size.coerceAtLeast(0L)
            a.counts[m.category] = (a.counts[m.category] ?: 0) + 1
        }
        val totalCount = matches.size
        return map.values.map { a ->
            Row(
                groupCode = a.groupCode,
                groupName = a.groupName,
                counts = FileCategory.values().associateWith { a.counts[it] ?: 0 },
                total = a.total,
                totalBytes = a.totalBytes,
                percent = String.format(Locale.US, "%.1f%%", a.total * 100.0 / totalCount),
            )
        }.sortedWith(
            compareByDescending<Row> { it.total }
                .thenBy { it.groupCode }
                .thenBy { it.groupName },
        )
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        for (r in rows(matches)) {
            sb.append(r.groupCode).append(',')
            sb.append(ManifestCsv.escape(r.groupName)).append(',')
            for (cat in FileCategory.values()) {
                sb.append(r.counts[cat] ?: 0).append(',')
            }
            sb.append(r.total).append(',')
            sb.append(r.totalBytes).append(',')
            sb.append(r.percent).append('\n')
        }
        return sb.toString()
    }
}
