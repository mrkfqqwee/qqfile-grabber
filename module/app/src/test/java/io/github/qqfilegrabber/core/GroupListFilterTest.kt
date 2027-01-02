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
        assertEquals(GroupListFilter.SortMode.NAME_LEN, GroupListFilter.SortMode.next("name"))
        assertEquals(GroupListFilter.SortMode.CODE, GroupListFilter.SortMode.next("name_len"))
        assertEquals(GroupListFilter.SortMode.CHECKED, GroupListFilter.SortMode.next("code"))
        assertEquals(GroupListFilter.SortMode.DEFAULT, GroupListFilter.SortMode.next("checked"))
        assertEquals(GroupListFilter.SortMode.DEFAULT, GroupListFilter.SortMode.fromKey("bogus"))
        assertEquals(GroupListFilter.SortMode.CHECKED, GroupListFilter.SortMode.fromKey(" CHECKED "))
        assertEquals("已勾选排前", GroupListFilter.SortMode.CHECKED.label)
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

    // ---------- v1.7.8：群搜索 -排除词 / 取消当前列表勾选 ----------

    @Test
    fun v178_queryExcludeTokens() {
        // 「群 -游戏」：包含「群」的群剔除群名/原群名/群号含「游戏」的
        assertEquals(listOf(1001L, 1002L, 1004L), codes(GroupListFilter.filter(items, "群 -游戏")))
        // 多词全部命中 + 排除：正向词 群、学习 都要命中，再排除 游戏
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "群 学习 -游戏")))
        // 只写排除词：排除群名/原群名含「学习」的
        assertEquals(listOf(1001L, 1003L, 1004L), codes(GroupListFilter.filter(items, "-学习")))
        // 按群号排除
        assertEquals(listOf(1001L, 1002L, 1004L), codes(GroupListFilter.filter(items, "-1003")))
        // 全角空格分隔也认
        assertEquals(listOf(1001L, 1003L, 1004L), codes(GroupListFilter.filter(items, "群\u3000-学习")))
        // 正向词命中原群名（忽略大小写）再排除
        assertEquals(emptyList<Long>(), codes(GroupListFilter.filter(items, "roblox -script")))
        assertEquals(listOf(1001L), codes(GroupListFilter.filter(items, "roblox -study")))
        // 没写 -排除词 的单空格整串仍能命中；v1.7.9 起统一按空格拆词全部命中（见 v179 用例）
        assertEquals(listOf(1001L), codes(GroupListFilter.filter(items, "Roblox Script")))
    }

    // ---------- v1.7.9：群搜索无排除词时也多词全部命中（与搜索框提示一致） ----------

    @Test
    fun v179_searchTokens_withoutNegative_requireAllPositives() {
        // 多词全部命中：群 + 学习 → 只有 1002
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "群 学习")))
        // 连续多个空格 / 全角空格 / 制表符都按分隔符处理，不要求整串连续
        assertEquals(listOf(1001L), codes(GroupListFilter.filter(items, "Roblox  Script")))
        assertEquals(listOf(1001L), codes(GroupListFilter.filter(items, "roblox\u3000SCRIPT")))
        assertEquals(listOf(1003L), codes(GroupListFilter.filter(items, "群\t游戏")))
        // 正向词命中原群名（忽略大小写）
        assertEquals(listOf(1001L), codes(GroupListFilter.filter(items, "roblox script")))
        // 任一词不命中原先整串也不会命中 → 空
        assertTrue(GroupListFilter.filter(items, "群 不存在").isEmpty())
        // 单 token 行为不变
        assertEquals(listOf(1004L), codes(GroupListFilter.filter(items, "落尘")))
    }

    @Test
    fun v178_unselectShown_onlyRemovesShownCodes() {
        val checked = mutableSetOf(1001L, 1002L, 1003L, 1004L)
        val n = GroupListFilter.unselectShown(checked, listOf(1001L, 1003L, 9999L))
        assertEquals(2, n)
        assertEquals(setOf(1002L, 1004L), checked)
        // 再取消同一批：已经不在勾选里，不重复计数
        assertEquals(0, GroupListFilter.unselectShown(checked, listOf(1001L, 1003L)))
        // 空列表不动勾选
        assertEquals(0, GroupListFilter.unselectShown(checked, emptyList()))
        assertEquals(setOf(1002L, 1004L), checked)
    }

    // ---------- v1.7.10：只勾选当前列表 / 按群名长度排序 ----------

    @Test
    fun v1710_selectOnlyShown_replacesOtherChecks() {
        val checked = mutableSetOf(1001L, 1004L, 9999L)
        // 当前列表显示 1002 / 1003（重复写也不影响）：清掉不在列表里的 1001/1004/9999（3 个），只留 1002/1003
        val removed = GroupListFilter.selectOnlyShown(checked, listOf(1002L, 1003L, 1002L))
        assertEquals(3, removed)
        assertEquals(setOf(1002L, 1003L), checked)
        // 再对同一列表执行：没有可清掉的，结果不变、不重复计数
        assertEquals(0, GroupListFilter.selectOnlyShown(checked, listOf(1002L, 1003L)))
        assertEquals(setOf(1002L, 1003L), checked)
        // 空列表：清空所有勾选
        assertEquals(2, GroupListFilter.selectOnlyShown(checked, emptyList()))
        assertTrue(checked.isEmpty())
    }

    @Test
    fun v1710_sortByNameLen_thenNameThenCode() {
        // 原群名长度：Game=4、Study=5、Roblox Script=13；1004 原群名为空回退显示名「落尘的群」=4 字
        // 同长度按群名忽略大小写升序：game < 落尘的群
        assertEquals(
            listOf(1003L, 1004L, 1002L, 1001L),
            codes(GroupListFilter.sort(items, GroupListFilter.SortMode.NAME_LEN.key)),
        )
        assertEquals(GroupListFilter.SortMode.NAME_LEN, GroupListFilter.SortMode.fromKey(" NAME_LEN "))
        assertEquals("按群名长度", GroupListFilter.SortMode.NAME_LEN.label)
    }

    // ---------- v1.7.11：批量操作后自动关掉会把列表清空的「只看已勾选 / 只看未勾选」 ----------

    @Test
    fun v1711_emptyingFilterAfterBatch_onlyCheckedWhenAllShownUnchecked() {
        val shown = listOf(1002L, 1004L)
        // 「只看已勾选」下把当前列表全部取消勾选 → 列表会变空，要自动关掉「只看已勾选」
        assertEquals(
            GroupListFilter.EmptyingFilter.ONLY_CHECKED,
            GroupListFilter.emptyingFilterAfterBatch(true, false, shown, emptySet()),
        )
        // 还留着一个勾选（或别的列表外勾选不影响）→ 当前列表不为空，不用动过滤
        assertEquals(
            GroupListFilter.EmptyingFilter.NONE,
            GroupListFilter.emptyingFilterAfterBatch(true, false, shown, setOf(1002L, 9999L)),
        )
        // 没开「只看已勾选」时全取消也不自动关任何东西
        assertEquals(
            GroupListFilter.EmptyingFilter.NONE,
            GroupListFilter.emptyingFilterAfterBatch(false, false, shown, emptySet()),
        )
    }

    @Test
    fun v1711_emptyingFilterAfterBatch_onlyUncheckedWhenAllShownChecked() {
        val shown = listOf(1001L, 1003L)
        // 「只看未勾选」下把当前列表全部勾上 → 列表会变空，要自动关掉「只看未勾选」
        assertEquals(
            GroupListFilter.EmptyingFilter.ONLY_UNCHECKED,
            GroupListFilter.emptyingFilterAfterBatch(false, true, shown, shown.toSet() + 9999L),
        )
        // 只勾上一部分 → 剩下的未勾选群还在列表里，不用动
        assertEquals(
            GroupListFilter.EmptyingFilter.NONE,
            GroupListFilter.emptyingFilterAfterBatch(false, true, shown, setOf(1001L)),
        )
        // 没开「只看未勾选」时全勾上也不自动关任何东西
        assertEquals(
            GroupListFilter.EmptyingFilter.NONE,
            GroupListFilter.emptyingFilterAfterBatch(false, false, shown, shown.toSet()),
        )
    }

    @Test
    fun v1711_emptyingFilterAfterBatch_emptyShownKeepsFilter() {
        // 当前列表本来就是空的（比如先被搜索/过滤筛没）：批量操作会走空列表提示，不该顺手改用户开着的过滤
        assertEquals(
            GroupListFilter.EmptyingFilter.NONE,
            GroupListFilter.emptyingFilterAfterBatch(true, false, emptyList(), emptySet()),
        )
        assertEquals(
            GroupListFilter.EmptyingFilter.NONE,
            GroupListFilter.emptyingFilterAfterBatch(false, true, emptyList(), emptySet()),
        )
    }

    @Test
    fun v1711_batchOpsThatTriggerDropping() {
        // 全选 / 只勾选当前列表：当前列表全变成已勾选 → 「只看未勾选」要自动关
        val onlyUncheckedShown = listOf(1002L, 1004L)
        val checked = mutableSetOf(1001L)
        checked.addAll(onlyUncheckedShown)
        assertEquals(
            GroupListFilter.EmptyingFilter.ONLY_UNCHECKED,
            GroupListFilter.emptyingFilterAfterBatch(false, true, onlyUncheckedShown, checked),
        )
        // 取消勾选当前列表：当前列表全变成未勾选 → 「只看已勾选」要自动关
        val onlyCheckedShown = listOf(1001L, 1003L)
        val checked2 = mutableSetOf(1001L, 1003L)
        GroupListFilter.unselectShown(checked2, onlyCheckedShown)
        assertEquals(
            GroupListFilter.EmptyingFilter.ONLY_CHECKED,
            GroupListFilter.emptyingFilterAfterBatch(true, false, onlyCheckedShown, checked2),
        )
    }

    @Test
    fun v1712_retainOnlyShown_removesOutsideAndNeverAdds() {
        val checked = mutableSetOf(1001L, 1002L, 1003L, 9999L)
        val removed = GroupListFilter.retainOnlyShown(checked, listOf(1001L, 1002L))
        assertEquals(2, removed)
        assertEquals(setOf(1001L, 1002L), checked)
        // 列表里原本没勾的群不会被顺手勾上
        val removed2 = GroupListFilter.retainOnlyShown(checked, listOf(1001L, 1002L, 8888L))
        assertEquals(0, removed2)
        assertEquals(setOf(1001L, 1002L), checked)
        // 空列表 → 清掉全部勾选
        val all = mutableSetOf(1L, 2L)
        assertEquals(2, GroupListFilter.retainOnlyShown(all, emptyList()))
        assertTrue(all.isEmpty())
        // 重复显示的群号也只算保留一次
        val dup = mutableSetOf(1001L, 1002L, 1003L)
        assertEquals(1, GroupListFilter.retainOnlyShown(dup, listOf(1001L, 1001L, 1002L)))
        assertEquals(setOf(1001L, 1002L), dup)
    }

    @Test
    fun v1712_addAll_keepsExistingAndCountsOnlyNew() {
        val checked = mutableSetOf(1001L, 1003L)
        val added = GroupListFilter.addAll(checked, listOf(1001L, 1002L, 1003L, 1004L, 1002L))
        assertEquals(2, added)
        assertEquals(setOf(1001L, 1002L, 1003L, 1004L), checked)
        // 已经全勾上 → 新增 0
        assertEquals(0, GroupListFilter.addAll(checked, listOf(1001L, 1002L, 1003L, 1004L)))
        assertEquals(setOf(1001L, 1002L, 1003L, 1004L), checked)
        // 空星标列表 → 0、不改动
        val before = checked.toSet()
        assertEquals(0, GroupListFilter.addAll(checked, emptyList()))
        assertEquals(before, checked)
    }

    // ---------- v1.7.14：群列表排序新增「已勾选排前」 ----------

    @Test
    fun v1714_sortCheckedFirst_isStableWithinGroups() {
        // 已勾选 1001、1003 在前（保持原顺序）；未勾选 1002（星标）、1004 在后（保持原顺序）
        assertEquals(
            listOf(1001L, 1003L, 1002L, 1004L),
            codes(GroupListFilter.sort(items, GroupListFilter.SortMode.CHECKED.key)),
        )
        // 全都没勾 / 全都勾：等于原顺序
        val none = items.map { it.copy(checked = false) }
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(GroupListFilter.sort(none, "checked")))
        val all = items.map { it.copy(checked = true) }
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(GroupListFilter.sort(all, "checked")))
        // 和过滤叠加：只看未勾选 + 已勾选排前 = 仍未勾选的原顺序
        val shown = GroupListFilter.filter(items, "", onlyUnchecked = true)
        assertEquals(listOf(1002L, 1004L), codes(GroupListFilter.sort(shown, "checked")))
        // 不改原列表；空列表安全
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(items))
        assertTrue(GroupListFilter.sort(emptyList(), "checked").isEmpty())
    }

    // ---------- v1.7.15：星标置顶与「已勾选排前」组合修复 ----------

    @Test
    fun v1715_orderForDisplay_checkedFirstOverridesStarPin() {
        // items 里 1002 是「未勾选的星标群」、1003 是「已勾选的星标群」、1001 是已勾选未星标、1004 未勾选未星标
        val favs = listOf(1002L, 1003L)
        // 已勾选排前：已勾选整体在前（组内星标 1003 在 1001 前），未勾选整体在后（组内星标 1002 在 1004 前）
        assertEquals(
            listOf(1003L, 1001L, 1002L, 1004L),
            codes(GroupListFilter.orderForDisplay(items, GroupListFilter.SortMode.CHECKED.key, favs)),
        )
        // 旧行为兼容：非「已勾选排前」仍保持星标整体置顶，再按选定方式排序
        assertEquals(
            listOf(1002L, 1003L, 1001L, 1004L),
            codes(GroupListFilter.orderForDisplay(items, GroupListFilter.SortMode.CODE.key, favs)),
        )
        // 没有星标：和纯 sort 完全一致
        assertEquals(
            codes(GroupListFilter.sort(items, "checked")),
            codes(GroupListFilter.orderForDisplay(items, "checked", emptyList())),
        )
        // 不改原列表；空列表安全
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(items))
        assertTrue(GroupListFilter.orderForDisplay(emptyList(), "checked", favs).isEmpty())
    }

// ---------- v1.7.16：群列表搜索字段前缀 code: / name: ----------

    @Test
    fun v1716_fieldPrefixes_codeAndNameOnlySearchTheirField() {
        // code: / 群号: 只搜群号
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "code:1002")))
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(GroupListFilter.filter(items, "群号:100"))) // 4 个群号都含 100
        assertEquals(listOf(1003L), codes(GroupListFilter.filter(items, "群号：1003")))
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "  CODE：1002  ")))
        // name: / 群名: 只搜群名（显示名或原群名），不搜群号
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "name:study")))
        assertEquals(listOf(1001L), codes(GroupListFilter.filter(items, "name:Roblox")))
        assertEquals(listOf(1004L), codes(GroupListFilter.filter(items, "群名:落尘")))
        assertTrue(GroupListFilter.filter(items, "code:学习").isEmpty())
        assertTrue(GroupListFilter.filter(items, "name:1002").isEmpty())
        // 组合：多个词全部命中；- 前缀字段可排除；和只看星标等开关叠加
        assertEquals(listOf(1001L, 1002L, 1004L), codes(GroupListFilter.filter(items, "name:群 -code:1003")))
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "name:群 -code:1003", onlyStarred = true)))
        assertEquals(listOf(1001L), codes(GroupListFilter.filter(items, "name:群 -code:1003 -name:分享", onlyChecked = true)))
        // 认识的前缀但值为空：忽略；全部忽略时等价没搜
        assertEquals(codes(items), codes(GroupListFilter.filter(items, "code:  name:")))
        // 不认识的 xxx:yyy 仍按普通词走全字段匹配
        val custom = listOf(
            GroupFilterItem(1L, "foo:bar群", "", false, false),
            GroupFilterItem(2L, "普通群", "foo:bar原群名", false, false),
            GroupFilterItem(3L, "无关群", "Other", false, false),
        )
        assertEquals(listOf(1L, 2L), codes(GroupListFilter.filter(custom, "foo:bar")))
    }

    @Test
    fun v1717_loneHyphenTokenIgnored() {
        // 只写一个减号：忽略，等价空搜索（不能当字面量「-」把群全筛掉）
        assertEquals(listOf(1001L, 1002L, 1003L, 1004L), codes(GroupListFilter.filter(items, "-")))
        // 末尾多打一个减号不影响前面的正向词
        assertEquals(listOf(1002L), codes(GroupListFilter.filter(items, "学习 -")))
        // 和排除词、字段前缀一起：多余减号忽略，其余规则照常
        assertEquals(listOf(1001L, 1002L, 1004L), codes(GroupListFilter.filter(items, "name:群 -code:1003 -")))
    }
}
