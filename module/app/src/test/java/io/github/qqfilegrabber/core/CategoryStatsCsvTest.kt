package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryStatsCsvTest {

    private fun m(name: String, cat: FileCategory, size: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = cat,
        size = size, busId = 102,
    )

    @Test
    fun rows_groupsByCategory_sortsAndComputesStats() {
        val list = listOf(
            m("a.pdf", FileCategory.DOC, 10),
            m("b.pdf", FileCategory.DOC, 30),
            m("c.png", FileCategory.IMAGE, 20),
            m("d.mp4", FileCategory.VIDEO, 0),
            m("e.mp4", FileCategory.VIDEO, -5),
        )
        val rows = CategoryStatsCsv.rows(list)
        assertEquals(3, rows.size)
        // 文件数从多到少：文档 2 排第一；其余按类型名称升序
        assertEquals(FileCategory.DOC, rows[0].category)
        val doc = rows[0]
        assertEquals(2, doc.count)
        assertEquals(40L, doc.totalBytes)
        assertEquals(20L, doc.avgBytes)
        assertEquals(10L, doc.minBytes)
        assertEquals(30L, doc.maxBytes)
        assertEquals("40.0%", doc.percent)
        // 视频的负大小按 0 算，但只输出出现过的类型
        val video = rows.first { it.category == FileCategory.VIDEO }
        assertEquals(2, video.count)
        assertEquals(0L, video.totalBytes)
        assertEquals(0L, video.avgBytes)
        assertEquals(0L, video.minBytes)
        assertEquals(0L, video.maxBytes)
        assertEquals("40.0%", video.percent)
        val image = rows.first { it.category == FileCategory.IMAGE }
        assertEquals(1, image.count)
        assertEquals(20L, image.totalBytes)
        assertEquals("20.0%", image.percent)
        assertTrue(CategoryStatsCsv.rows(emptyList()).isEmpty())
    }

    @Test
    fun header_andBuild_hasBomPercentAndEmptyRows() {
        assertEquals("文件类型,文件数,总大小(字节),平均大小(字节),最小(字节),最大(字节),文件数占比", CategoryStatsCsv.HEADER)
        val list = listOf(
            m("a.pdf", FileCategory.DOC, 10),
            m("b.pdf", FileCategory.DOC, 30),
            m("c.png", FileCategory.IMAGE, 20),
        )
        val csv = CategoryStatsCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("\uFEFF" + CategoryStatsCsv.HEADER, lines[0])
        assertEquals("文档,2,40,20,10,30,66.7%", lines[1])
        assertEquals("图片,1,20,20,20,20,33.3%", lines[2])
        assertEquals("\uFEFF" + CategoryStatsCsv.HEADER + "\n", CategoryStatsCsv.build(emptyList()))
    }
}
