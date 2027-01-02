package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * v1.7.34 修复回归：按年 / 按季度交叉统计 CSV 统一用北京时间（UTC+8），
 * 和 ScanConfig 筛选、YearStatsCsv / QuarterStatsCsv、预览 year:/quarter: 同口径；
 * 不再用设备本地时区，避免非东八区手机在跨年 / 跨季度凌晨把文件归错年 / 季度。
 */
class CrossStatsTimezoneTest {

    private fun utc(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(ZoneOffset.UTC)

    private fun m(name: String, time: Long, size: Long = 10, uploader: String = "张三", groupCode: Long = 1001L, groupName: String = "学习群") =
        MatchEntry(
            fileId = "id-$name",
            name = name,
            folderPath = "",
            category = FileClassifier.categoryOf(name),
            size = size,
            busId = 102,
            uploadTimeSec = time,
            uploader = uploader,
            groupCode = groupCode,
            groupName = groupName,
        )

    @Test
    fun yearCrossStatsCsvs_useBeijingTime_acrossNewYearBoundary() {
        // 2026-12-31 16:30 UTC = 北京时间 2027-01-01 00:30（UTC 设备本地仍是 2026 年）
        val t = utc(2026, 12, 31, 16, 30)
        assertEquals("2027", Formats.beijingYearOf(t))
        val list = listOf(m("a.pdf", t))
        assertEquals("2027", CategoryYearCsv.rows(list).single().year)
        assertEquals("2027", ExtYearCsv.rows(list).single().year)
        assertEquals("2027", GroupYearCsv.rows(list).single().year)
        assertEquals("2027", UploaderYearCsv.rows(list).single().year)
        assertEquals("未知时间", Formats.beijingYearOf(0L))
    }

    @Test
    fun quarterCrossStatsCsvs_useBeijingTime_acrossQuarterBoundary() {
        // 2027-03-31 16:30 UTC = 北京时间 2027-04-01 00:30（UTC 设备本地仍是 Q1）
        val t = utc(2027, 3, 31, 16, 30)
        assertEquals("Q2", Formats.beijingQuarterOf(t))
        val list = listOf(m("a.pdf", t))
        assertEquals("Q2", CategoryQuarterCsv.rows(list).single().quarter)
        assertEquals("Q2", ExtQuarterCsv.rows(list).single().quarter)
        assertEquals("Q2", SizeQuarterCsv.rows(list).single().quarter)
        assertEquals("未知时间", Formats.beijingQuarterOf(0L))
        assertEquals("未知时间", Formats.beijingQuarterOf(-1L))
    }
}
