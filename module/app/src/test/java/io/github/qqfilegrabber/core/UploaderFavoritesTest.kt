package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UploaderFavoritesTest {

    @Test
    fun prefsKey_isDistinctFromOtherFavorites() {
        assertEquals("fav_uploaders", UploaderFavorites.PREFS_KEY)
        assertEquals(30, UploaderFavorites.MAX_COUNT)
        assertTrue(UploaderFavorites.PREFS_KEY != KeywordFavorites.PREFS_KEY)
        assertTrue(UploaderFavorites.PREFS_KEY != ExcludeFavorites.PREFS_KEY)
        assertTrue(UploaderFavorites.PREFS_KEY != ExtFavorites.PREFS_KEY)
    }

    @Test
    fun parse_trimsDedupesCaseInsensitive_andLimitsCount() {
        assertEquals(listOf("张三", "Teacher Li", "老师"), UploaderFavorites.parse(" 张三 \n\nTeacher Li\r\n张三\nteacher li\n老师\n"))
        assertTrue(UploaderFavorites.parse(null).isEmpty())
        assertTrue(UploaderFavorites.parse("  \n ").isEmpty())
        val many = (1..40).joinToString("\n") { "u$it" }
        val out = UploaderFavorites.parse(many)
        assertEquals(30, out.size)
        assertEquals("u1", out.first())
        assertEquals("u30", out.last())
    }

    @Test
    fun serialize_and_parse_roundTrip() {
        val items = listOf("张三", "Teacher Li")
        assertEquals(items, UploaderFavorites.parse(UploaderFavorites.serialize(items)))
        assertEquals("", UploaderFavorites.serialize(emptyList()))
    }

    @Test
    fun add_contains_remove_workLikeKeywordFavorites() {
        var list = UploaderFavorites.add(emptyList(), "  张三  ")
        assertEquals(listOf("张三"), list)
        assertTrue(UploaderFavorites.contains(list, " 张三 "))
        list = UploaderFavorites.add(list, "teacher")
        assertEquals(listOf("teacher", "张三"), list)
        // 已存在：挪到最前、用新写法，不重复
        list = UploaderFavorites.add(list, "张三")
        assertEquals(listOf("张三", "teacher"), list)
        // 空 / 纯空白忽略
        assertEquals(list, UploaderFavorites.add(list, "   "))
        assertFalse(UploaderFavorites.contains(list, ""))
        list = UploaderFavorites.remove(list, "张三")
        assertEquals(listOf("teacher"), list)
        assertEquals(list, UploaderFavorites.remove(list, "不存在"))
    }

    @Test
    fun add_beyondMax_dropsOldest() {
        var list = (1..UploaderFavorites.MAX_COUNT).map { "u$it" }
        list = UploaderFavorites.add(list, "new")
        assertEquals(UploaderFavorites.MAX_COUNT, list.size)
        assertEquals("new", list.first())
        assertEquals("u29", list.last())
    }
}
