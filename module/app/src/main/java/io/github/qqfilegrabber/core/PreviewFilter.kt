package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 命中预览关键词筛选（v1.4.9；v1.7.5 新增排除词）：
 * 在「只看未下载」之后继续按关键词过滤预览列表；空关键词原样返回（不复制列表）。
 * 多个关键词用空白分隔：
 * - 普通词（如 `pdf 张三`）：要求全部命中；每个词在「文件名 / 所在文件夹 / 上传者 / 群名 / 群号」任一处包含即可（忽略大小写）。
 * - 排除词（以 - 开头，如 `pdf -答案`）：只要任意字段包含该词就剔除；单独写 `-` 忽略。
 * 正向词和排除词可以同时使用，也可以只用排除词（如 `-答案` = 只要不含答案的）。
 */
object PreviewFilter {
    fun filter(matches: List<MatchEntry>, query: String?): List<MatchEntry> {
        val tokens = (query ?: "").trim().lowercase(Locale.ROOT)
            .split(' ', '\t', '\n', '\r', '\u3000')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return matches
        val positive = ArrayList<String>()
        val negative = ArrayList<String>()
        for (t in tokens) {
            when {
                t == "-" -> {}
                t.startsWith("-") -> negative.add(t.substring(1))
                else -> positive.add(t)
            }
        }
        if (positive.isEmpty() && negative.isEmpty()) return matches
        if (matches.isEmpty()) return matches
        return matches.filter { m ->
            val hay = buildString {
                append(m.name).append('\n')
                append(m.folderPath).append('\n')
                append(m.uploader).append('\n')
                append(m.groupName).append('\n')
                append(m.groupCode)
            }.lowercase(Locale.ROOT)
            positive.all { hay.contains(it) } && negative.none { hay.contains(it) }
        }
    }
}
