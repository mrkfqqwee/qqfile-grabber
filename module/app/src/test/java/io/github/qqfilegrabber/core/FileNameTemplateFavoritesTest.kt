package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNameTemplateFavoritesTest {

    @Test
    fun parseDedupeAndCap() {
        assertTrue(FileNameTemplateFavorites.parse(null).isEmpty())
        val parsed = FileNameTemplateFavorites.parse("{序号}_{原名}\n{序号}_{原名}\n {日期}_{上传者}_{原名} ")
        assertEquals(listOf("{序号}_{原名}", "{日期}_{上传者}_{原名}"), parsed)
        val many = (1..FileNameTemplateFavorites.MAX_COUNT + 4).joinToString("\n") { "{序号}_$it" }
        assertEquals(FileNameTemplateFavorites.MAX_COUNT, FileNameTemplateFavorites.parse(many).size)
        assertEquals("fav_file_name_templates", FileNameTemplateFavorites.PREFS_KEY)
        assertEquals(20, FileNameTemplateFavorites.MAX_COUNT)
    }

    @Test
    fun addContainsRemove_andCapDropsOldest() {
        var list = emptyList<String>()
        list = FileNameTemplateFavorites.add(list, " {序号}_{原名} ")
        assertEquals(listOf("{序号}_{原名}"), list)
        assertTrue(FileNameTemplateFavorites.contains(list, "{序号}_{原名}"))
        assertFalse(FileNameTemplateFavorites.contains(list, "  "))
        list = FileNameTemplateFavorites.add(list, "{群名}_{原名}")
        list = FileNameTemplateFavorites.add(list, "{序号}_{原名}")
        assertEquals(listOf("{序号}_{原名}", "{群名}_{原名}"), list)
        var capped = emptyList<String>()
        for (i in 1..FileNameTemplateFavorites.MAX_COUNT + 2) capped = FileNameTemplateFavorites.add(capped, "tpl$i")
        assertEquals(FileNameTemplateFavorites.MAX_COUNT, capped.size)
        assertEquals("tpl${FileNameTemplateFavorites.MAX_COUNT + 2}", capped.first())
        assertFalse(capped.contains("tpl1"))
        assertEquals(listOf("{群名}_{原名}"), FileNameTemplateFavorites.remove(list, "{序号}_{原名}"))
        assertEquals(list, FileNameTemplateFavorites.parse(FileNameTemplateFavorites.serialize(list)))
    }
}
