package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FailureCsvTest {

    @Test
    fun build_bomHeaderAndRows() {
        val csv = FailureCsv.build(
            listOf("报告.pdf：网络超时", "讲义.zip: 文件已失效", "奇怪错误"),
            nowMs = 1_700_000_000_000L,
        )
        assertTrue(csv.startsWith("\uFEFFQQ群文件抓取器 下载失败清单\n"))
        assertTrue(csv.contains("导出时间,"))
        assertTrue(csv.contains("失败条数,3\n"))
        assertTrue(csv.contains("\n序号,文件名,错误原因\n"))
        assertTrue(csv.endsWith("1,报告.pdf,网络超时\n2,讲义.zip,文件已失效\n3,奇怪错误,\n"))
    }

    @Test
    fun build_escapesSpecialCharsAndSkipsBlankLines() {
        val csv = FailureCsv.build(
            listOf("  ", "a,b\"c.pdf：错误, 有逗号", "多行.pdf：第一行\n第二行"),
            nowMs = 1_700_000_000_000L,
        )
        assertTrue(csv.contains("失败条数,2\n"))
        assertTrue(csv.contains("1,\"a,b\"\"c.pdf\",\"错误, 有逗号\"\n"))
        assertTrue(csv.contains("2,多行.pdf,\"第一行\n第二行\"\n"))
    }

    @Test
    fun splitError_handlesChineseEnglishAndPlain() {
        assertEquals("a.pdf" to "超时", FailureCsv.splitError("a.pdf：超时"))
        assertEquals("a.pdf" to "超时", FailureCsv.splitError("a.pdf: 超时"))
        assertEquals("下载失败" to "", FailureCsv.splitError("下载失败："))
        assertEquals("只有名字" to "", FailureCsv.splitError("只有名字"))
        // 文件名里带英文冒号但后面没空格：不当分隔符
        assertEquals("http://x" to "", FailureCsv.splitError("http://x"))
    }

    @Test
    fun splitError_prefersEnglishDelimiter_whenFileNameHasFullWidthColon() {
        // v1.3.1：下载队列的格式是「文件名: 原因」，文件名里的全角冒号不能当分隔符
        assertEquals("第1章：讲义.pdf" to "HTTP 404", FailureCsv.splitError("第1章：讲义.pdf: HTTP 404"))
        assertEquals("通知：周末活动.pdf" to "网络超时", FailureCsv.splitError("通知：周末活动.pdf: 网络超时"))
        assertEquals("a：b.pdf" to "大小不符（得到 1，期望 2）", FailureCsv.splitError("a：b.pdf: 大小不符（得到 1，期望 2）"))
    }

    @Test
    fun build_keepsFullWidthColonFileNameIntact() {
        val csv = FailureCsv.build(listOf("通知：周末活动.pdf: HTTP 404"), nowMs = 1_700_000_000_000L)
        assertTrue(csv.contains("1,通知：周末活动.pdf,HTTP 404\n"))
    }

    @Test
    fun build_emptyList_hasNoDataRows() {
        val csv = FailureCsv.build(emptyList(), nowMs = 1_700_000_000_000L)
        assertTrue(csv.contains("失败条数,0\n"))
        assertTrue(csv.endsWith("序号,文件名,错误原因\n"))
        assertEquals("\"a,b\"", FailureCsv.escape("a,b"))
        assertEquals("\"a\"\"b\"", FailureCsv.escape("a\"b"))
        assertEquals("plain", FailureCsv.escape("plain"))
    }
}
