package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExcludeUploaderFavoritesTest {

    @Test
    fun prefsKey_isDistinctFromOtherFavorites() {
        assertEquals("fav_exclude_uploaders", ExcludeUploaderFavorites.PREFS_KEY)
        assertEquals(30, ExcludeUploaderFavorites.MAX_COUNT)
        assertTrue(ExcludeUploaderFavorites.PREFS_KEY != KeywordFavorites.PREFS_KEY)
        assertTrue(ExcludeUploaderFavorites.PREFS_KEY != ExcludeFavorites.PREFS_KEY)
        assertTrue(ExcludeUploaderFavorites.PREFS_KEY != ExtFavorites.PREFS_KEY)
        assertTrue(ExcludeUploaderFavorites.PREFS_KEY != UploaderFavorites.PREFS_KEY)
        assertTrue(ExcludeUploaderFavorites.PREFS_KEY != PathFavorites.PREFS_KEY)
        assertTrue(ExcludeUploaderFavorites.PREFS_KEY != ExcludeExtFavorites.PREFS_KEY)
        assertTrue(ExcludeUploaderFavorites.PREFS_KEY != ExcludePathFavorites.PREFS_KEY)
    }

    @Test
    fun parse_trimsDedupesCaseInsensitive_andLimitsCount() {
        assertEquals(
            listOf("广告号", "搬运", "机器人"),
            ExcludeUploaderFavorites.parse(" 广告号 \n\n搬运\r\n广告号\n搬运\n机器人\n"),
        )
        assertTrue(ExcludeUploaderFavorites.parse(null).isEmpty())
        assertTrue(ExcludeUploaderFavorites.parse("  \n ").isEmpty())
        val many = (1..40).joinToString("\n") { "x$it" }
        val out = ExcludeUploaderFavorites.parse(many)
        assertEquals(30, out.size)
        assertEquals("x1", out.first())
        assertEquals("x30", out.last())
    }

    @Test
    fun serialize_and_parse_roundTrip() {
        val items = listOf("广告号", "搬运")
        assertEquals(items, ExcludeUploaderFavorites.parse(ExcludeUploaderFavorites.serialize(items)))
        assertEquals("", ExcludeUploaderFavorites.serialize(emptyList()))
    }

    @Test
    fun add_contains_remove_and_limitWorkLikeKeywordFavorites() {
        var list = ExcludeUploaderFavorites.add(emptyList(), "  广告号  ")
        assertEquals(listOf("广告号"), list)
        assertTrue(ExcludeUploaderFavorites.contains(list, " 广告号 "))
        list = ExcludeUploaderFavorites.add(list, "搬运")
        assertEquals(listOf("搬运", "广告号"), list)
        // 已存在：挪到最前、用新写法，不重复
        list = ExcludeUploaderFavorites.add(list, "广告号")
        assertEquals(listOf("广告号", "搬运"), list)
        // 空 / 纯空白忽略
        assertEquals(list, ExcludeUploaderFavorites.add(list, "   "))
        assertFalse(ExcludeUploaderFavorites.contains(list, ""))
        list = ExcludeUploaderFavorites.remove(list, "广告号")
        assertEquals(listOf("搬运"), list)
        assertEquals(list, ExcludeUploaderFavorites.remove(list, "不存在"))
        // 超出上限丢最旧的
        var full = (1..ExcludeUploaderFavorites.MAX_COUNT).map { "x$it" }
        full = ExcludeUploaderFavorites.add(full, "new")
        assertEquals(ExcludeUploaderFavorites.MAX_COUNT, full.size)
        assertEquals("new", full.first())
        assertEquals("x29", full.last())
    }
}
