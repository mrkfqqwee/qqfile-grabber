package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilePrefixAndDirTemplateFavoritesTest {

    @Test
    fun filePrefixFavorites_parseSerializeAddRemoveCapAndKey() {
        assertEquals("fav_file_prefixes", FilePrefixFavorites.PREFS_KEY)
        assertEquals(20, FilePrefixFavorites.MAX_COUNT)
        var list = emptyList<String>()
        list = FilePrefixFavorites.add(list, " 2027_ ")
        assertEquals(listOf("2027_"), list)
        assertTrue(FilePrefixFavorites.contains(list, "2027_"))
        assertFalse(FilePrefixFavorites.contains(list, "  "))
        list = FilePrefixFavorites.add(list, "{群名}_")
        list = FilePrefixFavorites.add(list, "2027_") // 重复忽略
        assertEquals(listOf("2027_", "{群名}_"), list)
        assertEquals(list, FilePrefixFavorites.parse(FilePrefixFavorites.serialize(list)))
        assertEquals(listOf("{群名}_"), FilePrefixFavorites.remove(list, "2027_"))
        var capped = emptyList<String>()
        for (i in 1..FilePrefixFavorites.MAX_COUNT + 2) capped = FilePrefixFavorites.add(capped, "p$i")
        assertEquals(FilePrefixFavorites.MAX_COUNT, capped.size)
        assertEquals("p${FilePrefixFavorites.MAX_COUNT + 2}", capped.first())
        assertFalse(capped.contains("p1"))
    }

    @Test
    fun dirTemplateFavorites_parseSerializeAddRemoveCapAndKey() {
        assertEquals("fav_dir_templates", DirTemplateFavorites.PREFS_KEY)
        assertEquals(20, DirTemplateFavorites.MAX_COUNT)
        var list = emptyList<String>()
        list = DirTemplateFavorites.add(list, " {分类}/{年月} ")
        assertEquals(listOf("{分类}/{年月}"), list)
        list = DirTemplateFavorites.add(list, "{群名}/{上传者}")
        assertEquals(listOf("{群名}/{上传者}", "{分类}/{年月}"), list)
        assertEquals(list, DirTemplateFavorites.parse(DirTemplateFavorites.serialize(list)))
        assertEquals(listOf("{分类}/{年月}"), DirTemplateFavorites.remove(list, "{群名}/{上传者}"))
        var capped = emptyList<String>()
        for (i in 1..DirTemplateFavorites.MAX_COUNT + 3) capped = DirTemplateFavorites.add(capped, "d/$i")
        assertEquals(DirTemplateFavorites.MAX_COUNT, capped.size)
        assertEquals("d/${DirTemplateFavorites.MAX_COUNT + 3}", capped.first())
    }
}
