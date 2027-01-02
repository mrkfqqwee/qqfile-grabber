package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryExtCsvTest {

    private fun m(id: String, name: String, size: Long, category: FileCategory = FileClassifier.categoryOf(name)) =
        MatchEntry(
            fileId = id, name = name, folderPath = "", category = category,
            size = size, busId = 102, uploadTimeSec = 0L,
        )

    @Test
    fun empty_onlyHeaderWithBom() {
        assertEquals("文件类型,扩展名,文件数,总大小(字节),类型内占比", CategoryExtCsv.HEADER)
        assertEquals("\uFEFF文件类型,扩展名,文件数,总大小(字节),类型内占比\n", CategoryExtCsv.build(emptyList()))
        assertTrue(CategoryExtCsv.rows(emptyList()).isEmpty())
    }

    @Test
    fun rows_groupByCategoryAndExt_sortByCategoryTotalThenExt_noExtKeptSeparate() {
        val list = listOf(
            m("d1", "a.pdf", 10),
            m("d2", "b.pdf", 20),
            m("d3", "c.docx", 30),
            m("i1", "p.jpg", 100),
            m("i2", "q.png", 50),
            m("o1", "README", 5),      // 无后缀
            m("o2", "x.无后缀", 6),    // 真实扩展名恰好叫「无后缀」，不能和 README 合并
        )
        val rows = CategoryExtCsv.rows(list)
        // 类型合计：文档 3、图片 2、其他 2（并列按类型枚举顺序 文档→图片→…→其他）
        assertEquals(
            listOf(FileCategory.DOC, FileCategory.DOC, FileCategory.IMAGE, FileCategory.IMAGE, FileCategory.OTHER, FileCategory.OTHER),
            rows.map { it.category },
        )
        assertEquals(listOf("docx", "pdf", "jpg", "png", "无后缀", "无后缀"), rows.map { it.ext })
        assertEquals(listOf(1, 2, 1, 1, 1, 1), rows.map { it.count })
        assertEquals(listOf(30L, 30L, 100L, 50L, 6L, 5L), rows.map { it.totalBytes })
        assertEquals(listOf("33.3%", "66.7%", "50.0%", "50.0%", "50.0%", "50.0%"), rows.map { it.percent })
        // 「无后缀」列里：真实扩展名（noExt=false）在前，真正无后缀（noExt=true）在后
        assertFalse(rows[4].noExt)
        assertTrue(rows[5].noExt)
        assertEquals(FileCategory.OTHER, rows[5].category)
    }

    @Test
    fun rows_nfkcToggle_changesFullWidthExtension() {
        val list = listOf(
            m("a", "报告．ＰＤＦ", 10, FileCategory.DOC),
            m("b", "数据．ＴＸＴ", 20, FileCategory.DOC),
        )
        // 关闭 NFKC：全角点不算扩展名分隔符 → 无后缀
        val off = CategoryExtCsv.rows(list, nfkc = false)
        assertEquals(listOf("无后缀"), off.map { it.ext }.distinct())
        assertTrue(off.all { it.noExt })
        assertEquals(2, off.sumOf { it.count })
        // 开启 NFKC：归一成 pdf / txt，归一后都是文档类
        val on = CategoryExtCsv.rows(list, nfkc = true)
        assertTrue(on.all { it.category == FileCategory.DOC && !it.noExt })
        assertEquals(listOf("pdf", "txt"), on.map { it.ext }.sorted())
        assertEquals(1, on.first { it.ext == "pdf" }.count)
        assertEquals("50.0%", on.first { it.ext == "pdf" }.percent)
    }

    @Test
    fun rows_negativeSizeClampedToZero_andNfkcBuildUsesFlag() {
        val list = listOf(
            m("a", "a.pdf", -100),
            m("b", "b.pdf", 50),
        )
        val rows = CategoryExtCsv.rows(list)
        assertEquals(1, rows.size)
        assertEquals("pdf", rows[0].ext)
        assertEquals(2, rows[0].count)
        assertEquals(50L, rows[0].totalBytes)
        assertEquals("100.0%", rows[0].percent)
        assertFalse(rows[0].noExt)
    }

    @Test
    fun build_writesHeaderAndRowsWithBom() {
        val list = listOf(
            m("a", "a.pdf", 10),
            m("b", "b.pdf", 20),
            m("c", "c.docx", 30),
        )
        val csv = CategoryExtCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("文件类型,扩展名,文件数,总大小(字节),类型内占比", lines[0])
        assertEquals("文档,docx,1,30,33.3%", lines[1])
        assertEquals("文档,pdf,2,30,66.7%", lines[2])
    }
}
