package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewSortTest {

    private fun m(name: String, size: Long, time: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun options_andKeyFallback() {
        assertEquals(5, PreviewSort.OPTIONS.size)
        assertEquals(PreviewSort.DEFAULT, PreviewSort.fromKey(null).key)
        assertEquals(PreviewSort.DEFAULT, PreviewSort.fromKey("").key)
        assertEquals(PreviewSort.DEFAULT, PreviewSort.fromKey("bogus").key)
        assertEquals(PreviewSort.SIZE_DESC, PreviewSort.fromKey(" SIZE_DESC ").key)
        assertEquals("小到大", PreviewSort.fromKey("size_asc").label)
        assertEquals(PreviewSort.DEFAULT, PreviewSort.fromKey("   ").key)
        assertEquals(PreviewSort.NAME_ASC, PreviewSort.fromKey("name_asc").key)
    }

    @Test
    fun sort_bySizeTimeAndName_withTieBreakers() {
        val list = listOf(
            m("b.pdf", 200, 100),
            m("a.pdf", 200, 100),
            m("big.zip", 900, 50),
            m("old.txt", 10, 10),
            m("new.pdf", 300, 900),
        )
        // 大到小：同大小按文件名升序
        assertEquals(
            listOf("big.zip", "new.pdf", "a.pdf", "b.pdf", "old.txt"),
            PreviewSort.sort(list, PreviewSort.SIZE_DESC).map { it.name },
        )
        // 小到大：同大小按文件名升序
        assertEquals(
            listOf("old.txt", "a.pdf", "b.pdf", "new.pdf", "big.zip"),
            PreviewSort.sort(list, PreviewSort.SIZE_ASC).map { it.name },
        )
        // 新到旧：上传时间未知（0）自然排最后
        val withUnknown = list + m("unknown.bin", 1, 0)
        assertEquals(
            listOf("new.pdf", "a.pdf", "b.pdf", "big.zip", "old.txt", "unknown.bin"),
            PreviewSort.sort(withUnknown, PreviewSort.TIME_DESC).map { it.name },
        )
        // 按名字：忽略大小写升序，同名字按大小
        assertEquals(
            listOf("a.pdf", "b.pdf", "big.zip", "new.pdf", "old.txt"),
            PreviewSort.sort(list, PreviewSort.NAME_ASC).map { it.name },
        )
        // 不改原列表
        assertEquals(listOf("b.pdf", "a.pdf", "big.zip", "old.txt", "new.pdf"), list.map { it.name })
    }

    @Test
    fun defaultAndUnknownKeepOriginalOrder() {
        val list = listOf(m("b.pdf", 1, 0), m("a.pdf", 9, 0), m("c.pdf", 5, 0))
        assertEquals(listOf("b.pdf", "a.pdf", "c.pdf"), PreviewSort.sort(list, PreviewSort.DEFAULT).map { it.name })
        assertEquals(listOf("b.pdf", "a.pdf", "c.pdf"), PreviewSort.sort(list, "nope").map { it.name })
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.SIZE_DESC).isEmpty())
    }
}
