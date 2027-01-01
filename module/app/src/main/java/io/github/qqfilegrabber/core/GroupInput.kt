package io.github.qqfilegrabber.core

/**
 * 手动输入群号的解析（v1.1.0：支持一次输入/粘贴多个群号）。
 * 群号是 5~12 位数字；整段文字里所有 5~12 位连续数字都算一个群号（逗号、空格、顿号、换行、分号都能分隔），
 * 去重并保持输入顺序；最多取 [MAX_BATCH] 个。找不到合法群号返回空列表。
 */
object GroupInput {
    const val MAX_BATCH = 200

    fun parseCodes(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = LinkedHashSet<Long>()
        // 前后不能再挨着数字：13 位以上的长数字串不会被切出一段当成群号
        for (m in Regex("(?<!\\d)\\d{5,12}(?!\\d)").findAll(raw)) {
            val code = m.value.toLongOrNull() ?: continue
            if (code > 0L) out.add(code)
            if (out.size >= MAX_BATCH) break
        }
        return out.toList()
    }
}
