package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class UploaderExtCsvTest {

    private fun m(
        id: String,
        uploader: String,
        name: String,
        size: Long = 100,
        uploadTimeSec: Long = 1_700_000_000L,
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = uploader,
        uploadTimeSec = uploadTimeSec,
        groupCode = 1001L,
        groupName = "学习群",
    )

    @Test
    fun empty_hasOnlyBomAndHeader() {
        assertTrue(UploaderExtCsv.rows(emptyList()).isEmpty())
        val csv = UploaderExtCsv.build(emptyList())
        assertEquals("\uFEFF" + UploaderExtCsv.HEADER + "\n", csv)
        assertTrue(csv.startsWith("\uFEFF上传者,扩展名,文件数,总大小(字节),上传者内占比\n"))
    }

    @Test
    fun rows_groupByUploaderAndExt_sortsTotalDescUploaderAscCountDescNoExtLast() {
        val list = listOf(
            // 张三（含前后空格 / 大小写不同写法先 trim，合并为同一上传者）：共 4 个 → pdf 2、zip 1、无后缀 1
            m("a", " 张三 ", "a.PDF", 100),
            m("b", "张三", "b.pdf", 150),
            m("c", "张三", "c.ZIP", 50),
            m("d", "张三", "README", 30),
            // 李四：1 个；空上传者归「未知上传者」：1 个
            m("e", "李四", "e.Pdf", 10),
            m("f", "", "f.txt", 5),
        )
        val rows = UploaderExtCsv.rows(list)
        // 上传者合计从多到少：张三 4 → 同 1 个时按名字升序：李四 → 未知上传者排最后
        assertEquals(listOf("张三", "张三", "张三", "李四", "未知上传者"), rows.map { it.uploader })
        assertEquals(
            listOf("pdf", "zip", UploaderExtCsv.NO_EXT, "pdf", "txt"),
            rows.map { it.ext },
        )
        val r0 = rows[0]
        assertEquals(2, r0.count)
        assertEquals(250L, r0.totalBytes)
        assertEquals("50.0%", r0.percent)
        assertTrue(!r0.noExt)
        assertEquals("25.0%", rows[1].percent)
        assertEquals(50L, rows[1].totalBytes)
        assertEquals(UploaderExtCsv.NO_EXT, rows[2].ext)
        assertTrue(rows[2].noExt)
        assertEquals("25.0%", rows[2].percent)
        // 李四 / 未知上传者：各自 1 个，上传者内占比都是 100.0%
        assertEquals("100.0%", rows[3].percent)
        assertEquals("李四", rows[3].uploader)
        assertEquals("未知上传者", rows[4].uploader)
        assertEquals("100.0%", rows[4].percent)
    }

    @Test
    fun rows_unknownUploaderClampNegativeSize_andNfkcExt() {
        val list = listOf(
            m("x", "   ", "README", -10),
            m("y", "Alice", "a.PDF", 20),
            m("z", "Bob", "b.txt", 30),
            m("w", "alice", "讲义．ＰＤＦ", 40),
        )
        val rows = UploaderExtCsv.rows(list)
        // Alice / alice 不合并（上传者按 trim 后原样分组，仅用于排序时忽略大小写）
        assertEquals(4, rows.map { it.uploader }.distinct().size)
        val alicePdf = rows.first { it.uploader == "Alice" && it.ext == "pdf" }
        assertEquals(1, alicePdf.count)
        assertEquals(20L, alicePdf.totalBytes)
        val unknownNone = rows.first { it.uploader == UploaderExtCsv.UNKNOWN_UPLOADER && it.ext == UploaderExtCsv.NO_EXT }
        assertEquals(1, unknownNone.count)
        assertEquals(0L, unknownNone.totalBytes) // 负数按 0 计
        assertEquals("100.0%", unknownNone.percent)
        // 未开 NFKC：alice 的全角点文件算无后缀
        assertTrue(rows.any { it.uploader == "alice" && it.noExt && it.totalBytes == 40L })
        // 开启 NFKC：全角点/全角字母先归一 → alice 的该文件归 pdf
        val nfkc = UploaderExtCsv.rows(list, nfkc = true)
        val aliceNfkc = nfkc.first { it.uploader == "alice" && it.ext == "pdf" }
        assertEquals(1, aliceNfkc.count)
        assertEquals(40L, aliceNfkc.totalBytes)
        assertTrue(nfkc.none { it.uploader == "alice" && it.noExt })
    }

    @Test
    fun build_escapesUploaderAndWritesAllColumns() {
        val list = listOf(
            m("1", "张,三\"老师\"", "a.pdf", 10),
            m("2", "张,三\"老师\"", "b.pdf", 20),
        )
        val csv = UploaderExtCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.split("\n")
        assertEquals(3, lines.size) // header + 1 row + 末尾空行
        val header = lines[0].removePrefix("\uFEFF")
        assertEquals(5, header.split(",").size)
        assertEquals(UploaderExtCsv.HEADER, header)
        assertEquals("\"张,三\"\"老师\"\"\",pdf,2,30,100.0%", lines[1])
        assertTrue(csv.endsWith("\n"))
    }
    @Test
    fun v1720_sameTotalCaseVariantUploaders_sortedByOriginalNameDeterministically() {
        val list = listOf(
            m("1", "alice", "b.pdf", 10),
            m("2", "Alice", "a.pdf", 20),
        )
        val rows = UploaderExtCsv.rows(list)
        // 合计都是 1 个：忽略大小写同键后再按原始上传者名升序（Alice 在 alice 前），不依赖 HashMap 遍历顺序
        assertEquals(listOf("Alice", "alice"), rows.map { it.uploader })
    }

@Test
    fun v1726_realExtNamedNoExtSentinel_notMergedWithNoExt() {
        val list = listOf(
            m("a", "张三", "a.无后缀", 100),
            m("b", "张三", "README", 300),
        )
        val rows = UploaderExtCsv.rows(list)
        assertEquals(2, rows.size)
        val real = rows.first { !it.noExt }
        assertEquals("无后缀", real.ext)
        assertEquals(1, real.count)
        assertEquals(100L, real.totalBytes)
        assertEquals("50.0%", real.percent)
        val none = rows.first { it.noExt }
        assertEquals("无后缀", none.ext)
        assertEquals(1, none.count)
        assertEquals(300L, none.totalBytes)
        assertEquals("50.0%", none.percent)
    }

    @Test
    fun v1728_literalUnknownUploader_notMergedWithBlank() {
        val list = listOf(
            m("1", "", "a.pdf", 10),
            m("2", "  ", "b.pdf", 20),
            m("3", "未知上传者", "c.pdf", 300),
            m("4", " 未知上传者 ", "d.txt", 400),
            m("5", "阿明", "e.pdf", 50),
        )
        val rows = UploaderExtCsv.rows(list)
        // 空上传者 1 行（pdf 2 个）；真实「未知上传者」pdf/txt 各 1 行；阿明 1 行
        assertEquals(4, rows.size)
        val literalPdf = rows.first { it.uploader == "未知上传者" && it.ext == "pdf" }
        assertEquals(1, literalPdf.count)
        assertEquals(300L, literalPdf.totalBytes)
        assertEquals("50.0%", literalPdf.percent)
        val literalTxt = rows.first { it.uploader == "未知上传者" && it.ext == "txt" }
        assertEquals(1, literalTxt.count)
        assertEquals(400L, literalTxt.totalBytes)
        assertEquals("50.0%", literalTxt.percent)
        val blank = rows.first { it.uploader == "未知上传者" && it.count == 2 }
        assertEquals("pdf", blank.ext)
        assertEquals(30L, blank.totalBytes)
        assertEquals("100.0%", blank.percent)
        val aMing = rows.first { it.uploader == "阿明" }
        assertEquals("pdf", aMing.ext)
        assertEquals("100.0%", aMing.percent)
    }
}
