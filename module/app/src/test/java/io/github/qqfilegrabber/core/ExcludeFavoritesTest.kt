package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExcludeFavoritesTest {

    @Test
    fun key_isSeparateFromKeywordAndExtFavorites() {
        assertEquals("fav_exclude_keywords", ExcludeFavorites.PREFS_KEY)
        assertTrue(ExcludeFavorites.PREFS_KEY != KeywordFavorites.PREFS_KEY)
        assertTrue(ExcludeFavorites.PREFS_KEY != ExtFavorites.PREFS_KEY)
        assertEquals(30, ExcludeFavorites.MAX_COUNT)
    }

    @Test
    fun parse_trimsDedupesDropsBlankAndCapsAt30() {
        assertTrue(ExcludeFavorites.parse(null).isEmpty())
        assertTrue(ExcludeFavorites.parse("  \n\n ").isEmpty())
        assertEquals(listOf("_tmp", "预览", "旧版"), ExcludeFavorites.parse("_tmp\n预览\n_tmp\n\n旧版"))
        val many = (1..45).joinToString("\n") { "w$it" }
        assertEquals(30, ExcludeFavorites.parse(many).size)
        assertEquals("w1", ExcludeFavorites.parse(many).first())
    }

    @Test
    fun add_containsAndRemove_workLikeKeywordFavorites() {
        var items = listOf("预览")
        assertTrue(ExcludeFavorites.contains(items, "预览"))
        assertTrue(ExcludeFavorites.contains(listOf("ABC"), "abc"))
        assertFalse(ExcludeFavorites.contains(items, "旧版"))
        assertFalse(ExcludeFavorites.contains(items, "  "))
        items = ExcludeFavorites.add(items, " 旧版 ")
        // 新加的词排最前（和常用关键词一致）
        assertEquals(listOf("旧版", "预览"), items)
        // 重复添加会挪到最前且不产生重复（忽略大小写）
        assertEquals(listOf("预览", "旧版"), ExcludeFavorites.add(items, "预览"))
        assertEquals(listOf("abc", "旧版", "预览"), ExcludeFavorites.add(ExcludeFavorites.add(items, "ABC"), "abc"))
        // 空词不生效
        assertEquals(items, ExcludeFavorites.add(items, "   "))
        // 删除忽略大小写
        items = ExcludeFavorites.remove(items, "预览")
        assertEquals(listOf("旧版"), items)
        // 超过 30 个挤掉最旧的（最新加的排最前）
        var full = emptyList<String>()
        for (i in 1..32) full = ExcludeFavorites.add(full, "k$i")
        assertEquals(30, full.size)
        assertEquals("k32", full.first())
        assertEquals("k3", full.last())
    }

    @Test
    fun serialize_roundTripsThroughParse() {
        val items = listOf("_tmp", "预览", "旧版")
        assertEquals(items, ExcludeFavorites.parse(ExcludeFavorites.serialize(items)))
    }
}
