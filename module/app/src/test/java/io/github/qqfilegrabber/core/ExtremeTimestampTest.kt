package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * v1.7.36：极端大的上传时间戳（接近 Long.MAX_VALUE）不能因加法 / 乘法溢出算成 1970 附近的错误日期。
 */
class ExtremeTimestampTest {
    private val max = Long.MAX_VALUE

    private fun m(id: String, time: Long) = MatchEntry(
        fileId = id,
        name = "a.pdf",
        folderPath = "",
        category = FileCategory.DOC,
        size = 10L,
        busId = 102,
        uploadTimeSec = time,
    )

    @Test
    fun scanConfig_dateParts_overflowSafe() {
        assertEquals(0, ScanConfig.beijingYear(max))
        assertEquals(0, ScanConfig.beijingMonth(max))
        assertEquals(0, ScanConfig.beijingDay(max))
        assertEquals(0, ScanConfig.beijingQuarter(max))
        assertEquals("未知时间", Formats.beijingYearOf(max))
        assertEquals("未知时间", Formats.beijingQuarterOf(max))
        // 正常时间戳仍按北京时间算
        val ts = 1767225600L // 2026-01-01 08:00 北京时间（UTC 00:00）
        assertEquals(2026, ScanConfig.beijingYear(ts))
        assertEquals(1, ScanConfig.beijingMonth(ts))
        assertEquals(1, ScanConfig.beijingDay(ts))
    }

    @Test
    fun scanConfig_hourAndWeekday_moduloMatchesMath() {
        val rem = Math.floorMod(max, 86400L)
        val expectedHour = ((rem + 8L * 3600L) % 86400L / 3600L).toInt()
        assertEquals(expectedHour, ScanConfig.beijingHour(max))
        assertTrue(ScanConfig.beijingHour(max) in 0..23)

        val baseDay = Math.floorDiv(max, 86400L)
        val carry = if (rem >= 86400L - 8L * 3600L) 1L else 0L
        val expectedWeekday = Math.floorMod(baseDay + carry + 3L, 7L).toInt() + 1
        assertEquals(expectedWeekday, ScanConfig.beijingWeekday(max))
        assertTrue(ScanConfig.beijingWeekday(max) in 1..7)
    }

    @Test
    fun formats_extremeTimestamp_fallsBackUnknown() {
        assertEquals("未知时间", Formats.dateOf(max))
        assertEquals("未知时间", Formats.monthOf(max))
        assertEquals("未知时间", Formats.weekOf(max))
        assertEquals("未知时间", Formats.yearOf(max))
        assertEquals("未知时间", Formats.monthNumOf(max))
        assertEquals("未知时间", Formats.dayOf(max))
        assertEquals("未知时间", Formats.quarterOf(max))
        assertEquals("未知时间", Formats.monthDayOf(max))
        assertEquals("-", Formats.time(max))

        val shifted = (Math.floorMod(max, 86400L) + 8L * 3600L) % 86400L
        assertEquals(String.format(Locale.US, "%02d", shifted / 3600L), Formats.hourOf(max))
        assertEquals(
            String.format(Locale.US, "%02d-%02d", shifted / 3600L, (shifted % 3600L) / 60L),
            Formats.hourMinuteOf(max),
        )
    }

    @Test
    fun exportsAndLists_treatExtremeTimestampAsUnknown() {
        val item = m("x", max)
        assertEquals("未知时间", GroupQuarterCsv.rows(listOf(item)).single().quarter)
        assertEquals("未知时间", UploaderQuarterCsv.rows(listOf(item)).single().quarter)
        assertEquals("未知时间", SizeYearCsv.rows(listOf(item)).single().year)
        assertEquals("未知时间", DoneCsv.rows(listOf(item)) { true }.single().uploadTime)
        assertEquals("未知时间", UndoneCsv.rows(listOf(item)) { false }.single().uploadTime)
    }
}
