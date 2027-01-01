package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanDeltaTest {

    private fun m(id: String, name: String, size: Long = 10, group: Long = 1L, folder: String = "/") = MatchEntry(
        fileId = id,
        name = name,
        folderPath = folder,
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = "u",
        uploadTimeSec = 1_700_000_000L,
        groupCode = group,
        groupName = "群$group",
    )

    @Test
    fun compare_reportsAddedRemovedAndSizeChanged() {
        val old = listOf(m("a", "a.pdf", 10), m("b", "b.pdf", 20), m("c", "c.pdf", 30), m("d", "d.pdf", 40))
        val cur = listOf(m("d", "d.pdf", 40), m("b", "b.pdf", 25), m("e", "e.pdf", 50), m("a", "a.pdf", 10))

        val d = ScanDelta.compare(old, cur)

        // added 按本次顺序（e），removed 按上次顺序（c），changed 含前后大小（b 20→25）
        assertEquals(listOf("e"), d.added.map { it.fileId })
        assertEquals(listOf("c"), d.removed.map { it.fileId })
        assertEquals(1, d.changed.size)
        assertEquals("b", d.changed[0].before.fileId)
        assertEquals(20L, d.changed[0].before.size)
        assertEquals(25L, d.changed[0].after.size)
        assertTrue(d.hasChanges())
        assertEquals("较上次扫描：新增 1 · 消失 1 · 大小变化 1", d.summary())
    }

    @Test
    fun compare_noChanges_isEmptyAndHasChangesFalse() {
        val list = listOf(m("a", "a.pdf"), m("b", "b.pdf"))
        val d = ScanDelta.compare(list, list)
        assertTrue(d.added.isEmpty())
        assertTrue(d.removed.isEmpty())
        assertTrue(d.changed.isEmpty())
        assertFalse(d.hasChanges())
    }

    @Test
    fun compare_blankFileIdFallsBackToGroupFolderAndName() {
        val old = listOf(m("", "同名.pdf", 10, group = 1L, folder = "/"), m("", "同名.pdf", 10, group = 2L, folder = "/"))
        val cur = listOf(m("", "同名.pdf", 11, group = 1L, folder = "/"))
        val d = ScanDelta.compare(old, cur)
        assertEquals(1, d.changed.size)
        assertEquals(1L, d.changed[0].after.groupCode)
        assertEquals(10L, d.changed[0].before.size)
        assertEquals(11L, d.changed[0].after.size)
        assertEquals(1, d.removed.size)
        assertEquals(2L, d.removed[0].groupCode)
        assertTrue(d.added.isEmpty())
    }

    @Test
    fun compare_blankFileIdFallbackDoesNotCollideWhenPathOrNameHasPipe() {
        // v1.3.5 修复：目录/文件名里带竖线时，旧的 "群号|目录|文件名" 拼接会碰撞；
        // 这两条其实是不同文件，应报 1 新增 + 1 消失，而不是「无变化」
        val old = listOf(m("", "c.pdf", 10, group = 1L, folder = "/a|b"))
        val cur = listOf(m("", "b|c.pdf", 10, group = 1L, folder = "/a"))
        val d = ScanDelta.compare(old, cur)
        assertEquals(1, d.added.size)
        assertEquals(1, d.removed.size)
        assertTrue(d.changed.isEmpty())
        assertEquals("b|c.pdf", d.added[0].name)
        assertEquals("c.pdf", d.removed[0].name)
    }

    // ---------- v1.4.2：只抓较上次扫描新增 ----------

    @Test
    fun keepAdded_returnsOnlyNewEntriesInCurrentOrder() {
        val old = listOf(m("a", "a.pdf", 10), m("b", "b.pdf", 20), m("c", "c.pdf", 30))
        val cur = listOf(m("d", "d.pdf", 40), m("b", "b.pdf", 25), m("e", "e.pdf", 50), m("a", "a.pdf", 10))
        // d、e 是新增（b 只是大小变了不算新增，a 没变，c 消失）
        assertEquals(listOf("d", "e"), ScanDelta.keepAdded(old, cur).map { it.fileId })
        // 没有新增时返回空列表
        assertTrue(ScanDelta.keepAdded(cur, cur).isEmpty())
        // 和 compare 的 added 完全一致（含无 fileId 时按 群号+目录+文件名 回退）
        val oldBlank = listOf(m("", "同名.pdf", 10, group = 1L, folder = "/"))
        val curBlank = listOf(m("", "同名.pdf", 10, group = 1L, folder = "/"), m("", "新文件.pdf", 10, group = 1L, folder = "/"))
        assertEquals(listOf("新文件.pdf"), ScanDelta.keepAdded(oldBlank, curBlank).map { it.name })
    }
}
