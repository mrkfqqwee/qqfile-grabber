package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExcludeExtFavoritesTest {

    @Test
    fun prefsKey_isDistinctFromOtherFavorites() {
        assertEquals("fav_exclude_exts", ExcludeExtFavorites.PREFS_KEY)
        assertEquals(20, ExcludeExtFavorites.MAX_COUNT)
        assertTrue(ExcludeExtFavorites.PREFS_KEY != KeywordFavorites.PREFS_KEY)
        assertTrue(ExcludeExtFavorites.PREFS_KEY != ExcludeFavorites.PREFS_KEY)
        assertTrue(ExcludeExtFavorites.PREFS_KEY != ExtFavorites.PREFS_KEY)
        assertTrue(ExcludeExtFavorites.PREFS_KEY != UploaderFavorites.PREFS_KEY)
        assertTrue(ExcludeExtFavorites.PREFS_KEY != PathFavorites.PREFS_KEY)
        assertTrue(ExcludeExtFavorites.PREFS_KEY != ExcludePathFavorites.PREFS_KEY)
        assertTrue(ExcludeExtFavorites.PREFS_KEY != ExcludeUploaderFavorites.PREFS_KEY)
    }

    @Test
    fun parse_trimsDedupesCaseInsensitive_andLimitsCount() {
        assertEquals(
            listOf("png, jpg", "tmp", "bak"),
            ExcludeExtFavorites.parse(" png, jpg \n\ntmp\r\npng, jpg\ntmp\nbak\n"),
        )
        assertTrue(ExcludeExtFavorites.parse(null).isEmpty())
        assertTrue(ExcludeExtFavorites.parse("  \n ").isEmpty())
        val many = (1..40).joinToString("\n") { "x$it" }
        val out = ExcludeExtFavorites.parse(many)
        assertEquals(20, out.size)
        assertEquals("x1", out.first())
        assertEquals("x20", out.last())
    }

    @Test
    fun serialize_and_parse_roundTrip() {
        val items = listOf("png, jpg", "tmp")
        assertEquals(items, ExcludeExtFavorites.parse(ExcludeExtFavorites.serialize(items)))
        assertEquals("", ExcludeExtFavorites.serialize(emptyList()))
    }

    @Test
    fun add_contains_remove_and_limitWorkLikeKeywordFavorites() {
        var list = ExcludeExtFavorites.add(emptyList(), "  png, jpg  ")
        assertEquals(listOf("png, jpg"), list)
        assertTrue(ExcludeExtFavorites.contains(list, " png, jpg "))
        list = ExcludeExtFavorites.add(list, "tmp")
        assertEquals(listOf("tmp", "png, jpg"), list)
        // 已存在：挪到最前、用新写法，不重复
        list = ExcludeExtFavorites.add(list, "png, jpg")
        assertEquals(listOf("png, jpg", "tmp"), list)
        // 空 / 纯空白忽略
        assertEquals(list, ExcludeExtFavorites.add(list, "   "))
        assertFalse(ExcludeExtFavorites.contains(list, ""))
        list = ExcludeExtFavorites.remove(list, "png, jpg")
        assertEquals(listOf("tmp"), list)
        assertEquals(list, ExcludeExtFavorites.remove(list, "不存在"))
        // 超出上限丢最旧的
        var full = (1..ExcludeExtFavorites.MAX_COUNT).map { "x$it" }
        full = ExcludeExtFavorites.add(full, "new")
        assertEquals(ExcludeExtFavorites.MAX_COUNT, full.size)
        assertEquals("new", full.first())
        assertEquals("x19", full.last())
    }
}
