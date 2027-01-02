package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PathFavoritesTest {

    @Test
    fun prefsKey_isDistinctFromOtherFavorites() {
        assertEquals("fav_path_keywords", PathFavorites.PREFS_KEY)
        assertEquals(30, PathFavorites.MAX_COUNT)
        assertTrue(PathFavorites.PREFS_KEY != KeywordFavorites.PREFS_KEY)
        assertTrue(PathFavorites.PREFS_KEY != ExcludeFavorites.PREFS_KEY)
        assertTrue(PathFavorites.PREFS_KEY != ExtFavorites.PREFS_KEY)
        assertTrue(PathFavorites.PREFS_KEY != UploaderFavorites.PREFS_KEY)
    }

    @Test
    fun parse_trimsDedupesCaseInsensitive_andLimitsCount() {
        assertEquals(
            listOf("资料", "2024/高数", "课件"),
            PathFavorites.parse(" 资料 \n\n2024/高数\r\n资料\n2024/高数\n课件\n"),
        )
        assertTrue(PathFavorites.parse(null).isEmpty())
        assertTrue(PathFavorites.parse("  \n ").isEmpty())
        val many = (1..40).joinToString("\n") { "p$it" }
        val out = PathFavorites.parse(many)
        assertEquals(30, out.size)
        assertEquals("p1", out.first())
        assertEquals("p30", out.last())
    }

    @Test
    fun serialize_and_parse_roundTrip() {
        val items = listOf("资料", "2024/高数")
        assertEquals(items, PathFavorites.parse(PathFavorites.serialize(items)))
        assertEquals("", PathFavorites.serialize(emptyList()))
    }

    @Test
    fun add_contains_remove_and_limitWorkLikeKeywordFavorites() {
        var list = PathFavorites.add(emptyList(), "  资料  ")
        assertEquals(listOf("资料"), list)
        assertTrue(PathFavorites.contains(list, " 资料 "))
        list = PathFavorites.add(list, "2024/高数")
        assertEquals(listOf("2024/高数", "资料"), list)
        // 已存在：挪到最前、用新写法，不重复
        list = PathFavorites.add(list, "资料")
        assertEquals(listOf("资料", "2024/高数"), list)
        // 空 / 纯空白忽略
        assertEquals(list, PathFavorites.add(list, "   "))
        assertFalse(PathFavorites.contains(list, ""))
        list = PathFavorites.remove(list, "资料")
        assertEquals(listOf("2024/高数"), list)
        assertEquals(list, PathFavorites.remove(list, "不存在"))
        // 超出上限丢最旧的
        var full = (1..PathFavorites.MAX_COUNT).map { "p$it" }
        full = PathFavorites.add(full, "new")
        assertEquals(PathFavorites.MAX_COUNT, full.size)
        assertEquals("new", full.first())
        assertEquals("p29", full.last())
    }
}
