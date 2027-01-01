package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupBatchTest {

    private class FakeSource(private val folders: Map<String, List<RawItem>>) : PageSource {
        override fun listPage(folderId: String, startIndex: Int, count: Int): ListPageResult {
            val all = folders[folderId] ?: emptyList()
            if (startIndex >= all.size) return ListPageResult.Ok(ListPage(emptyList(), isEnd = true, nextIndex = startIndex))
            val end = minOf(all.size, startIndex + count)
            return ListPageResult.Ok(ListPage(all.subList(startIndex, end).toList(), isEnd = end >= all.size, nextIndex = end))
        }
    }

    private fun file(id: String, name: String, size: Long = 10) =
        RawItem.FileItem(FileEntry(fileId = id, name = name, folderId = "/", size = size, busId = 102, uploadTimeSec = 1_700_000_000L))

    private fun folder(id: String, name: String) = RawItem.FolderItem(folderId = id, name = name, parentFolderId = "/")

    private val now = 1_700_000_000L
    private val gA = GroupTarget(111L, "群A")
    private val gB = GroupTarget(222L, "群B")

    @Test
    fun multiGroup_aggregatesMatchesAndStampsGroupInfo() {
        val sources = mapOf(
            111L to FakeSource(mapOf("/" to listOf(file("a1", "a.pdf"), file("a2", "b.mp4")))),
            222L to FakeSource(mapOf("/" to listOf(file("b1", "c.pdf"), folder("d1", "资料")), "d1" to listOf(file("b2", "d.docx")))),
        )
        val r = GroupBatch.scan(
            groups = listOf(gA, gB),
            baseConfig = ScanConfig(types = setOf(FileCategory.DOC)),
            nowSec = now,
            sourceFactory = { g -> sources.getValue(g.code) },
        )
        assertFalse(r.cancelled)
        assertEquals(3, r.matched.size)
        assertEquals(listOf("a1", "b1", "b2"), r.matched.map { it.fileId })
        assertEquals(listOf(111L, 222L, 222L), r.matched.map { it.groupCode })
        assertEquals(listOf("群A", "群B", "群B"), r.matched.map { it.groupName })
        assertEquals(3, r.folders)
        assertEquals(4, r.files)
        assertEquals(2, r.groupStats.size)
        assertEquals(1, r.groupStats[0].matched)
        assertEquals(2, r.groupStats[1].matched)
        assertTrue(r.groupStats.all { it.ok })
        assertTrue(r.errors.isEmpty())
    }

    @Test
    fun baseConfigGroup_isReplacedByEachTarget() {
        val sources = mapOf(
            111L to FakeSource(mapOf("/" to listOf(file("a1", "a.pdf")))),
            222L to FakeSource(mapOf("/" to listOf(file("b1", "c.pdf")))),
        )
        val base = ScanConfig(groupCode = 999L, groupName = "不该出现")
        val r = GroupBatch.scan(listOf(gA, gB), base, now, { g -> sources.getValue(g.code) })
        assertEquals(setOf(111L, 222L), r.matched.map { it.groupCode }.toSet())
        assertEquals(setOf("群A", "群B"), r.matched.map { it.groupName }.toSet())
    }

    @Test
    fun errors_arePrefixedWithGroupName_andOtherGroupsContinue() {
        val bad = object : PageSource {
            override fun listPage(folderId: String, startIndex: Int, count: Int): ListPageResult =
                ListPageResult.Error("boom")
        }
        val good = FakeSource(mapOf("/" to listOf(file("b1", "c.pdf"))))
        val r = GroupBatch.scan(listOf(gA, gB), ScanConfig(), now, { g -> if (g.code == 111L) bad else good })
        assertEquals(1, r.matched.size)
        assertEquals("b1", r.matched[0].fileId)
        assertEquals(1, r.errors.size)
        assertTrue(r.errors[0].startsWith("[群A] "))
        assertTrue(r.errors[0].contains("boom"))
        assertFalse(r.groupStats[0].ok)
        assertTrue(r.groupStats[1].ok)
    }

    @Test
    fun sourceFactoryThrows_recordsErrorAndContinues() {
        val good = FakeSource(mapOf("/" to listOf(file("b1", "c.pdf"))))
        val r = GroupBatch.scan(listOf(gA, gB), ScanConfig(), now, { g ->
            if (g.code == 111L) throw IllegalStateException("factory boom") else good
        })
        assertEquals(1, r.matched.size)
        assertEquals(1, r.errors.size)
        assertTrue(r.errors[0].contains("[群A]"))
        assertTrue(r.errors[0].contains("factory boom"))
        assertEquals(2, r.groupStats.size)
        assertEquals(1, r.groupStats[0].errors)
        assertFalse(r.groupStats[0].ok)
    }

    @Test
    fun cancellation_betweenGroups_stopsEarly() {
        val sources = mapOf(
            111L to FakeSource(mapOf("/" to listOf(file("a1", "a.pdf")))),
            222L to FakeSource(mapOf("/" to listOf(file("b1", "c.pdf")))),
        )
        var calls = 0
        val r = GroupBatch.scan(
            groups = listOf(gA, gB),
            baseConfig = ScanConfig(),
            nowSec = now,
            sourceFactory = { g ->
                calls++
                sources.getValue(g.code)
            },
            isCancelled = { calls >= 1 },
        )
        assertTrue(r.cancelled)
        assertEquals(1, r.groupStats.size)
        assertTrue(r.matched.isEmpty())
    }

    @Test
    fun cancellationInsideGroup_keepsPartialAndSkipsNextGroup() {
        // 第一页拿到之后立刻取消：已扫到的那一页保留，后面的群不再扫
        val many = (1..150).map { file("f$it", "n$it.pdf") }
        var flag = false
        val src = object : PageSource {
            override fun listPage(folderId: String, startIndex: Int, count: Int): ListPageResult {
                if (startIndex >= many.size) return ListPageResult.Ok(ListPage(emptyList(), isEnd = true, nextIndex = startIndex))
                val end = minOf(many.size, startIndex + count)
                flag = true
                return ListPageResult.Ok(ListPage(many.subList(startIndex, end).toList(), isEnd = end >= many.size, nextIndex = end))
            }
        }
        val r = GroupBatch.scan(listOf(gA, gB), ScanConfig(), now, { src }, isCancelled = { flag })
        assertTrue(r.cancelled)
        assertEquals(1, r.groupStats.size)
        assertEquals("群A", r.groupStats[0].name)
        assertEquals(100, r.matched.size)
        assertTrue(r.matched.all { it.groupCode == 111L })
    }

    @Test
    fun progress_reportsTotalDoneAndCurrentGroup() {
        val sources = mapOf(
            111L to FakeSource(mapOf("/" to listOf(file("a1", "a.pdf")))),
            222L to FakeSource(mapOf("/" to listOf(file("b1", "c.pdf")))),
        )
        val events = ArrayList<BatchProgress>()
        GroupBatch.scan(listOf(gA, gB), ScanConfig(), now, { g -> sources.getValue(g.code) }, onProgress = { events.add(it) })
        assertTrue(events.isNotEmpty())
        val last = events.last()
        assertEquals(2, last.groupsTotal)
        assertEquals(2, last.groupsDone)
        assertEquals(2, last.matched)
        assertEquals(2, last.filesSeen)
        assertTrue(events.any { it.currentGroupName == "群B" })
        assertTrue(events.any { it.groupsDone == 0 && it.currentGroupCode == 111L })
    }

    @Test
    fun emptyGroups_returnsEmptyResult() {
        val r = GroupBatch.scan(emptyList(), ScanConfig(), now, { throw IllegalStateException("不该被调用") })
        assertTrue(r.matched.isEmpty())
        assertEquals(0, r.folders)
        assertEquals(0, r.files)
        assertTrue(r.groupStats.isEmpty())
        assertFalse(r.cancelled)
    }

    @Test
    fun singleGroup_worksSameAsOldSingleGroupScan() {
        val src = FakeSource(mapOf("/" to listOf(file("a1", "a.pdf"))))
        val r = GroupBatch.scan(listOf(gA), ScanConfig(), now, { src })
        assertEquals(1, r.matched.size)
        assertEquals(1, r.groupStats.size)
        assertEquals("群A", r.matched[0].groupName)
    }

    // ---------- v1.0.8：maxResults 所有群合计 ----------

    // ---------- 只抓新文件过滤后重算各群统计（v1.2.1） ----------

    private fun match(id: String, groupCode: Long, groupName: String, size: Long = 10) = MatchEntry(
        fileId = id,
        name = "$id.pdf",
        folderPath = "",
        category = FileCategory.DOC,
        size = size,
        busId = 102,
        uploader = "u",
        uploadTimeSec = now,
        md5 = "",
        groupCode = groupCode,
        groupName = groupName,
    )

    @Test
    fun recountStats_usesFilteredMatchesPerGroup() {
        val stats = listOf(
            GroupStat(code = 111L, name = "群A", folders = 3, files = 9, matched = 5, matchedBytes = 500, errors = 1, ok = false),
            GroupStat(code = 222L, name = "群B", folders = 2, files = 4, matched = 2, matchedBytes = 200, errors = 0, ok = true),
        )
        // 只抓新文件：群A 只剩 2 个（30+70），群B 全被剔除 → 命中 0
        val kept = listOf(match("a1", 111L, "群A", 30), match("a2", 111L, "群A", 70))
        val r = GroupBatch.recountStats(stats, kept)
        assertEquals(2, r.size)
        assertEquals(2, r[0].matched)
        assertEquals(100L, r[0].matchedBytes)
        // 其余扫描统计原样保留
        assertEquals(3, r[0].folders)
        assertEquals(9, r[0].files)
        assertEquals(1, r[0].errors)
        assertFalse(r[0].ok)
        assertEquals(0, r[1].matched)
        assertEquals(0L, r[1].matchedBytes)
        assertEquals(2, r[1].folders)
        assertEquals(4, r[1].files)
        assertTrue(r[1].ok)
        // 一个都没剩：所有群命中归零，统计条数不变
        val none = GroupBatch.recountStats(stats, emptyList())
        assertTrue(none.all { it.matched == 0 && it.matchedBytes == 0L })
        // 空统计原样返回
        assertTrue(GroupBatch.recountStats(emptyList(), kept).isEmpty())
    }

    @Test
    fun maxResults_isSharedAcrossGroups_andStopsFurtherGroups() {
        val sources = mapOf(
            111L to FakeSource(mapOf("/" to listOf(file("a1", "a.pdf"), file("a2", "b.pdf"), file("a3", "c.pdf")))),
            222L to FakeSource(mapOf("/" to listOf(file("b1", "d.pdf"), file("b2", "e.pdf")))),
        )
        val r = GroupBatch.scan(listOf(gA, gB), ScanConfig(maxResults = 4), now, { g -> sources.getValue(g.code) })
        assertEquals(4, r.matched.size)
        assertTrue(r.hitMaxResults)
        assertEquals(listOf("a1", "a2", "a3", "b1"), r.matched.map { it.fileId })
        assertEquals(2, r.groupStats.size)

        // 上限比第一个群的命中还少：第二个群根本不会扫
        val r2 = GroupBatch.scan(listOf(gA, gB), ScanConfig(maxResults = 2), now, { g -> sources.getValue(g.code) })
        assertEquals(listOf("a1", "a2"), r2.matched.map { it.fileId })
        assertTrue(r2.hitMaxResults)
        assertEquals(1, r2.groupStats.size)
    }

    // ---------- v1.3.4：每群最多抓前 N 个 ----------

    @Test
    fun perGroupLimit_capsEachGroupAndKeepsScanningNextGroups() {
        val sources = mapOf(
            111L to FakeSource(mapOf("/" to listOf(file("a1", "a.pdf"), file("a2", "b.pdf"), file("a3", "c.pdf")))),
            222L to FakeSource(mapOf("/" to listOf(file("b1", "d.pdf"), file("b2", "e.pdf"), file("b3", "f.pdf")))),
        )
        val r = GroupBatch.scan(listOf(gA, gB), ScanConfig(perGroupLimit = 2), now, { g -> sources.getValue(g.code) })
        assertEquals(listOf("a1", "a2", "b1", "b2"), r.matched.map { it.fileId })
        assertEquals(2, r.groupStats.size)
        assertEquals(2, r.groupStats[0].matched)
        assertEquals(2, r.groupStats[1].matched)
        // 只是每个群到量，不是全局提前结束
        assertFalse(r.hitMaxResults)
    }

    @Test
    fun perGroupLimit_withGlobalMaxResults_bothLimitsApply() {
        val sources = mapOf(
            111L to FakeSource(mapOf("/" to listOf(file("a1", "a.pdf"), file("a2", "b.pdf"), file("a3", "c.pdf")))),
            222L to FakeSource(mapOf("/" to listOf(file("b1", "d.pdf"), file("b2", "e.pdf"), file("b3", "f.pdf")))),
        )
        // 每群最多 2，全局最多 3 → 第一群 2 个，第二群只剩 1 个名额
        val r = GroupBatch.scan(
            listOf(gA, gB), ScanConfig(perGroupLimit = 2, maxResults = 3), now, { g -> sources.getValue(g.code) },
        )
        assertEquals(listOf("a1", "a2", "b1"), r.matched.map { it.fileId })
        assertTrue(r.hitMaxResults)
        assertEquals(2, r.groupStats.size)
        assertEquals(2, r.groupStats[0].matched)
        assertEquals(1, r.groupStats[1].matched)

        // 每群上限比全局大时按全局来
        val r2 = GroupBatch.scan(
            listOf(gA, gB), ScanConfig(perGroupLimit = 99, maxResults = 4), now, { g -> sources.getValue(g.code) },
        )
        assertEquals(listOf("a1", "a2", "a3", "b1"), r2.matched.map { it.fileId })
        assertTrue(r2.hitMaxResults)
        // 每群上限 0 = 不限（老行为）
        val r3 = GroupBatch.scan(listOf(gA, gB), ScanConfig(maxResults = 5), now, { g -> sources.getValue(g.code) })
        assertEquals(5, r3.matched.size)
    }
}
