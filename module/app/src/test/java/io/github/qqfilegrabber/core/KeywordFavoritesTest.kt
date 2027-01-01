package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordFavoritesTest {

    @Test
    fun parse_nullOrBlank_isEmpty() {
        assertEquals(emptyList<String>(), KeywordFavorites.parse(null))
        assertEquals(emptyList<String>(), KeywordFavorites.parse(""))
        assertEquals(emptyList<String>(), KeywordFavorites.parse("  \n \r\n "))
    }

    @Test
    fun parse_splitsLines_trims_dedupesCaseInsensitive_keepsFirstSpelling() {
        val raw = " 数学 \n\nroblox\r\n数学\nROBLOX\n答案,讲义  "
        assertEquals(listOf("数学", "roblox", "答案,讲义"), KeywordFavorites.parse(raw))
    }

    @Test
    fun parse_limitsToMaxCount() {
        val raw = (1..40).joinToString("\n") { "k$it" }
        val out = KeywordFavorites.parse(raw)
        assertEquals(KeywordFavorites.MAX_COUNT, out.size)
        assertEquals("k1", out.first())
        assertEquals("k${KeywordFavorites.MAX_COUNT}", out.last())
    }

    @Test
    fun serialize_and_parse_roundTrip() {
        val items = listOf("数学", "英语 讲义", "roblox")
        val text = KeywordFavorites.serialize(items)
        assertEquals("数学\n英语 讲义\nroblox", text)
        assertEquals(items, KeywordFavorites.parse(text))
        assertEquals("", KeywordFavorites.serialize(emptyList()))
        assertEquals(emptyList<String>(), KeywordFavorites.parse(KeywordFavorites.serialize(emptyList())))
    }

    @Test
    fun add_trims_ignoresBlank_andPutsNewestFirst() {
        assertEquals(listOf("数学"), KeywordFavorites.add(emptyList(), "  数学  "))
        assertEquals(listOf("英语", "数学"), KeywordFavorites.add(listOf("数学"), "英语"))
        assertEquals(listOf("数学"), KeywordFavorites.add(listOf("数学"), "   "))
        assertEquals(listOf("数学"), KeywordFavorites.add(listOf("数学"), ""))
    }

    @Test
    fun add_existing_movesToFront_caseInsensitive_andKeepsNewSpelling() {
        assertEquals(listOf("Roblox", "数学"), KeywordFavorites.add(listOf("数学", "roblox"), "Roblox"))
        assertEquals(1, KeywordFavorites.add(listOf("roblox"), "ROBLOX").size)
    }

    @Test
    fun add_beyondMax_dropsOldest() {
        val full = (1..KeywordFavorites.MAX_COUNT).map { "k$it" }
        val out = KeywordFavorites.add(full, "new")
        assertEquals(KeywordFavorites.MAX_COUNT, out.size)
        assertEquals("new", out.first())
        assertFalse(out.contains("k${KeywordFavorites.MAX_COUNT}"))
        assertTrue(out.contains("k1"))
    }

    @Test
    fun add_multiWordKeyword_keptAsSingleEntry() {
        val out = KeywordFavorites.add(emptyList(), "数学 英语,讲义")
        assertEquals(listOf("数学 英语,讲义"), out)
    }

    @Test
    fun remove_and_contains_caseInsensitive() {
        val items = listOf("数学", "Roblox")
        assertTrue(KeywordFavorites.contains(items, "roblox"))
        assertTrue(KeywordFavorites.contains(items, "  数学 "))
        assertFalse(KeywordFavorites.contains(items, "物理"))
        assertFalse(KeywordFavorites.contains(items, "  "))

        assertEquals(listOf("数学"), KeywordFavorites.remove(items, "ROBLOX"))
        assertEquals(items, KeywordFavorites.remove(items, "不存在"))
        assertEquals(items, KeywordFavorites.remove(items, "  "))
    }
}
