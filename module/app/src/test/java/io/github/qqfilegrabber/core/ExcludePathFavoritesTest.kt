package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExcludePathFavoritesTest {

    @Test
    fun prefsKey_isDistinctFromOtherFavorites() {
        assertEquals("fav_exclude_paths", ExcludePathFavorites.PREFS_KEY)
        assertEquals(30, ExcludePathFavorites.MAX_COUNT)
        assertTrue(ExcludePathFavorites.PREFS_KEY != KeywordFavorites.PREFS_KEY)
        assertTrue(ExcludePathFavorites.PREFS_KEY != ExcludeFavorites.PREFS_KEY)
        assertTrue(ExcludePathFavorites.PREFS_KEY != ExtFavorites.PREFS_KEY)
        assertTrue(ExcludePathFavorites.PREFS_KEY != UploaderFavorites.PREFS_KEY)
        assertTrue(ExcludePathFavorites.PREFS_KEY != PathFavorites.PREFS_KEY)
        assertTrue(ExcludePathFavorites.PREFS_KEY != ExcludeExtFavorites.PREFS_KEY)
        assertTrue(ExcludePathFavorites.PREFS_KEY != ExcludeUploaderFavorites.PREFS_KEY)
    }

    @Test
    fun parse_trimsDedupesCaseInsensitive_andLimitsCount() {
        assertEquals(
            listOf("旧版", "备份/2024", "资料"),
            ExcludePathFavorites.parse(" 旧版 \n\n备份/2024\r\n旧版\n备份/2024\n资料\n"),
        )
        assertTrue(ExcludePathFavorites.parse(null).isEmpty())
        assertTrue(ExcludePathFavorites.parse("  \n ").isEmpty())
        val many = (1..40).joinToString("\n") { "x$it" }
        val out = ExcludePathFavorites.parse(many)
        assertEquals(30, out.size)
        assertEquals("x1", out.first())
        assertEquals("x30", out.last())
    }

    @Test
    fun serialize_and_parse_roundTrip() {
        val items = listOf("旧版", "备份/2024")
        assertEquals(items, ExcludePathFavorites.parse(ExcludePathFavorites.serialize(items)))
        assertEquals("", ExcludePathFavorites.serialize(emptyList()))
    }

    @Test
    fun add_contains_remove_and_limitWorkLikeKeywordFavorites() {
        var list = ExcludePathFavorites.add(emptyList(), "  旧版  ")
        assertEquals(listOf("旧版"), list)
        assertTrue(ExcludePathFavorites.contains(list, " 旧版 "))
        list = ExcludePathFavorites.add(list, "备份/2024")
        assertEquals(listOf("备份/2024", "旧版"), list)
        // 已存在：挪到最前、用新写法，不重复
        list = ExcludePathFavorites.add(list, "旧版")
        assertEquals(listOf("旧版", "备份/2024"), list)
        // 空 / 纯空白忽略
        assertEquals(list, ExcludePathFavorites.add(list, "   "))
        assertFalse(ExcludePathFavorites.contains(list, ""))
        list = ExcludePathFavorites.remove(list, "旧版")
        assertEquals(listOf("备份/2024"), list)
        assertEquals(list, ExcludePathFavorites.remove(list, "不存在"))
        // 超出上限丢最旧的
        var full = (1..ExcludePathFavorites.MAX_COUNT).map { "x$it" }
        full = ExcludePathFavorites.add(full, "new")
        assertEquals(ExcludePathFavorites.MAX_COUNT, full.size)
        assertEquals("new", full.first())
        assertEquals("x29", full.last())
    }
}
