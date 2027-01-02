package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UploaderDownloadCsvTest {

    private fun m(
        id: String,
        uploader: String,
        downloads: Int,
        size: Long,
        name: String = "a.pdf",
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploadTimeSec = 0L,
        uploader = uploader,
        downloadTimes = downloads,
    )

    @Test
    fun empty_onlyHeaderWithBom() {
        assertEquals("上传者,下载次数档,文件数,总大小(字节),上传者内占比", UploaderDownloadCsv.HEADER)
        assertEquals(
            "\uFEFF上传者,下载次数档,文件数,总大小(字节),上传者内占比\n",
            UploaderDownloadCsv.build(emptyList()),
        )
        assertTrue(UploaderDownloadCsv.rows(emptyList()).isEmpty())
    }

    @Test
    fun rows_groupByUploaderAndBand_blankAndLiteralUnknownKeptSeparate() {
        val list = listOf(
            m("u1", "张三", 0, 10),
            m("u2", "张三", 3, 20),
            m("u3", "张三", 10, 40),
            m("u4", " 张三 ", 10, 40),
            m("u5", "alice", 10, 30),
            m("u6", "Bob", 600, 50),
            m("u7", "未知上传者", 101, 60),
            m("u8", "", 0, 5),
        )
        val rows = UploaderDownloadCsv.rows(list)
        // 张三 4 个（含带空格的）排第一；其余各 1 个按名字忽略大小写升序：alice → Bob → 未知上传者（真实名）→ 空上传者（最后）
        assertEquals(
            listOf("张三", "张三", "张三", "alice", "Bob", "未知上传者", "未知上传者"),
            rows.map { it.uploader },
        )
        assertEquals(
            listOf("0次", "1-5次", "6-20次", "6-20次", "101次以上", "101次以上", "0次"),
            rows.map { it.bucket },
        )
        assertEquals(listOf(1, 1, 2, 1, 1, 1, 1), rows.map { it.count })
        assertEquals(listOf(10L, 20L, 80L, 30L, 50L, 60L, 5L), rows.map { it.totalBytes })
        assertEquals(
            listOf("25.0%", "25.0%", "50.0%", "100.0%", "100.0%", "100.0%", "100.0%"),
            rows.map { it.percent },
        )
    }

    @Test
    fun rows_sortByUploaderTotalDescThenNameAndBandOrder() {
        val list = listOf(
            m("b1", "b", 51, 10),
            m("b2", "b", 0, 20),
            m("a1", "A", 0, 30),
            m("c1", "", 6, 40),
            m("c2", "  ", 6, 40),
        )
        val rows = UploaderDownloadCsv.rows(list)
        // b 和空上传者都是 2 个文件（并列按名字升序，空上传者排最后）；空上传者两个合并、归「未知上传者」；
        // 同为 1 个文件的 A 按名字排在后面
        assertEquals(listOf("b", "b", "未知上传者", "A"), rows.map { it.uploader })
        assertEquals(listOf("0次", "51-100次", "6-20次", "0次"), rows.map { it.bucket })
        assertEquals(listOf(1, 1, 2, 1), rows.map { it.count })
        assertEquals(listOf("50.0%", "50.0%", "100.0%", "100.0%"), rows.map { it.percent })
        assertEquals(listOf(1, 5, 3, 1), rows.map { it.bucketOrder })
    }

    @Test
    fun rows_bandBoundariesAndNegativeDownloadsClampedToZero() {
        val list = listOf(-5, 0, 1, 5, 6, 20, 21, 50, 51, 100, 101).mapIndexed { i, dl ->
            m("f$i", "u", dl, 10)
        }
        val rows = UploaderDownloadCsv.rows(list)
        assertEquals(
            listOf("0次", "1-5次", "6-20次", "21-50次", "51-100次", "101次以上"),
            rows.map { it.bucket },
        )
        assertEquals(listOf(2, 2, 2, 2, 2, 1), rows.map { it.count })
        assertEquals(listOf("18.2%", "18.2%", "18.2%", "18.2%", "18.2%", "9.1%"), rows.map { it.percent })
    }

    @Test
    fun rows_negativeSizeClamped_andBuildWritesBom() {
        val list = listOf(
            m("a", "张三", 0, -100),
            m("b", "张三", 3, 20),
        )
        val rows = UploaderDownloadCsv.rows(list)
        assertEquals(listOf(0L, 20L), rows.map { it.totalBytes })
        assertEquals(listOf("50.0%", "50.0%"), rows.map { it.percent })

        val csv = UploaderDownloadCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("上传者,下载次数档,文件数,总大小(字节),上传者内占比", lines[0])
        assertEquals("张三,0次,1,0,50.0%", lines[1])
        assertEquals("张三,1-5次,1,20,50.0%", lines[2])
    }
}
