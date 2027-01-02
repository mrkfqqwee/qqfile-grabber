package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryDownloadCsvTest {

    private fun m(
        id: String,
        name: String,
        size: Long,
        downloads: Int,
        category: FileCategory = FileClassifier.categoryOf(name),
    ) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = category,
        size = size,
        busId = 102,
        uploadTimeSec = 0L,
        downloadTimes = downloads,
    )

    @Test
    fun empty_onlyHeaderWithBom() {
        assertEquals("文件类型,下载次数档,文件数,总大小(字节),类型内占比", CategoryDownloadCsv.HEADER)
        assertEquals(
            "\uFEFF文件类型,下载次数档,文件数,总大小(字节),类型内占比\n",
            CategoryDownloadCsv.build(emptyList()),
        )
        assertTrue(CategoryDownloadCsv.rows(emptyList()).isEmpty())
    }

    @Test
    fun rows_groupByCategoryAndBand_percentWithinCategory() {
        val list = listOf(
            m("d1", "a.pdf", 10, 0),
            m("d2", "b.pdf", 20, 0),
            m("d3", "c.docx", 30, 600),
            m("i1", "p.jpg", 100, 3),
            m("i2", "q.png", 50, 3),
            m("o1", "README", 5, 10),
        )
        val rows = CategoryDownloadCsv.rows(list)
        // 类型合计：文档 3、图片 2、其他 1；同类型内下载次数档从少到多
        assertEquals(
            listOf(
                FileCategory.DOC, FileCategory.DOC,
                FileCategory.IMAGE,
                FileCategory.OTHER,
            ),
            rows.map { it.category },
        )
        assertEquals(listOf("0次", "101次以上", "1-5次", "6-20次"), rows.map { it.bucket })
        assertEquals(listOf(2, 1, 2, 1), rows.map { it.count })
        assertEquals(listOf(30L, 30L, 150L, 5L), rows.map { it.totalBytes })
        assertEquals(listOf("66.7%", "33.3%", "100.0%", "100.0%"), rows.map { it.percent })
        assertEquals(listOf(1, 6, 2, 3), rows.map { it.bucketOrder })
    }

    @Test
    fun rows_bandBoundariesAndNegativeDownloadsClampedToZero() {
        val list = listOf(-5, 0, 1, 5, 6, 20, 21, 50, 51, 100, 101).mapIndexed { i, dl ->
            m("f$i", "a$i.pdf", 10, dl)
        }
        val rows = CategoryDownloadCsv.rows(list)
        assertEquals(
            listOf("0次", "1-5次", "6-20次", "21-50次", "51-100次", "101次以上"),
            rows.map { it.bucket },
        )
        assertEquals(listOf(2, 2, 2, 2, 2, 1), rows.map { it.count })
        assertEquals(listOf(20L, 20L, 20L, 20L, 20L, 10L), rows.map { it.totalBytes })
        assertEquals(listOf("18.2%", "18.2%", "18.2%", "18.2%", "18.2%", "9.1%"), rows.map { it.percent })
        assertEquals(listOf(1, 2, 3, 4, 5, 6), rows.map { it.bucketOrder })
    }

    @Test
    fun rows_sortByTotalDescThenCategoryOrderThenBandOrder() {
        val list = listOf(
            m("a", "a.jpg", 10, 101),
            m("b", "b.png", 20, 0),
            m("c", "c.pdf", 30, 0),
            m("d", "d.pdf", 40, 0),
            m("e", "README", 50, 21),
        )
        val rows = CategoryDownloadCsv.rows(list)
        // 文档 2、图片 2 并列时按类型枚举顺序（文档在前、图片在后）；同类型内 0次 在 101次以上 前
        assertEquals(
            listOf(
                FileCategory.DOC, FileCategory.IMAGE, FileCategory.IMAGE, FileCategory.OTHER,
            ),
            rows.map { it.category },
        )
        assertEquals(listOf("0次", "0次", "101次以上", "21-50次"), rows.map { it.bucket })
        assertEquals(listOf(2, 1, 1, 1), rows.map { it.count })
    }

    @Test
    fun rows_negativeSizeClampedToZero_andBuildWritesBomEscaping() {
        val list = listOf(
            m("a", "a.pdf", -100, 0),
            m("b", "b.pdf", 50, 10),
        )
        val rows = CategoryDownloadCsv.rows(list)
        assertEquals(2, rows.size)
        assertEquals(listOf(1, 1), rows.map { it.count })
        assertEquals(listOf(0L, 50L), rows.map { it.totalBytes })
        assertEquals(listOf("50.0%", "50.0%"), rows.map { it.percent })

        val csv = CategoryDownloadCsv.build(list)
        assertTrue(csv.startsWith("\uFEFF"))
        val lines = csv.removePrefix("\uFEFF").trimEnd('\n').split('\n')
        assertEquals(3, lines.size)
        assertEquals("文件类型,下载次数档,文件数,总大小(字节),类型内占比", lines[0])
        assertEquals("文档,0次,1,0,50.0%", lines[1])
        assertEquals("文档,6-20次,1,50,50.0%", lines[2])
    }
}
