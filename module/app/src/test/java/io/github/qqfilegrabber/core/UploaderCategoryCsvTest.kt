package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UploaderCategoryCsvTest {

    private fun m(name: String, cat: FileCategory, size: Long, uploader: String) = MatchEntry(
        fileId = "id-$uploader-$name", name = name, folderPath = "", category = cat,
        size = size, busId = 102, uploader = uploader,
    )

    @Test
    fun rows_groupsByUploaderAndCategory_sortsAndComputesTotals() {
        val list = listOf(
            m("a.pdf", FileCategory.DOC, 10, "张三"),
            m("b.pdf", FileCategory.DOC, 20, " 张三 "),
            m("c.mp4", FileCategory.VIDEO, 30, "张三"),
            m("d.png", FileCategory.IMAGE, 40, ""),
            m("e.apk", FileCategory.APK, 50, "   "),
            m("f.pdf", FileCategory.DOC, 60, "李四"),
            m("g.zip", FileCategory.ARCHIVE, 1, "李四"),
        )
        val rows = UploaderCategoryCsv.rows(list)
        assertEquals(3, rows.size)
        // 合计多到少：张三 3、未知上传者 2、李四 2；同数量按上传者名字升序
        assertEquals(listOf("张三", "未知上传者", "李四"), rows.map { it.uploader })
        val zhang = rows[0]
        assertEquals(2, zhang.counts[FileCategory.DOC])
        assertEquals(1, zhang.counts[FileCategory.VIDEO])
        assertEquals(null, zhang.counts[FileCategory.IMAGE])
        assertEquals(3, zhang.total)
        assertEquals(60L, zhang.totalBytes)
        assertEquals("42.9%", zhang.percent)
        // 空上传者和全空白归「未知上传者」
        val unknown = rows[1]
        assertEquals(1, unknown.counts[FileCategory.IMAGE])
        assertEquals(1, unknown.counts[FileCategory.APK])
        assertEquals(2, unknown.total)
        assertEquals(90L, unknown.totalBytes)
        assertEquals("28.6%", unknown.percent)
        val li = rows[2]
        assertEquals(1, li.counts[FileCategory.DOC])
        assertEquals(1, li.counts[FileCategory.ARCHIVE])
        assertTrue(UploaderCategoryCsv.rows(emptyList()).isEmpty())
    }

    @Test
    fun header_matchesCategoryOrder_andBuildHasBomAndEscaping() {
        assertEquals(
            "上传者,文档,图片,视频,音频,压缩包,安装包,其他,合计,总大小(字节),文件数占比",
            UploaderCategoryCsv.HEADER,
        )
        val csv = UploaderCategoryCsv.build(listOf(m("x.pdf", FileCategory.DOC, 10, "李,四")))
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.trimEnd('\n').split('\n')
        assertEquals("\uFEFF" + UploaderCategoryCsv.HEADER, lines[0])
        // 只有文档列是 1，其余分类列补 0
        assertEquals("\"李,四\",1,0,0,0,0,0,0,1,10,100.0%", lines[1])
        assertEquals("\uFEFF" + UploaderCategoryCsv.HEADER + "\n", UploaderCategoryCsv.build(emptyList()))
    }

    @Test
    fun v1728_literalUnknownUploader_notMergedWithBlank() {
        val list = listOf(
            m("a.pdf", FileCategory.DOC, 10, ""),
            m("b.pdf", FileCategory.DOC, 20, "   "),
            m("c.mp4", FileCategory.VIDEO, 30, "未知上传者"),
            m("d.png", FileCategory.IMAGE, 40, " 未知上传者 "),
            m("e.zip", FileCategory.ARCHIVE, 50, "张三"),
        )
        val rows = UploaderCategoryCsv.rows(list)
        assertEquals(3, rows.size)
        val unknownRows = rows.filter { it.uploader == UploaderCategoryCsv.UNKNOWN_UPLOADER }
        assertEquals(2, unknownRows.size)
        val literal = unknownRows.first { it.totalBytes == 70L }
        assertEquals(2, literal.total)
        assertEquals(1, literal.counts[FileCategory.VIDEO])
        assertEquals(1, literal.counts[FileCategory.IMAGE])
        assertEquals("40.0%", literal.percent)
        val blank = unknownRows.first { it.totalBytes == 30L }
        assertEquals(2, blank.total)
        assertEquals(2, blank.counts[FileCategory.DOC])
        assertEquals("40.0%", blank.percent)
        val zhang = rows.first { it.uploader == "张三" }
        assertEquals(1, zhang.total)
        assertEquals("20.0%", zhang.percent)
    }
}
