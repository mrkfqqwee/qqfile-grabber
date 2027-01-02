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
 * v1.7.3 新增「只看未勾选」与排序方式（默认顺序 / 按群名 / 按群号）；
 * v1.7.16 新增搜索字段前缀：`code:123` / `群号:123` 只搜群号，`name:学习` / `群名:学习` 只搜群名（显示名或原群名），
 * 同样支持全角冒号、`-` 排除（如 `-code:1002`）和空格分隔多词全部命中；不认识的 xxx:yyy 仍按原词全字段匹配。
 * v1.7.17 修复：单独一个 `-` 词（如 `学习 -` 末尾多打的减号）忽略，不再当成搜索字面量 `-` 把列表清空。
 * 纯逻辑：按搜索词（群显示名 / 原群名 / 群号包含，忽略大小写）和开关过滤，保持原顺序（除非显式 sort）。
 */
object GroupListFilter {
    private enum class SearchField { ANY, CODE, NAME }

    private data class SearchTerm(val field: SearchField, val value: String)

    private fun parseSearchTerm(raw: String): SearchTerm? {
        val idx = raw.indexOfAny(charArrayOf(':', '：'))
        if (idx <= 0) return SearchTerm(SearchField.ANY, raw)
        val prefix = raw.substring(0, idx).trim().lowercase(Locale.ROOT)
        val value = raw.substring(idx + 1).trim()
        val field = when (prefix) {
            "code", "群号" -> SearchField.CODE
            "name", "群名" -> SearchField.NAME
            else -> SearchField.ANY
        }
        if (field == SearchField.ANY) return SearchTerm(SearchField.ANY, raw)
        // 认识的前缀但没写值（如只写 code:）：忽略这个词，避免误伤成「没有群」
        if (value.isEmpty()) return null
        return SearchTerm(field, value)
    }

    private fun hitTerm(g: GroupFilterItem, t: SearchTerm): Boolean = when (t.field) {
        SearchField.CODE -> g.code.toString().contains(t.value, ignoreCase = true)
        SearchField.NAME ->
            g.display.contains(t.value, ignoreCase = true) || g.name.contains(t.value, ignoreCase = true)
        SearchField.ANY ->
            g.display.contains(t.value, ignoreCase = true) ||
                g.name.contains(t.value, ignoreCase = true) ||
                g.code.toString().contains(t.value, ignoreCase = true)
    }

    fun filter(
        items: List<GroupFilterItem>,
        query: String,
        onlyChecked: Boolean = false,
        onlyStarred: Boolean = false,
        onlyUnchecked: Boolean = false,
    ): List<GroupFilterItem> {
        val q = query.trim()
        // v1.7.8：搜索词支持「-排除词」（空格 / 制表符 / 换行 / 全角空格分隔，如「学习 -家长 -2024」）。
        // v1.7.9 修复：没写 -排除词 时也按空格拆词、正向词全部命中（和搜索框提示一致）；
        // 含 - 的正向词必须全部命中，排除词任意命中即剔除；只写排除词时正向词为空视为全部命中。
        // v1.7.17 修复：单独一个「-」忽略（和预览搜索一致），不能当成要搜索字面量减号；
        // 之前「学习 -」会要求群名里含「-」，几乎所有群都被筛掉。
        val rawTokens = q.split(' ', '\t', '\n', '\r', '\u3000').filter { it.isNotEmpty() && it != "-" }
        val negatives = rawTokens.filter { it.startsWith("-") && it.length > 1 }
            .mapNotNull { parseSearchTerm(it.substring(1)) }
        val positives = rawTokens.filter { !(it.startsWith("-") && it.length > 1) }
            .mapNotNull { parseSearchTerm(it) }
        return items.filter { g ->
            if (onlyChecked && !g.checked) {
                false
            } else if (onlyUnchecked && g.checked) {
                false
            } else if (onlyStarred && !g.starred) {
                false
            } else {
                positives.all { hitTerm(g, it) } && negatives.none { hitTerm(g, it) }
            }
        }
    }

    /**
     * v1.7.8：取消勾选「当前列表里显示出来的群」，只动显示出来的这些群号（筛选范围外的已勾选群保持不变）。
     * 返回真正从 [checked] 里移除掉的群数。
     */
    fun unselectShown(checked: MutableSet<Long>, shown: List<Long>): Int {
        var removed = 0
        for (code in shown) {
            if (checked.remove(code)) removed++
        }
        return removed
    }

    /**
     * v1.7.10：只勾选「当前列表里显示出来的群」——先清掉当前列表之外的勾选，再把当前列表全部勾上。
     * 适合先用搜索 / 过滤缩小范围，再一键只抓这一批群；返回被清掉的原勾选数。
     */
    fun selectOnlyShown(checked: MutableSet<Long>, shown: List<Long>): Int {
        val keep = shown.toSet()
        var removed = 0
        val it = checked.iterator()
        while (it.hasNext()) {
            if (it.next() !in keep) {
                it.remove()
                removed++
            }
        }
        checked.addAll(keep)
        return removed
    }

    /**
     * v1.7.12：只保留「当前列表里显示的群」的勾选——把当前列表之外的已勾选群号全部清掉，列表里的勾选原样保留。
     * 和 [selectOnlyShown] 的区别：不会把列表里原本没勾的群勾上；返回被清掉的原勾选数。
     */
    fun retainOnlyShown(checked: MutableSet<Long>, shown: List<Long>): Int {
        val keep = shown.toSet()
        var removed = 0
        val it = checked.iterator()
        while (it.hasNext()) {
            if (it.next() !in keep) {
                it.remove()
                removed++
            }
        }
        return removed
    }

    /**
     * v1.7.12：把一批群号（如全部星标群）加入勾选集合，保留已有勾选；返回新勾上的数量。
     */
    fun addAll(checked: MutableSet<Long>, codes: Collection<Long>): Int {
        var added = 0
        for (code in codes) {
            if (checked.add(code)) added++
        }
        return added
    }

    /** v1.7.3：群列表排序方式（默认顺序保持原顺序；按群名忽略大小写，空名用显示名；按群号升序；v1.7.10 新增按群名长度；v1.7.14 新增已勾选排前）。 */
    enum class SortMode(val key: String, val label: String) {
        DEFAULT("default", "默认顺序"),
        NAME("name", "按群名"),
        NAME_LEN("name_len", "按群名长度"),
        CODE("code", "按群号"),
        CHECKED("checked", "已勾选排前");

        companion object {
            fun fromKey(raw: String?): SortMode =
                values().firstOrNull { it.key == raw?.trim()?.lowercase(Locale.ROOT) } ?: DEFAULT

            /** 点一次按钮切换到下一种排序（默认 → 按群名 → 按群名长度 → 按群号 → 已勾选排前 → 默认）。 */
            fun next(raw: String?): SortMode {
                val cur = fromKey(raw)
                return when (cur) {
                    DEFAULT -> NAME
                    NAME -> NAME_LEN
                    NAME_LEN -> CODE
                    CODE -> CHECKED
                    CHECKED -> DEFAULT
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

    /** v1.7.11：批量勾选/取消后，是哪个「只看已勾选 / 只看未勾选」开关会把刚操作的这一批群全部藏掉。 */
    enum class EmptyingFilter { NONE, ONLY_CHECKED, ONLY_UNCHECKED }

    /**
     * v1.7.11 修复：批量勾选/取消当前列表后，如果还开着对应的「只看已勾选 / 只看未勾选」，
     * 这一批群会立刻被过滤掉、整个列表变空，看起来像群列表丢了 / 没勾上。
     * 返回会把当前列表清空的过滤开关，由界面自动关掉它并显示结果；返回 [EmptyingFilter.NONE] 表示不用动。
     */
    fun emptyingFilterAfterBatch(
        onlyChecked: Boolean,
        onlyUnchecked: Boolean,
        shown: List<Long>,
        checkedAfter: Set<Long>,
    ): EmptyingFilter {
        if (shown.isEmpty()) return EmptyingFilter.NONE
        if (onlyChecked && shown.none { it in checkedAfter }) return EmptyingFilter.ONLY_CHECKED
        if (onlyUnchecked && shown.all { it in checkedAfter }) return EmptyingFilter.ONLY_UNCHECKED
        return EmptyingFilter.NONE
    }

    fun sort(items: List<GroupFilterItem>, modeKey: String?): List<GroupFilterItem> {
        return when (SortMode.fromKey(modeKey)) {
            SortMode.DEFAULT -> items
            SortMode.NAME -> items.sortedWith(
                compareBy<GroupFilterItem> { it.name.trim().ifEmpty { it.display.trim() }.lowercase(Locale.ROOT) }
                    .thenBy { it.code },
            )
            // v1.7.10：按群名长度（码点数升序，空原群名回退显示名；同长度按群名忽略大小写、再按群号）
            SortMode.NAME_LEN -> items.sortedWith(
                compareBy<GroupFilterItem> {
                    val s = it.name.trim().ifEmpty { it.display.trim() }
                    s.codePointCount(0, s.length)
                }
                    .thenBy { it.name.trim().ifEmpty { it.display.trim() }.lowercase(Locale.ROOT) }
                    .thenBy { it.code },
            )
            SortMode.CODE -> items.sortedBy { it.code }
            // v1.7.14：已勾选排前（已勾选在前、未勾选在后；各自保持原来的相对顺序，稳定排序）
            SortMode.CHECKED -> items.sortedBy { if (it.checked) 0 else 1 }
        }
    }

    /**
     * v1.7.15 修复：群列表最终展示顺序（排序 + 星标置顶）。
     * 非「已勾选排前」模式保持旧行为：先按选定方式排序，再把星标常用群整体置顶；
     * 「已勾选排前」模式下必须先保证已勾选群整体在前（星标只在「已勾选」「未勾选」两组内部各自置顶），
     * 否则一个未勾选的星标群会被星标置顶到所有已勾选群前面，看起来像排序没生效。
     */
    fun orderForDisplay(
        items: List<GroupFilterItem>,
        modeKey: String?,
        favorites: Collection<Long>,
    ): List<GroupFilterItem> {
        val sorted = sort(items, modeKey)
        val ordered = FavoriteGroups.order(sorted, favorites) { it.code }
        if (SortMode.fromKey(modeKey) != SortMode.CHECKED) return ordered
        return ordered.filter { it.checked } + ordered.filter { !it.checked }
    }
}
