package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryCsvTest {

    private fun m(
        fileId: String,
        name: String,
        groupCode: Long = 111L,
        groupName: String = "学习群",
        folderPath: String = "/资料",
        uploader: String = "张三",
        size: Long = 123,
        md5: String = "abc",
    ) = MatchEntry(
        fileId = fileId,
        name = name,
        folderPath = folderPath,
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = uploader,
        uploadTimeSec = 1_700_000_000L,
        md5 = md5,
        groupCode = groupCode,
        groupName = groupName,
    )

    @Test
    fun toCsv_hasBomHeaderAndGroupColumns() {
        val csv = SummaryCsv.toCsv(listOf(m("f1", "a.pdf"), m("f2", "b.docx", groupCode = 222L, groupName = "二群")))
        assertTrue(csv.startsWith("\uFEFF" + SummaryCsv.HEADER + "\n"))
        assertTrue(SummaryCsv.HEADER.contains("群号,群名"))
        val lines = csv.trim().split("\n")
        assertEquals(3, lines.size)
        assertTrue(lines[1].startsWith("111,学习群,a.pdf,123,张三,"))
        assertTrue(lines[1].contains(",/资料,文档,abc,f1,已命中"))
        assertTrue(lines[2].startsWith("222,二群,b.docx,"))
    }

    @Test
    fun toCsv_escapesCommasQuotesAndNewlines_andDefaultsForBlankGroupAndFolder() {
        val csv = SummaryCsv.toCsv(
            listOf(
                m("id,1", "a,\"b\"\nc.pdf", groupCode = 0L, groupName = "", folderPath = "", md5 = ""),
            ),
            status = "下载失败",
        )
        assertTrue(csv.contains("0,群,\"a,\"\"b\"\"\nc.pdf\",123,张三,"))
        assertTrue(csv.contains(",/,文档,,\"id,1\",下载失败\n"))
    }

    @Test
    fun toCsv_emptyList_hasOnlyHeader() {
        assertEquals("\uFEFF" + SummaryCsv.HEADER + "\n", SummaryCsv.toCsv(emptyList()))
    }

    @Test
    fun v161_retryMatches_prefersStoredGrabMatches_andFallsBackToTasks() {
        val grabMatch = m("old-1", "旧抓取.pdf")
        val taskMatch = m("task-1", "重试任务.pdf")
        val tasks = listOf(DownloadTask(taskMatch, "群_1/文档", "重试任务.pdf"))
        // 正常：用上次抓取的全量命中，不受之后新扫描影响
        assertEquals(listOf(grabMatch), SummaryCsv.retryMatches(listOf(grabMatch), tasks))
        // 没有记录全量命中时退回本次重试任务的命中，不返回空
        assertEquals(listOf(taskMatch), SummaryCsv.retryMatches(emptyList(), tasks))
        assertTrue(SummaryCsv.retryMatches(emptyList(), emptyList()).isEmpty())
    }
}
