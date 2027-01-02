package io.github.qqfilegrabber.core

/**
 * 手动输入群号的解析（v1.1.0：支持一次输入/粘贴多个群号）。
 * 群号是 5~12 位数字；整段文字里所有 5~12 位连续数字都算一个群号（逗号、空格、顿号、换行、分号都能分隔），
 * 去重并保持输入顺序；最多取 [MAX_BATCH] 个。找不到合法群号返回空列表。
 */
object GroupInput {
    const val MAX_BATCH = 200
    const val MIN_CODE = 10000L
    const val MAX_CODE = 999999999999L

    /** v1.7.6：群号合法范围（5~12 位数字）；避免 "00001" 被 toLong 成 1 后混进已选群、复制时又被过滤掉。 */
    fun isValidCode(code: Long): Boolean = code in MIN_CODE..MAX_CODE

    /** v1.7.5：把已选群号格式化成一行（默认英文逗号分隔，去重保序、只保留 5~12 位合法群号、最多 MAX_BATCH 个）；可直接粘回「输入群号」框。 */
    fun formatCodes(codes: Collection<Long>, separator: String = ","): String {
        val out = LinkedHashSet<Long>()
        for (c in codes) {
            if (isValidCode(c)) out.add(c)
            if (out.size >= MAX_BATCH) break
        }
        return out.joinToString(separator)
    }

    fun parseCodes(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = LinkedHashSet<Long>()
        // 前后不能再挨着数字：13 位以上的长数字串不会被切出一段当成群号
        for (m in Regex("(?<!\\d)\\d{5,12}(?!\\d)").findAll(raw)) {
            val code = m.value.toLongOrNull() ?: continue
            // v1.7.6 修复：5 位以上但前导零导致数值 < 10000（如 00001）不是合法群号
            if (isValidCode(code)) out.add(code)
            if (out.size >= MAX_BATCH) break
        }
        return out.toList()
    }
}
