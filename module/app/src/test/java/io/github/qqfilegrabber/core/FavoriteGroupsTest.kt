package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteGroupsTest {

    private data class G(val code: Long, val name: String)

    @Test
    fun parse_handlesLinesCommasSpaces_andFiltersInvalid() {
        assertEquals(emptyList<Long>(), FavoriteGroups.parse(null))
        assertEquals(emptyList<Long>(), FavoriteGroups.parse(" "))
        assertEquals(listOf(123L, 456L, 789L), FavoriteGroups.parse("123\n456,789 123 -5 abc 0"))
    }

    @Test
    fun serialize_roundTrip() {
        val items = listOf(1057540028L, 1077074552L)
        assertEquals(items, FavoriteGroups.parse(FavoriteGroups.serialize(items)))
        assertEquals("1057540028\n1077074552", FavoriteGroups.serialize(items))
    }

    @Test
    fun parse_capsAtMaxCount() {
        val raw = (1..150).joinToString("\n") { (100000 + it).toString() }
        assertEquals(FavoriteGroups.MAX_COUNT, FavoriteGroups.parse(raw).size)
    }

    @Test
    fun toggle_addsToFront_andRemovesWhenAlreadyStarred() {
        val a = FavoriteGroups.toggle(emptyList(), 111L)
        assertEquals(listOf(111L), a)
        val b = FavoriteGroups.toggle(a, 222L)
        assertEquals(listOf(222L, 111L), b)
        val c = FavoriteGroups.toggle(b, 111L)
        assertEquals(listOf(222L), c)
        // 非法群号原样返回
        assertEquals(b, FavoriteGroups.toggle(b, 0L))
        assertEquals(b, FavoriteGroups.toggle(b, -1L))
    }

    @Test
    fun toggle_beyondMax_dropsOldest() {
        val full = (1..FavoriteGroups.MAX_COUNT).map { it.toLong() + 1000L }
        val out = FavoriteGroups.toggle(full, 42L)
        assertEquals(FavoriteGroups.MAX_COUNT, out.size)
        assertEquals(42L, out.first())
        assertFalse(out.contains(1000L + FavoriteGroups.MAX_COUNT))
    }

    @Test
    fun contains_checksMembership() {
        val items = listOf(1L, 2L)
        assertTrue(FavoriteGroups.contains(items, 1L))
        assertFalse(FavoriteGroups.contains(items, 3L))
    }

    @Test
    fun order_putsFavoritesFirstKeepingRelativeOrder_doesNotMutate() {
        val list = listOf(G(1, "a"), G(2, "b"), G(3, "c"), G(4, "d"))
        val ordered = FavoriteGroups.order(list, listOf(3L, 1L)) { it.code }
        assertEquals(listOf(1L, 3L, 2L, 4L), ordered.map { it.code }) // 收藏组保持原列表中的先后顺序
        assertEquals(listOf(1L, 2L, 3L, 4L), list.map { it.code })     // 不改原列表
        // 没有收藏：返回同顺序
        assertEquals(list.map { it.code }, FavoriteGroups.order(list, emptyList()) { it.code }.map { it.code })
        // 收藏了列表里不存在的群号：不影响
        assertEquals(list.map { it.code }, FavoriteGroups.order(list, listOf(999L)) { it.code }.map { it.code })
    }
}
