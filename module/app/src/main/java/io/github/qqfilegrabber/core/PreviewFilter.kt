package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 命中预览关键词筛选（v1.4.9）：
 * 在「只看未下载」之后继续按关键词过滤预览列表；空关键词原样返回（不复制列表）。
 * 多个关键词用空白分隔时要求全部命中；每个关键词在「文件名 / 所在文件夹 / 上传者 / 群名 / 群号」任一处包含即可（忽略大小写）。
 */
object PreviewFilter {
    fun filter(matches: List<MatchEntry>, query: String?): List<MatchEntry> {
        val tokens = (query ?: "").trim().lowercase(Locale.ROOT)
            .split(' ', '\t', '\n', '\r', '\u3000')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty() || matches.isEmpty()) return matches
        return matches.filter { m ->
            val hay = buildString {
                append(m.name).append('\n')
                append(m.folderPath).append('\n')
                append(m.uploader).append('\n')
                append(m.groupName).append('\n')
                append(m.groupCode)
            }.lowercase(Locale.ROOT)
            tokens.all { hay.contains(it) }
        }
    }
}
