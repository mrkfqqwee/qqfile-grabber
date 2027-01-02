package io.github.qqfilegrabber.core

import java.util.Locale

/**
 * 命中预览关键词筛选（v1.4.9；v1.7.5 新增排除词；v1.7.14 新增字段前缀）：
 * 在「只看未下载」之后继续按关键词过滤预览列表；空关键词原样返回（不复制列表）。
 * 多个关键词用空白分隔：
 * - 普通词（如 `pdf 张三`）：要求全部命中；每个词在「文件名 / 所在文件夹 / 上传者 / 群名 / 群号」任一处包含即可（忽略大小写）。
 * - 排除词（以 - 开头，如 `pdf -答案`）：只要任意字段包含该词就剔除；单独写 `-` 忽略。
 * - 字段前缀（v1.7.14，英文或中文前缀都可以，也支持全角冒号 `：`）：
 *   `name:讲义` / `文件名:讲义` 只搜文件名包含；`ext:pdf` / `后缀:pdf` 只匹配扩展名（精确，忽略大小写，可写 `ext:无后缀` 找没后缀的）；
 *   `path:资料` / `文件夹:资料` 只搜所在文件夹路径；`up:张三` / `上传者:张三` 只搜上传者；
 *   `group:学习` / `群:学习` / `群聊:学习` 只搜群名或群号。
 *   字段前缀同样可用 `-` 排除，如 `-ext:pdf`（排除 pdf）、`pdf -up:张三`（只要 pdf 且上传者不含张三）。
 * 正向词和排除词可以同时使用，也可以只用排除词（如 `-答案` = 只要不含答案的）；无法识别的 `xxx:yyy` 仍按普通词走全字段匹配。
 */
object PreviewFilter {
    private enum class Field { ANY, NAME, EXT, PATH, UPLOADER, GROUP }

    private data class Term(val text: String, val field: Field)

    private fun parseTerm(raw: String): Term? {
        val idx = raw.indexOfAny(charArrayOf(':', '：'))
        if (idx <= 0) return Term(raw, Field.ANY)
        val prefix = raw.substring(0, idx).trim()
        val value = raw.substring(idx + 1).trim()
        val field = when (prefix) {
            "name", "文件名" -> Field.NAME
            "ext", "后缀" -> Field.EXT
            "path", "文件夹" -> Field.PATH
            "up", "uploader", "上传者" -> Field.UPLOADER
            "group", "群", "群名", "群聊" -> Field.GROUP
            else -> Field.ANY
        }
        if (field == Field.ANY) return Term(raw, Field.ANY)
        // 认识的前缀但值是空的（如只写了 `ext:`）：忽略这个词，避免误伤成「全不命中」
        if (value.isEmpty()) return null
        // v1.7.15：ext: 的值只有前导点（如 ext:. / ext:...）也按空值忽略，避免被当成「无后缀」误匹配
        if (field == Field.EXT && value.trimStart('.').isEmpty()) return null
        return Term(value, field)
    }

    private fun hit(m: MatchEntry, hay: String, t: Term): Boolean = when (t.field) {
        Field.ANY -> hay.contains(t.text)
        Field.NAME -> m.name.lowercase(Locale.ROOT).contains(t.text)
        Field.EXT -> {
            val ext = FileClassifier.extensionOf(m.name).lowercase(Locale.ROOT)
            // v1.7.15 修复：ext: 的值只有点（如 ext:. / ext:...）时按空值忽略，不能当成「无后缀」把无后缀文件全匹配出来
            val want = t.text.trimStart('.')
            if (want.isEmpty()) false
            else if (want == "无后缀" || want == "none" || want == "空") ext.isEmpty()
            else ext == want
        }
        Field.PATH -> m.folderPath.lowercase(Locale.ROOT).contains(t.text)
        Field.UPLOADER -> m.uploader.lowercase(Locale.ROOT).contains(t.text)
        Field.GROUP -> m.groupName.lowercase(Locale.ROOT).contains(t.text) ||
            m.groupCode.toString().contains(t.text)
    }

    fun filter(matches: List<MatchEntry>, query: String?): List<MatchEntry> {
        val tokens = (query ?: "").trim().lowercase(Locale.ROOT)
            .split(' ', '\t', '\n', '\r', '\u3000')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return matches
        val positive = ArrayList<Term>()
        val negative = ArrayList<Term>()
        for (t in tokens) {
            when {
                t == "-" -> {}
                t.startsWith("-") -> parseTerm(t.substring(1))?.let { negative.add(it) }
                else -> parseTerm(t)?.let { positive.add(it) }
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
            positive.all { hit(m, hay, it) } && negative.none { hit(m, hay, it) }
        }
    }
}
