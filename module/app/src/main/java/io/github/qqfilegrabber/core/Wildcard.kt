package io.github.qqfilegrabber.core

/**
 * 关键词通配符匹配（v1.1.0）。
 *
 * 规则（输入都已经小写化）：
 * - 词里带 `*` 或 `?`：按通配符对「整个文件名」匹配 —— `*` = 任意多个字符，`?` = 任意单个字符，
 *   其余字符按字面量处理（正则特殊字符会转义）。例：`*答案*` = 文件名包含答案；`第?课*` = 第1课…；`*.pdf` = 所有 pdf。
 * - 词里没有 `*` / `?`：和以前一样按「文件名包含这个词」匹配（保证老用户只输普通词时行为不变）。
 */
object Wildcard {
    fun hasWildcard(token: String): Boolean = token.any { it == '*' || it == '?' }

    /** 把通配符词编译成全名匹配的正则（`^...$`，忽略换行差异）。 */
    fun toRegex(patternLower: String): Regex {
        val sb = StringBuilder("^")
        for (ch in patternLower) {
            when (ch) {
                '*' -> sb.append(".*")
                '?' -> sb.append(".")
                else -> sb.append(Regex.escape(ch.toString()))
            }
        }
        sb.append('$')
        return Regex(sb.toString(), RegexOption.DOT_MATCHES_ALL)
    }

    /**
     * 词 [token]（小写）是否命中文件名 [nameLower]（小写）。
     * 带通配符 → 整名通配符匹配；不带通配符 → 包含匹配。
     */
    fun matches(nameLower: String, token: String): Boolean {
        if (token.isEmpty()) return false
        if (!hasWildcard(token)) return nameLower.contains(token)
        return toRegex(token).matches(nameLower)
    }
}
