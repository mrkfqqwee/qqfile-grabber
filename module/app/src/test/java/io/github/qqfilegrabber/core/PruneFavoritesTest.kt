package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PruneFavoritesTest {

    @Test
    fun parseDedupeAndCap() {
        assertTrue(PruneFavorites.parse(null).isEmpty())
        assertTrue(PruneFavorites.parse("  \n ").isEmpty())
        val parsed = PruneFavorites.parse("旧版\n旧版\n 备份/2024 \r\n\n存档")
        assertEquals(listOf("旧版", "备份/2024", "存档"), parsed)
        assertTrue(PruneFavorites.parse("旧版\n旧版\n 备份/2024 \r\n\n存档").size == 3)
        val many = (1..PruneFavorites.MAX_COUNT + 5).joinToString("\n") { "词$it" }
        assertEquals(PruneFavorites.MAX_COUNT, PruneFavorites.parse(many).size)
        // key 独立，不和其它常用收藏冲突
        assertEquals("fav_prune_keywords", PruneFavorites.PREFS_KEY)
        assertEquals(30, PruneFavorites.MAX_COUNT)
    }

    @Test
    fun addContainsRemove_andCapDropsOldest() {
        var list = emptyList<String>()
        list = PruneFavorites.add(list, " 旧版 ")
        assertEquals(listOf("旧版"), list)
        assertTrue(PruneFavorites.contains(list, "旧版"))
        assertTrue(PruneFavorites.contains(list, " 旧版 "))
        assertFalse(PruneFavorites.contains(list, ""))
        // 重复添加会移到最前，不增加数量
        list = PruneFavorites.add(list, "存档")
        list = PruneFavorites.add(list, "旧版")
        assertEquals(listOf("旧版", "存档"), list)
        // 超过上限丢最旧的
        var capped = emptyList<String>()
        for (i in 1..PruneFavorites.MAX_COUNT + 3) capped = PruneFavorites.add(capped, "w$i")
        assertEquals(PruneFavorites.MAX_COUNT, capped.size)
        assertEquals("w${PruneFavorites.MAX_COUNT + 3}", capped.first())
        assertFalse(capped.contains("w1"))
        // 删除
        assertEquals(listOf("存档"), PruneFavorites.remove(list, "旧版"))
        assertEquals(list, PruneFavorites.remove(list, "不存在"))
        // 序列化往返
        assertEquals(list, PruneFavorites.parse(PruneFavorites.serialize(list)))
    }
}
