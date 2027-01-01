package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtFavoritesTest {

    @Test
    fun parse_andSerialize_roundTrip() {
        assertEquals(emptyList<String>(), ExtFavorites.parse(null))
        assertEquals(emptyList<String>(), ExtFavorites.parse(" \n \n"))
        val items = listOf("sai, blend", "无后缀", "psd")
        val text = ExtFavorites.serialize(items)
        assertEquals(items, ExtFavorites.parse(text))
    }

    @Test
    fun add_trims_dedupesCaseInsensitive_andKeepsNewSpellingAtFront() {
        assertEquals(listOf("sai, blend"), ExtFavorites.add(emptyList(), "  sai, blend  "))
        assertEquals(listOf("PSD", "sai"), ExtFavorites.add(listOf("sai", "psd"), "PSD"))
        assertEquals(listOf("sai"), ExtFavorites.add(listOf("sai"), "   "))
    }

    @Test
    fun add_beyondMax_dropsOldest() {
        val full = (1..ExtFavorites.MAX_COUNT).map { "e$it" }
        val out = ExtFavorites.add(full, "new")
        assertEquals(ExtFavorites.MAX_COUNT, out.size)
        assertEquals("new", out.first())
        assertFalse(out.contains("e${ExtFavorites.MAX_COUNT}"))
    }

    @Test
    fun parse_limitsToMaxCount() {
        val raw = (1..30).joinToString("\n") { "x$it" }
        assertEquals(ExtFavorites.MAX_COUNT, ExtFavorites.parse(raw).size)
    }

    @Test
    fun remove_and_contains_caseInsensitive() {
        val items = listOf("sai, blend", "无后缀")
        assertTrue(ExtFavorites.contains(items, "SAI, BLEND"))
        assertTrue(ExtFavorites.contains(items, "  无后缀 "))
        assertFalse(ExtFavorites.contains(items, "psd"))
        assertFalse(ExtFavorites.contains(items, "  "))
        assertEquals(listOf("无后缀"), ExtFavorites.remove(items, "sai, blend"))
        assertEquals(items, ExtFavorites.remove(items, "不存在"))
    }

    @Test
    fun separateKeysFromKeywordFavorites() {
        // 常用后缀和常用关键词各用各的存储 key，互不覆盖
        assertTrue(ExtFavorites.PREFS_KEY != KeywordFavorites.PREFS_KEY)
        assertEquals(20, ExtFavorites.MAX_COUNT)
        assertEquals(30, KeywordFavorites.MAX_COUNT)
    }
}
