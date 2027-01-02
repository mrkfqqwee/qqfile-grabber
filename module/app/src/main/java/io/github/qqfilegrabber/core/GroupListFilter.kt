package io.github.qqfilegrabber.core

import java.util.Locale

/** 群列表过滤用的一行数据（v1.3.2）：把界面里的群列表项摊平成纯数据，方便单测过滤规则。 */
data class GroupFilterItem(
    val code: Long,
    val display: String,
    val name: String = "",
    val checked: Boolean = false,
    val starred: Boolean = false,
)

/**
 * 群列表过滤（v1.3.2）：在「搜索群名/群号」基础上支持「只看已勾选」「只看星标」；
 * v1.7.3 新增「只看未勾选」与排序方式（默认顺序 / 按群名 / 按群号）。
 * 纯逻辑：按搜索词（群显示名 / 原群名 / 群号包含，忽略大小写）和开关过滤，保持原顺序（除非显式 sort）。
 */
object GroupListFilter {
    fun filter(
        items: List<GroupFilterItem>,
        query: String,
        onlyChecked: Boolean = false,
        onlyStarred: Boolean = false,
        onlyUnchecked: Boolean = false,
    ): List<GroupFilterItem> {
        val q = query.trim()
        return items.filter { g ->
            if (onlyChecked && !g.checked) {
                false
            } else if (onlyUnchecked && g.checked) {
                false
            } else if (onlyStarred && !g.starred) {
                false
            } else {
                q.isEmpty() ||
                    g.display.contains(q, ignoreCase = true) ||
                    g.name.contains(q, ignoreCase = true) ||
                    g.code.toString().contains(q)
            }
        }
    }

    /** v1.7.3：群列表排序方式（默认顺序保持原顺序；按群名忽略大小写，空名用显示名；按群号升序）。 */
    enum class SortMode(val key: String, val label: String) {
        DEFAULT("default", "默认顺序"),
        NAME("name", "按群名"),
        CODE("code", "按群号");

        companion object {
            fun fromKey(raw: String?): SortMode =
                values().firstOrNull { it.key == raw?.trim()?.lowercase(Locale.ROOT) } ?: DEFAULT

            /** 点一次按钮切换到下一种排序（默认 → 按群名 → 按群号 → 默认）。 */
            fun next(raw: String?): SortMode {
                val cur = fromKey(raw)
                return when (cur) {
                    DEFAULT -> NAME
                    NAME -> CODE
                    CODE -> DEFAULT
                }
            }
        }
    }

    /**
     * v1.7.4 修复：群列表里勾选变化后是否需要立刻重新过滤。
     * 「只看已勾选」下取消勾选 → 该行要立刻消失；「只看未勾选」下勾选 → 该行也要立刻消失
     * （v1.7.3 只处理了前者，后者勾完还留在「只看未勾选」列表里，全选计数也不刷新）。
     */
    fun shouldRefreshAfterToggle(checked: Boolean, onlyChecked: Boolean, onlyUnchecked: Boolean): Boolean =
        (!checked && onlyChecked) || (checked && onlyUnchecked)

    fun sort(items: List<GroupFilterItem>, modeKey: String?): List<GroupFilterItem> {
        return when (SortMode.fromKey(modeKey)) {
            SortMode.DEFAULT -> items
            SortMode.NAME -> items.sortedWith(
                compareBy<GroupFilterItem> { it.name.trim().ifEmpty { it.display.trim() }.lowercase(Locale.ROOT) }
                    .thenBy { it.code },
            )
            SortMode.CODE -> items.sortedBy { it.code }
        }
    }
}
