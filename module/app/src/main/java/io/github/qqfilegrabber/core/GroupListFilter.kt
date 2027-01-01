package io.github.qqfilegrabber.core

/** 群列表过滤用的一行数据（v1.3.2）：把界面里的群列表项摊平成纯数据，方便单测过滤规则。 */
data class GroupFilterItem(
    val code: Long,
    val display: String,
    val name: String = "",
    val checked: Boolean = false,
    val starred: Boolean = false,
)

/**
 * 群列表过滤（v1.3.2）：在「搜索群名/群号」基础上支持「只看已勾选」「只看星标」。
 * 纯逻辑：按搜索词（群显示名 / 原群名 / 群号包含，忽略大小写）和两个开关过滤，保持原顺序。
 */
object GroupListFilter {
    fun filter(
        items: List<GroupFilterItem>,
        query: String,
        onlyChecked: Boolean = false,
        onlyStarred: Boolean = false,
    ): List<GroupFilterItem> {
        val q = query.trim()
        return items.filter { g ->
            if (onlyChecked && !g.checked) {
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
}
