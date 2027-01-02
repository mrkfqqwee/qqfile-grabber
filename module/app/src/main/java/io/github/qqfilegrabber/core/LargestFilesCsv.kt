package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 最大文件 Top 50 CSV（v1.7.1）：
 * 按文件大小从大到小取前 [LIMIT] 个；大小相同按文件名（忽略大小写）、群号、fileId 升序，
 * 保证结果稳定可复现。列为 排名,文件名,大小(字节),大小(可读),群号,群名,上传者,上传时间,所在目录,类型,MD5,fileId，
 * 带 UTF-8 BOM，Excel 直接打开不乱码。
 */
object LargestFilesCsv {
    const val LIMIT = 50
    const val HEADER = "排名,文件名,大小(字节),大小(可读),群号,群名,上传者,上传时间,所在目录,类型,MD5,fileId"

    fun rows(matches: List<MatchEntry>, limit: Int = LIMIT): List<MatchEntry> {
        if (matches.isEmpty() || limit <= 0) return emptyList()
        return matches.sortedWith(
            compareByDescending<MatchEntry> { it.size.coerceAtLeast(0L) }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.groupCode }
                .thenBy { it.fileId },
        ).take(limit)
    }

    fun build(matches: List<MatchEntry>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(HEADER).append('\n')
        var rank = 0
        for (m in rows(matches)) {
            rank++
            val size = m.size.coerceAtLeast(0L)
            sb.append(rank).append(',')
            sb.append(ManifestCsv.escape(m.name)).append(',')
            sb.append(size).append(',')
            sb.append(ManifestCsv.escape(Formats.size(size))).append(',')
            sb.append(m.groupCode).append(',')
            sb.append(ManifestCsv.escape(m.groupName)).append(',')
            sb.append(ManifestCsv.escape(m.uploader)).append(',')
            sb.append(ManifestCsv.escape(Formats.time(m.uploadTimeSec))).append(',')
            sb.append(ManifestCsv.escape(m.folderPath)).append(',')
            sb.append(ManifestCsv.escape(m.category.label)).append(',')
            sb.append(ManifestCsv.escape(m.md5)).append(',')
            sb.append(ManifestCsv.escape(m.fileId)).append('\n')
        }
        return sb.toString()
    }
}
