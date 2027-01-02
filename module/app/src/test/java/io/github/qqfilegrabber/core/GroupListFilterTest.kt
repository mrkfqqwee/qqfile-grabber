package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupListFilterTest {

    private val items = listOf(
        GroupFilterItem(1001, "Roblox脚本交流群", "Roblox Script", checked = true, starred = false),
        GroupFilterItem(1002, "学习资料分享群", "Study", checked = false, starred = true),
        GroupFilterItem(1003, "游戏开黑群", "Game", checked = true, starred = true),
        GroupFilterItem(1004, "落尘的群", "", checked = false, starred = false),
    )

    private fun codes(list: List<GroupFilterItem>) = list.map { it.code }

    @Test
    fun noFilters_keepsAllInOriginalOrder() {
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(GroupListFilter.filter(items, "")))
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(GroupListFilter.filter(items, "   ")))
    }

    @Test
    fun query_matchesDisplayNameOriginalNameAndCode_ignoringCase() {
        // 显示名包含
        assertEquals(listOf(1003L), codes(GroupListFilter.filter(items, "开黑")))
        // 原群名包含（忽略大小写）
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "study")))
        assertEquals(listOf(1001L), codes(GroupListFilter.filter(items, "SCRIPT")))
        // 群号包含
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "1002")))
        // 首尾空格被忽略
        assertEquals(listOf(1003L), codes(GroupListFilter.filter(items, "  开黑  ")))
        // 原群名为空的群不会被空串误伤，也不会匹配无关词
        assertTrue(GroupListFilter.filter(items, "不存在").isEmpty())
    }

    @Test
    fun onlyChecked_keepsCheckedItemsOnly() {
        assertEquals(listOf(1001L, 1003L), codes(GroupListFilter.filter(items, "", onlyChecked = true)))
    }

    @Test
    fun onlyStarred_keepsStarredItemsOnly() {
        assertEquals(listOf(1002L, 1003L), codes(GroupListFilter.filter(items, "", onlyStarred = true)))
    }

    @Test
    fun combinedFilters_applyTogether() {
        // 已勾选 + 星标 → 只剩既勾选又星标的
        assertEquals(listOf(1003L), codes(GroupListFilter.filter(items, "", onlyChecked = true, onlyStarred = true)))
        // 已勾选 + 搜索词
        assertEquals(listOf(1001L), codes(GroupListFilter.filter(items, "roblox", onlyChecked = true)))
        // 星标 + 搜索词
        assertEquals(listOf(1003L), codes(GroupListFilter.filter(items, "游戏", onlyStarred = true)))
        // 条件互相矛盾时为空
        assertTrue(GroupListFilter.filter(items, "study", onlyChecked = true).isEmpty())
    }

    @Test
    fun emptyInput_returnsEmpty() {
        assertTrue(GroupListFilter.filter(emptyList(), "abc", true, true).isEmpty())
    }

    // ---------- v1.7.3：只看未勾选 / 群列表排序 ----------

    @Test
    fun v173_onlyUnchecked_andSortModes() {
        // 只看未勾选：1002 / 1004
        assertEquals(listOf(1002L, 1004L), codes(GroupListFilter.filter(items, "", onlyUnchecked = true)))
        // 和只看星标叠加：未勾选且星标 → 只有 1002
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "", onlyStarred = true, onlyUnchecked = true)))
        // 和搜索词叠加
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "学习", onlyUnchecked = true)))
        // 只看已勾选 + 只看未勾选互相矛盾 → 空
        assertTrue(GroupListFilter.filter(items, "", onlyChecked = true, onlyUnchecked = true).isEmpty())
        // 默认顺序不变
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(GroupListFilter.sort(items, GroupListFilter.SortMode.DEFAULT.key)))
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(GroupListFilter.sort(items, "bogus")))
        // 按群名（原群名忽略大小写；空原群名回退显示名）：Game → Roblox Script → Study → 落尘的群
        assertEquals(
            listOf(1003L, 1001L, 1002L, 1004L),
            codes(GroupListFilter.sort(items, GroupListFilter.SortMode.NAME.key)),
        )
        // 按群号升序
        assertEquals(
            listOf(1001L, 1002L, 1003L, 1004L),
            codes(GroupListFilter.sort(items, "code")),
        )
        // 排序不改原列表；空列表排序安全
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(items))
        assertTrue(GroupListFilter.sort(emptyList(), "name").isEmpty())
        // 排序循环与非法 key 回退
        assertEquals(GroupListFilter.SortMode.NAME, GroupListFilter.SortMode.next("default"))
        assertEquals(GroupListFilter.SortMode.CODE, GroupListFilter.SortMode.next("name"))
        assertEquals(GroupListFilter.SortMode.DEFAULT, GroupListFilter.SortMode.next("code"))
        assertEquals(GroupListFilter.SortMode.DEFAULT, GroupListFilter.SortMode.fromKey("bogus"))
    }

    // ---------- v1.7.4：勾选变化后是否需要立刻重新过滤 ----------

    @Test
    fun v174_shouldRefreshAfterToggle_coversBothModes() {
        // 「只看已勾选」开着：取消勾选 → 立刻刷新；勾选（不可能是隐藏行被点）→ 不刷新
        assertTrue(GroupListFilter.shouldRefreshAfterToggle(checked = false, onlyChecked = true, onlyUnchecked = false))
        assertTrue(!GroupListFilter.shouldRefreshAfterToggle(checked = true, onlyChecked = true, onlyUnchecked = false))
        // 「只看未勾选」开着：勾选 → 立刻刷新（v1.7.3 漏掉的正是这一半）；取消勾选 → 不刷新
        assertTrue(GroupListFilter.shouldRefreshAfterToggle(checked = true, onlyChecked = false, onlyUnchecked = true))
        assertTrue(!GroupListFilter.shouldRefreshAfterToggle(checked = false, onlyChecked = false, onlyUnchecked = true))
        // 没开过滤：勾选/取消都只更新已选文字，不重排列表
        assertTrue(!GroupListFilter.shouldRefreshAfterToggle(checked = true, onlyChecked = false, onlyUnchecked = false))
        assertTrue(!GroupListFilter.shouldRefreshAfterToggle(checked = false, onlyChecked = false, onlyUnchecked = false))
    }

}
