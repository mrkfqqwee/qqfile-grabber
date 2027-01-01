package io.github.qqfilegrabber.core

/**
 * 自定义名称 / 排除词的匹配方式（v1.3.4）：
 * - CONTAINS 包含（默认，和以前一样）
 * - PREFIX 开头
 * - SUFFIX 结尾
 * - EXACT 完全相等（整段文件名忽略大小写后完全一致）
 * 勾了「通配符」时以通配符规则为准，不受这里影响。
 */
enum class NameMatchMode(val key: String, val label: String) {
    CONTAINS("contains", "包含"),
    PREFIX("prefix", "开头"),
    SUFFIX("suffix", "结尾"),
    EXACT("exact", "完全相等");

    companion object {
        val KEYS: List<String> = values().map { it.key }

        fun fromKey(key: String?): NameMatchMode = values().firstOrNull { it.key == key?.trim() } ?: CONTAINS

        fun labelOf(key: String?): String = fromKey(key).label
    }
}
