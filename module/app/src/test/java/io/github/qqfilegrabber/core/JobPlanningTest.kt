package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JobPlanningTest {

    private fun m(id: String, size: Long, t: Long = 100, md5: String = "", name: String = "$id.pdf") = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = "u",
        uploadTimeSec = t,
        md5 = md5,
    )

    private fun task(match: MatchEntry) = DownloadTask(match, "群_1/文档", match.name)

    // ---------- 排序 ----------

    @Test
    fun sort_bySizeAndTime_defaultKeepsOrder() {
        val list = listOf(m("a", 300, t = 10), m("b", 100, t = 30), m("c", 200, t = 20))
        assertEquals(listOf("a", "c", "b"), JobPlanner.sort(list, SortMode.SIZE_DESC.key).map { it.fileId })
        assertEquals(listOf("b", "c", "a"), JobPlanner.sort(list, SortMode.SIZE_ASC.key).map { it.fileId })
        assertEquals(listOf("b", "c", "a"), JobPlanner.sort(list, SortMode.TIME_DESC.key).map { it.fileId })
        // 默认 / 未知 key：原样返回同一顺序
        assertEquals(listOf("a", "b", "c"), JobPlanner.sort(list, "").map { it.fileId })
        assertEquals(listOf("a", "b", "c"), JobPlanner.sort(list, "bogus").map { it.fileId })
        // 不改原列表
        assertEquals(listOf("a", "b", "c"), list.map { it.fileId })
    }

    @Test
    fun sort_ties_breakByName() {
        val list = listOf(m("2", 100, name = "b.pdf"), m("1", 100, name = "a.pdf"))
        assertEquals(listOf("1", "2"), JobPlanner.sort(list, "size_desc").map { it.fileId })
    }

    @Test
    fun sortMode_fromKeyAndLabel() {
        assertEquals(SortMode.DEFAULT, SortMode.fromKey(""))
        assertEquals(SortMode.DEFAULT, SortMode.fromKey(null))
        assertEquals(SortMode.DEFAULT, SortMode.fromKey("nope"))
        assertEquals(SortMode.SIZE_ASC, SortMode.fromKey("size_asc"))
        assertEquals("大到小", SortMode.labelOf("size_desc"))
        assertEquals("默认顺序", SortMode.labelOf(""))
    }

    // ---------- 去重 ----------

    @Test
    fun dedupe_byMd5CaseInsensitive_keepsFirst() {
        val list = listOf(
            m("a", 100, md5 = "ABCD", name = "a.pdf"),
            m("b", 100, md5 = "abcd", name = "b.pdf"),   // 同 MD5（大小写不同）→ 丢
            m("c", 100, md5 = "FFFF", name = "c.pdf"),   // 不同 MD5 → 留
        )
        assertEquals(listOf("a", "c"), JobPlanner.dedupe(list).map { it.fileId })
    }

    @Test
    fun dedupe_withoutMd5_fallsBackToNameAndSize() {
        val list = listOf(
            m("a", 100, md5 = "", name = "Report.pdf"),
            m("b", 100, md5 = "", name = "report.pdf"),  // 同名（忽略大小写）+ 同大小 → 丢
            m("c", 200, md5 = "", name = "report.pdf"),  // 同大小不同 → 留（大小不同）
            m("d", 100, md5 = "", name = "other.pdf"),   // 名字不同 → 留
        )
        assertEquals(listOf("a", "c", "d"), JobPlanner.dedupe(list).map { it.fileId })
    }

    // ---------- 体积预算 ----------

    @Test
    fun applyBudget_skipsOversizedAndKeepsGoing() {
        val tasks = listOf(task(m("a", 80)), task(m("b", 30)), task(m("c", 10)), task(m("d", 60)))
        assertEquals(listOf("a", "c"), JobPlanner.applyBudget(tasks, 100).map { it.match.fileId })
        // 0 / 负数 = 不限
        assertEquals(4, JobPlanner.applyBudget(tasks, 0).size)
        assertEquals(4, JobPlanner.applyBudget(tasks, -5).size)
        // 单个比预算还大：直接跳过，不选
        assertEquals(listOf("b", "c"), JobPlanner.applyBudget(tasks, 50).map { it.match.fileId })
        // 150：a(80)+b(30)+c(10)=120 都放得下，d(60) 放不下跳过
        assertEquals(listOf("a", "b", "c"), JobPlanner.applyBudget(tasks, 150).map { it.match.fileId })
        assertTrue(JobPlanner.applyBudget(emptyList(), 100).isEmpty())
    }
}
