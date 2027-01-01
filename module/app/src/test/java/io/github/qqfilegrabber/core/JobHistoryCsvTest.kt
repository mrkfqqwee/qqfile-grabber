package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JobHistoryCsvTest {

    private val rec1 = JobRecord(
        atSec = 1_700_000_000L, groups = 3, matched = 120, matchedBytes = 560_000_000L,
        done = 118, skipped = 2, failed = 0, elapsedMs = 95_000L, state = "done", kind = JobHistory.KIND_GRAB,
    )
    private val rec2 = JobRecord(
        atSec = 1_700_000_100L, groups = 1, matched = 5, matchedBytes = 100L,
        done = 0, skipped = 0, failed = 0, elapsedMs = 1_200L, state = "done", kind = JobHistory.KIND_SCAN,
    )

    @Test
    fun build_hasBomHeaderAndRows() {
        val csv = JobHistoryCsv.build(listOf(rec1, rec2), nowMs = 1_700_000_200_000L)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals("QQ群文件抓取器 抓取记录", lines[0])
        assertTrue(lines[1].startsWith("导出时间,"))
        assertEquals("记录条数,2", lines[2])
        assertEquals("", lines[3])
        assertEquals(JobHistoryCsv.HEADER.joinToString(","), lines[4])
        // 抓取行
        val row1 = lines[5].split(',')
        assertEquals(10, row1.size)
        assertEquals("抓取", row1[1])
        assertEquals("3", row1[2])
        assertEquals("120", row1[3])
        assertEquals("560000000", row1[4])
        assertEquals("118", row1[5])
        assertEquals("2", row1[6])
        assertEquals("0", row1[7])
        assertEquals("95000", row1[8])
        assertEquals("已完成", row1[9])
        // 只扫描行
        val row2 = lines[6].split(',')
        assertEquals("只扫描", row2[1])
        assertEquals("扫描完成", row2[9])
        // 时间格式 yyyy-MM-dd HH:mm:ss
        assertTrue(row1[0].matches(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
    }

    @Test
    fun stateLabels_forCancelledAndError() {
        val c = rec1.copy(state = "cancelled")
        val e = rec1.copy(state = "error")
        val lines = JobHistoryCsv.build(listOf(c, e), nowMs = 0L).removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertTrue(lines[5].endsWith(",已取消"))
        assertTrue(lines[6].endsWith(",出错"))
    }

    @Test
    fun escape_quotesCommasAndNewlines() {
        assertEquals("abc", JobHistoryCsv.escape("abc"))
        assertEquals("\"a,b\"", JobHistoryCsv.escape("a,b"))
        assertEquals("\"他说\"\"好\"\"\"", JobHistoryCsv.escape("他说\"好\""))
        assertEquals("\"第一行\n第二行\"", JobHistoryCsv.escape("第一行\n第二行"))
    }

    @Test
    fun emptyRecords_stillHasHeader() {
        val csv = JobHistoryCsv.build(emptyList(), nowMs = 0L)
        assertTrue(csv.contains("记录条数,0"))
        assertTrue(csv.contains(JobHistoryCsv.HEADER.joinToString(",")))
        assertFalse(csv.contains(",已完成"))
    }
}
