package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterPresetsTest {

    private fun draft(kw: String, types: Set<FileCategory> = setOf(FileCategory.DOC)) =
        FilterDraft(types = types, keyword = kw, maxResults = "20", sortMode = "size_desc", dedupe = true, concurrency = "4")

    @Test
    fun serializeParse_roundTrip() {
        val list = listOf(
            FilterPreset("数学讲义", draft("数学 讲义", setOf(FileCategory.DOC, FileCategory.IMAGE))),
            FilterPreset("视频", FilterDraft(types = setOf(FileCategory.VIDEO), maxTotalMb = "500")),
        )
        val back = FilterPresets.parse(FilterPresets.serialize(list))
        assertEquals(list, back)
    }

    @Test
    fun upsert_sameNameReplacesAndMovesToFront() {
        var list = listOf(FilterPreset("A", draft("a")), FilterPreset("B", draft("b")))
        list = FilterPresets.upsert(list, FilterPreset("B", draft("b2")))
        assertEquals(listOf("B", "A"), list.map { it.name })
        assertEquals("b2", FilterPresets.find(list, "B")!!.draft.keyword)
        // 空名字忽略
        assertEquals(list, FilterPresets.upsert(list, FilterPreset("   ", draft("x"))))
    }

    @Test
    fun upsert_beyondMaxDropsOldest() {
        var list = emptyList<FilterPreset>()
        for (i in 1..12) list = FilterPresets.upsert(list, FilterPreset("P$i", draft("k$i")))
        assertEquals(FilterPresets.MAX_COUNT, list.size)
        assertEquals("P12", list.first().name)
        assertEquals("P3", list.last().name)   // P1、P2 被挤掉
    }

    @Test
    fun removeAndFind_cleanNames() {
        val list = listOf(FilterPreset("A", draft("a")), FilterPreset("B", draft("b")))
        assertEquals(listOf("B"), FilterPresets.remove(list, "A").map { it.name })
        assertNull(FilterPresets.find(list, "不存在"))
        assertEquals("x y", FilterPresets.cleanName("  x\ny\r "))
        assertEquals(24, FilterPresets.cleanName("很长".repeat(30)).length)
    }

    @Test
    fun parse_toleratesGarbageAndBlank() {
        assertTrue(FilterPresets.parse(null).isEmpty())
        assertTrue(FilterPresets.parse("").isEmpty())
        assertTrue(FilterPresets.parse("   \n  ").isEmpty())
        // 第一条 P 之前的内容被忽略；坏草稿行回退默认；空名字的预设被跳过
        val raw = "junk before header\nP \nkeyword=丢掉\nP 正常\nkeyword=保留\nbadline\nunknown=1\n"
        val list = FilterPresets.parse(raw)
        assertEquals(1, list.size)
        assertEquals("正常", list[0].name)
        assertEquals("保留", list[0].draft.keyword)
        assertEquals(FilterDraft().types, list[0].draft.types)
    }
}
