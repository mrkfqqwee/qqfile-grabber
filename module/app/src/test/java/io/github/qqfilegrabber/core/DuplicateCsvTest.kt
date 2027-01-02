package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateCsvTest {

    private fun m(
        id: String,
        name: String,
        size: Long = 10,
        md5: String = "",
        group: Long = 1,
        groupName: String = "一群",
        folder: String = "",
        uploader: String = "小明",
        time: Long = 1_700_000_000L,
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = folder,
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = uploader,
        uploadTimeSec = time,
        md5 = md5,
        groupCode = group,
        groupName = groupName,
    )

    @Test
    fun build_byName_groupsCaseInsensitive_keepsOrderAndSequence() {
        val list = listOf(
            m("f1", "Report.PDF", size = 100, group = 1, groupName = "一群", folder = "/资料", md5 = "AAA"),
            m("f2", "唯一.pdf", size = 50),
            m("f3", " report.pdf ", size = 200, group = 2, groupName = "二群", folder = "/备份", md5 = "BBB"),
            m("f4", "report.pdf", size = 300, group = 3, groupName = "", folder = "", uploader = "小红,同学"),
        )
        val r = DuplicateCsv.build(list, byMd5 = false)
        assertTrue(r.hasDuplicates)
        assertEquals(1, r.groups)
        assertEquals(3, r.files)
        val lines = r.csv.removePrefix("\uFEFF").split("\n").filter { it.isNotEmpty() }
        assertEquals(DuplicateCsv.HEADER, lines[0])
        assertEquals(4, lines.size)
        assertTrue(lines[0].startsWith("判定方式,分组键,组内序号,组内数量,文件名"))
        assertTrue(lines[1].startsWith("按文件名,report.pdf,1,3,Report.PDF,100,1,一群,小明,"))
        assertTrue(lines[1].contains("/资料,文档,"))
        assertTrue(lines[2].startsWith("按文件名,report.pdf,2,3, report.pdf ,200,2,二群,小明,"))
        assertTrue(lines[3].startsWith("按文件名,report.pdf,3,3,report.pdf,300,3,群,"))
        // 上传者里的逗号做了 CSV 转义
        assertTrue(lines[3].contains("\"小红,同学\""))
    }

    @Test
    fun build_byMd5_skipsBlankMd5_andDetectsDuplicates() {
        val list = listOf(
            m("f1", "a.pdf", md5 = "ABC"),
            m("f2", "b.pdf", md5 = " abc "),
            m("f3", "c.pdf", md5 = ""),
            m("f4", "d.pdf", md5 = "   "),
        )
        val r = DuplicateCsv.build(list, byMd5 = true)
        assertTrue(r.hasDuplicates)
        assertEquals(1, r.groups)
        assertEquals(2, r.files)
        val lines = r.csv.removePrefix("\uFEFF").split("\n").filter { it.isNotEmpty() }
        assertEquals(3, lines.size)
        assertTrue(lines[1].startsWith("按MD5,abc,1,2,a.pdf,"))
        assertTrue(lines[2].startsWith("按MD5,abc,2,2,b.pdf,"))
        // 空 MD5 不算重复
        val onlyBlank = DuplicateCsv.build(listOf(m("x", "x.pdf", md5 = ""), m("y", "y.pdf", md5 = "")), byMd5 = true)
        assertFalse(onlyBlank.hasDuplicates)
        assertEquals(0, onlyBlank.groups)
        assertEquals(0, onlyBlank.files)
    }

    @Test
    fun build_noDuplicates_headerOnly_withBom() {
        val r = DuplicateCsv.build(listOf(m("f1", "a.pdf"), m("f2", "b.pdf")), byMd5 = false)
        assertFalse(r.hasDuplicates)
        assertEquals("\uFEFF" + DuplicateCsv.HEADER + "\n", r.csv)
        val empty = DuplicateCsv.build(emptyList(), byMd5 = false)
        assertFalse(empty.hasDuplicates)
        assertEquals("\uFEFF" + DuplicateCsv.HEADER + "\n", empty.csv)
    }
}
