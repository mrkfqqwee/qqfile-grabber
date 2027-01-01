package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickFiltersTest {

    @Test
    fun sizePresets_areCompleteAndCoherent() {
        val list = QuickFilters.SIZE_PRESETS
        assertEquals(5, list.size)
        assertEquals(list.map { it.key }.distinct().size, list.size)
        assertEquals(listOf("all", "small", "medium", "large", "huge"), list.map { it.key })
        // 「不限」两个框都空
        assertEquals("", QuickFilters.sizePreset("all")!!.minMb)
        assertEquals("", QuickFilters.sizePreset("all")!!.maxMb)
        // 标签按输入框含边界写（v1.3.3 修正）：1MB及以下 / 1~10MB / 10~100MB / 100MB及以上
        assertEquals(
            listOf("不限", "1MB及以下", "1~10MB", "10~100MB", "100MB及以上"),
            list.map { it.label },
        )
        assertEquals("", QuickFilters.sizePreset("small")!!.minMb)
        assertEquals("1", QuickFilters.sizePreset("small")!!.maxMb)
        assertEquals("1", QuickFilters.sizePreset("medium")!!.minMb)
        assertEquals("10", QuickFilters.sizePreset("medium")!!.maxMb)
        assertEquals("10", QuickFilters.sizePreset("large")!!.minMb)
        assertEquals("100", QuickFilters.sizePreset("large")!!.maxMb)
        assertEquals("100", QuickFilters.sizePreset("huge")!!.minMb)
        assertEquals("", QuickFilters.sizePreset("huge")!!.maxMb)
        // 标签非空
        assertTrue(list.all { it.label.isNotBlank() })
    }

    @Test
    fun dayPresets_areCompleteAndMapped() {
        val list = QuickFilters.DAY_PRESETS
        assertEquals(5, list.size)
        assertEquals(list.map { it.key }.distinct().size, list.size)
        assertEquals(listOf("all", "7", "30", "90", "365"), list.map { it.key })
        assertEquals("", QuickFilters.dayPreset("all")!!.days)
        assertEquals("7", QuickFilters.dayPreset("7")!!.days)
        assertEquals("30", QuickFilters.dayPreset("30")!!.days)
        assertEquals("90", QuickFilters.dayPreset("90")!!.days)
        assertEquals("365", QuickFilters.dayPreset("365")!!.days)
        assertTrue(list.all { it.label.isNotBlank() })
    }

    @Test
    fun unknownKey_returnsNull() {
        assertNull(QuickFilters.sizePreset("bogus"))
        assertNull(QuickFilters.dayPreset("bogus"))
        assertNull(QuickFilters.sizePreset(""))
        assertNotNull(QuickFilters.sizePreset("large"))
    }
}
