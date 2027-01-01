package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogExportTest {

    @Test
    fun build_includesHeaderCountAndAllLines() {
        val lines = listOf("[10:00:01] 扫描结束", "[10:00:02] 下载结束")
        val text = LogExport.build(lines, 1700000000000L)
        assertTrue(text.startsWith("QQ群文件抓取器 运行日志\n"))
        assertTrue(text.contains("日志条数：2"))
        assertTrue(text.contains("[10:00:01] 扫描结束\n[10:00:02] 下载结束\n"))
    }

    @Test
    fun build_emptyLines_writesPlaceholder() {
        val text = LogExport.build(emptyList(), 1700000000000L)
        assertTrue(text.contains("日志条数：0"))
        assertTrue(text.contains("（暂无日志）"))
    }

    @Test
    fun build_timestampUsesFormatsTime() {
        val text = LogExport.build(listOf("x"), 1700000000000L)
        assertTrue(text.contains("导出时间：" + Formats.time(1700000000L)))
        assertEquals(text.lines().count { it.isNotEmpty() } >= 4, true)
    }
}
