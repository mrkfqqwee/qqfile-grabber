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
}
