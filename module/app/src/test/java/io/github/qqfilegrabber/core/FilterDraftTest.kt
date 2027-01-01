package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterDraftTest {

    private val sample = FilterDraft(
        types = setOf(FileCategory.DOC, FileCategory.IMAGE),
        customExts = "sai, blend",
        noExt = true,
        excludeExts = "png, zip",
        keyword = "数学 答案=1",
        excludeKeyword = "草稿",
        pathKeyword = "资料 2024",
        uploaderKeyword = "张三",
        minMb = "0.5",
        maxMb = "200",
        days = "30",
        recursive = false,
    )

    @Test
    fun encodeDecode_roundTrip() {
        assertEquals(sample, FilterDraft.decode(sample.encode()))
    }

    @Test
    fun default_roundTrip_and_emptyInputs() {
        assertEquals(FilterDraft(), FilterDraft.decode(FilterDraft().encode()))
        assertEquals(FilterDraft(), FilterDraft.decode(null))
        assertEquals(FilterDraft(), FilterDraft.decode(""))
        assertEquals(FilterDraft(), FilterDraft.decode("   \n  \n"))
        // 默认草稿 = 全类型勾选、递归开、其它全空
        assertEquals(FileCategory.values().toSet(), FilterDraft().types)
        assertTrue(FilterDraft().recursive)
        assertFalse(FilterDraft().noExt)
    }

    @Test
    fun decode_ignoresGarbageLines_andUnknownKeys() {
        val raw = "garbage-no-equals\n=onlyvalue\nunknownKey=1\n\n  \nkeyword=讲义\nnotAKey\n"
        val d = FilterDraft.decode(raw)
        assertEquals("讲义", d.keyword)
        assertEquals(FilterDraft().types, d.types)
        assertEquals(FilterDraft().recursive, d.recursive)
    }

    @Test
    fun decode_types_handlesKeysInvalidAndEmpty() {
        assertEquals(setOf(FileCategory.DOC, FileCategory.IMAGE), FilterDraft.decode("types=doc,image,bogus, ,").types)
        assertEquals(emptySet<FileCategory>(), FilterDraft.decode("types=").types)   // 全不选
        assertEquals(FileCategory.values().toSet(), FilterDraft.decode("types=" + FileCategory.values().joinToString(",") { it.key }).types)
    }

    @Test
    fun decode_booleans() {
        val d = FilterDraft.decode("noExt=true\nrecursive=false")
        assertTrue(d.noExt)
        assertFalse(d.recursive)
        val d2 = FilterDraft.decode("noExt=yes\nrecursive=1")
        assertFalse(d2.noExt)
        assertFalse(d2.recursive)
    }

    @Test
    fun encode_replacesNewlinesInValues() {
        val d = FilterDraft(keyword = "a\nb", excludeKeyword = "c\r\nd")
        val back = FilterDraft.decode(d.encode())
        assertEquals("a b", back.keyword)
        assertEquals("c  d", back.excludeKeyword)
        // 换行清洗后还是单行，不会把一条记录拆坏
        assertEquals(FilterDraft().types, back.types)
        assertTrue(back.recursive)
    }

    @Test
    fun valuesWithEqualsSigns_surviveRoundTrip() {
        val d = FilterDraft(keyword = "k=v=x", pathKeyword = "a=b", uploaderKeyword = "===")
        val back = FilterDraft.decode(d.encode())
        assertEquals("k=v=x", back.keyword)
        assertEquals("a=b", back.pathKeyword)
        assertEquals("===", back.uploaderKeyword)
    }
}
