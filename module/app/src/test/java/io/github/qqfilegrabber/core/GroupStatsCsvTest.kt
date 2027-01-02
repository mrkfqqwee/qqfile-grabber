package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupStatsCsvTest {

    @Test
    fun rows_keepOrder_andDeriveStatus() {
        val stats = listOf(
            GroupStat(111L, "学习,群", folders = 3, files = 20, matched = 5, matchedBytes = 1000, errors = 0, ok = true),
            GroupStat(222L, "闲聊群", folders = 2, files = 10, matched = 0, matchedBytes = 0, errors = 1, ok = true),
            GroupStat(333L, "失败群", folders = 0, files = 0, matched = 0, matchedBytes = 0, errors = 2, ok = false),
        )
        val rows = GroupStatsCsv.rows(stats)
        assertEquals(listOf(111L, 222L, 333L), rows.map { it.code })
        assertEquals(listOf("正常", "部分出错", "失败"), rows.map { it.status })
        assertEquals(5, rows[0].matched)
        assertEquals(1000L, rows[0].matchedBytes)
    }

    @Test
    fun build_hasBomAndEscapesComma_andHandlesEmpty() {
        val empty = GroupStatsCsv.build(emptyList())
        assertEquals("\uFEFF" + GroupStatsCsv.HEADER + "\n", empty)
        assertTrue(GroupStatsCsv.rows(emptyList()).isEmpty())
        val csv = GroupStatsCsv.build(
            listOf(GroupStat(111L, "学习,群", folders = 3, files = 20, matched = 5, matchedBytes = 1000, errors = 0, ok = true)),
        )
        val lines = csv.removePrefix("\uFEFF").split("\n").filter { it.isNotEmpty() }
        assertEquals(GroupStatsCsv.HEADER, lines[0])
        assertEquals("111,\"学习,群\",正常,3,20,5,1000,0", lines[1])
        assertEquals(2, lines.size)
    }

    @Test
    fun v151_partialErrorWithProgress_isPartialNotFailed() {
        // GroupBatch 真实产出：目录读取出错时 ok=false 但 folders/files 有进度
        val stats = listOf(
            GroupStat(111L, "部分出错群", folders = 1, files = 0, matched = 0, matchedBytes = 0, errors = 1, ok = false),
            GroupStat(222L, "直接异常群", folders = 0, files = 0, matched = 0, matchedBytes = 0, errors = 1, ok = false),
        )
        val rows = GroupStatsCsv.rows(stats)
        assertEquals(listOf("部分出错", "失败"), rows.map { it.status })
    }
}
