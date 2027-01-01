package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManifestCsvTest {

    @Test
    fun escape_quotesWhenNeeded() {
        assertEquals("abc", ManifestCsv.escape("abc"))
        assertEquals("\"a,b\"", ManifestCsv.escape("a,b"))
        assertEquals("\"he said \"\"hi\"\"\"", ManifestCsv.escape("he said \"hi\""))
        assertEquals("\"line1\nline2\"", ManifestCsv.escape("line1\nline2"))
    }

    @Test
    fun toCsv_startsWithBomAndContainsRows() {
        val rows = listOf(
            ManifestRow(
                name = "报告,2024.pdf",
                size = 1234,
                uploader = "张三",
                uploadTimeSec = 1_700_000_000L,
                folderPath = "/学习",
                category = "文档",
                localPath = "/sdcard/Download/报告.pdf",
                md5 = "abc",
                fileId = "fid1",
                status = "已完成",
            ),
            ManifestRow(
                name = "a.png",
                size = 10,
                uploader = "",
                uploadTimeSec = 0,
                folderPath = "",
                category = "图片",
                status = "失败",
                error = "HTTP 500",
            ),
        )
        val csv = ManifestCsv.toCsv(rows)
        assertTrue(csv.startsWith("\uFEFF" + ManifestCsv.HEADER + "\n"))
        assertEquals(3, csv.trimEnd('\n').split('\n').size)
        assertTrue(csv.contains("\"报告,2024.pdf\",1234,张三,"))
        assertTrue(csv.contains(",-,")) // 上传时间为 0 → "-"
        assertTrue(csv.contains(",/,图片,")) // 空目录 → "/"
        assertTrue(csv.contains("失败,HTTP 500"))
    }

    @Test
    fun rowsFromMatches_mapsFields() {
        val m = MatchEntry(
            fileId = "f1",
            name = "a.pdf",
            folderPath = "/资料",
            category = FileCategory.DOC,
            size = 100,
            busId = 102,
            uploader = "李四",
            uploadTimeSec = 1_700_000_000L,
            md5 = "md5x",
        )
        val rows = ManifestCsv.rowsFromMatches(listOf(m))
        assertEquals(1, rows.size)
        val r = rows[0]
        assertEquals("a.pdf", r.name)
        assertEquals(100, r.size)
        assertEquals("李四", r.uploader)
        assertEquals("/资料", r.folderPath)
        assertEquals("文档", r.category)
        assertEquals("md5x", r.md5)
        assertEquals("f1", r.fileId)
        assertEquals("已命中", r.status)
        assertEquals("", r.localPath)
    }

    @Test
    fun statusOf_failureBeatsExistingFile() {
        // v1.4.1：强制重新下载时旧文件还在盘上，本次失败也不能写成「已完成」
        assertEquals("失败", ManifestCsv.statusOf(failed = true, exists = true, cancelled = false))
        assertEquals("失败", ManifestCsv.statusOf(failed = true, exists = false, cancelled = true))
        assertEquals("已完成", ManifestCsv.statusOf(failed = false, exists = true, cancelled = false))
        assertEquals("已取消", ManifestCsv.statusOf(failed = false, exists = false, cancelled = true))
        assertEquals("失败", ManifestCsv.statusOf(failed = false, exists = false, cancelled = false))
    }
}
