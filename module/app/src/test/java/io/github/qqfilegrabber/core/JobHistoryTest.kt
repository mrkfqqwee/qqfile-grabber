package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class JobHistoryTest {

    private fun rec(i: Int, state: String = "done") = JobRecord(
        atSec = 1_768_000_000L + i * 60,
        groups = 2,
        matched = 120 + i,
        matchedBytes = 587_202_560L,
        done = 118,
        skipped = 2,
        failed = 0,
        elapsedMs = 95_300L,
        state = state,
    )

    @Test
    fun serializeParse_roundTrip() {
        val list = listOf(rec(1), rec(2, "cancelled"), rec(3, "error"))
        assertEquals(list, JobHistory.parse(JobHistory.serialize(list)))
    }

    @Test
    fun add_keepsNewestFirstAndCapsAtMax() {
        var list = emptyList<JobRecord>()
        for (i in 1..13) list = JobHistory.add(list, rec(i))
        assertEquals(JobHistory.MAX_COUNT, list.size)
        assertEquals(rec(13), list.first())
        assertEquals(rec(4), list.last())
    }

    @Test
    fun parse_toleratesGarbage() {
        assertTrue(JobHistory.parse(null).isEmpty())
        assertTrue(JobHistory.parse("").isEmpty())
        val raw = "garbage\n1|2|3\n1|x|3|4|5|6|7|8|done\n1|2|3|4|5|6|7|8|done|extra\n"
        val list = JobHistory.parse(raw)
        assertEquals(1, list.size)
        assertEquals("done", list[0].state)
        assertEquals(1L, list[0].atSec)
    }

    @Test
    fun format_containsKeyPartsAndStateLabels() {
        val s = JobHistory.format(rec(1), Locale.US)
        assertTrue(s.contains("2 个群"))
        assertTrue(s.contains("命中 121 个"))
        assertTrue(s.contains("完成 118 跳过 2 失败 0"))
        assertTrue(s.contains("用时 1 分 35 秒"))
        assertTrue(s.contains("[已完成]"))
        assertTrue(JobHistory.format(rec(1, "cancelled"), Locale.US).contains("[已取消]"))
        assertTrue(JobHistory.format(rec(1, "error"), Locale.US).contains("[出错]"))
        assertFalse(s.contains("\n"))
        // Formats.duration 边界
        assertEquals("0 秒", Formats.duration(999))
        assertEquals("59 秒", Formats.duration(59_999))
        assertEquals("1 分 0 秒", Formats.duration(60_000))
        assertEquals("2 分 5 秒", Formats.duration(125_000))
        assertEquals("0 秒", Formats.duration(-10))
    }

    // ---------- v1.0.9：只扫描任务（kind=scan）----------

    @Test
    fun scanKind_roundTrip_formatsWithoutDownloadCounts_andOldLinesDefaultToGrab() {
        val scanRec = JobRecord(
            atSec = 1_768_000_000L,
            groups = 3,
            matched = 120,
            matchedBytes = 587_202_560L,
            done = 0,
            skipped = 0,
            failed = 0,
            elapsedMs = 95_300L,
            state = "done",
            kind = JobHistory.KIND_SCAN,
        )
        val back = JobHistory.parse(JobHistory.serialize(listOf(scanRec)))
        assertEquals(listOf(scanRec), back)
        val s = JobHistory.format(scanRec, Locale.US)
        assertTrue(s.contains("3 个群"))
        assertTrue(s.contains("命中 120 个"))
        assertTrue(s.contains("用时 1 分 35 秒"))
        assertTrue(s.contains("[扫描完成]"))
        assertFalse(s.contains("完成 0"))
        assertFalse(s.contains("失败"))
        assertTrue(JobHistory.format(scanRec.copy(state = "cancelled"), Locale.US).contains("[已取消]"))
        assertTrue(JobHistory.format(scanRec.copy(state = "error"), Locale.US).contains("[出错]"))

        // 老格式（9 列，没有 kind）→ 按 grab 处理，照常显示下载计数
        val old = JobHistory.parse("1768000000|2|120|587202560|118|2|0|95300|done")
        assertEquals(1, old.size)
        assertEquals(JobHistory.KIND_GRAB, old[0].kind)
        assertTrue(JobHistory.format(old[0], Locale.US).contains("完成 118 跳过 2 失败 0"))
        // 未知第 10 列也按 grab 处理
        val unknownKind = JobHistory.parse("1768000000|2|120|587202560|118|2|0|95300|done|whatever")
        assertEquals(JobHistory.KIND_GRAB, unknownKind[0].kind)
    }
}
