package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanEngineTest {

    private class FakeSource(
        private val folders: Map<String, List<RawItem>>,
        private val failOnce: MutableSet<String> = mutableSetOf(),
        private val alwaysFail: Set<String> = emptySet(),
    ) : PageSource {
        val calls = ArrayList<String>()

        override fun listPage(folderId: String, startIndex: Int, count: Int): ListPageResult {
            calls.add("$folderId@$startIndex")
            val key = "$folderId@$startIndex"
            if (folderId in alwaysFail) return ListPageResult.Error("boom")
            if (failOnce.remove(key)) return ListPageResult.Error("transient")
            val all = folders[folderId] ?: emptyList()
            if (startIndex >= all.size) return ListPageResult.Ok(ListPage(emptyList(), isEnd = true, nextIndex = startIndex))
            val end = minOf(all.size, startIndex + count)
            val items = all.subList(startIndex, end)
            return ListPageResult.Ok(ListPage(items.toList(), isEnd = end >= all.size, nextIndex = end))
        }
    }

    private fun file(id: String, name: String, size: Long = 10) =
        RawItem.FileItem(FileEntry(fileId = id, name = name, folderId = "/", size = size, busId = 102, uploadTimeSec = 1_700_000_000L))

    private fun folder(id: String, name: String) = RawItem.FolderItem(folderId = id, name = name, parentFolderId = "/")

    private val now = 1_700_000_000L

    @Test
    fun recursiveScan_visitsNestedFoldersAndBuildsPaths() {
        val root = listOf(
            file("f1", "a.pdf"),
            folder("d1", "资料"),
            folder("d2", "图片"),
        )
        val d1 = listOf(file("f2", "b.pdf"), folder("d11", "子目录"))
        val d2 = listOf(file("f3", "c.png"))
        val d11 = listOf(file("f4", "d.docx"))
        val src = FakeSource(mapOf("/" to root, "d1" to d1, "d2" to d2, "d11" to d11))

        val cfg = ScanConfig(types = setOf(FileCategory.DOC, FileCategory.IMAGE))
        val r = ScanEngine.scan(cfg, now, src)

        assertFalse(r.cancelled)
        assertEquals(4, r.folders)
        assertEquals(4, r.files)
        assertEquals(4, r.matched.size)
        val byId = r.matched.associateBy { it.fileId }
        assertEquals("", byId.getValue("f1").folderPath)
        assertEquals("/资料", byId.getValue("f2").folderPath)
        assertEquals("/资料/子目录", byId.getValue("f4").folderPath)
        assertEquals("/图片", byId.getValue("f3").folderPath)
        assertEquals(FileCategory.IMAGE, byId.getValue("f3").category)
        assertTrue(r.errors.isEmpty())
    }

    @Test
    fun nonRecursive_onlyRootFolder() {
        val src = FakeSource(
            mapOf(
                "/" to listOf(file("f1", "a.pdf"), folder("d1", "资料")),
                "d1" to listOf(file("f2", "b.pdf")),
            ),
        )
        val r = ScanEngine.scan(ScanConfig(recursive = false), now, src)
        assertEquals(1, r.folders)
        assertEquals(1, r.files)
        assertEquals(listOf("f1"), r.matched.map { it.fileId })
        assertFalse(src.calls.any { it.startsWith("d1@") })
    }

    @Test
    fun paging_readsAllPages() {
        val many = (1..5).map { file("f$it", "n$it.pdf") }
        val src = FakeSource(mapOf("/" to many))
        val r = ScanEngine.scan(ScanConfig(), now, src, pageSize = 2)
        assertEquals(5, r.matched.size)
        assertEquals(listOf("/@0", "/@2", "/@4"), src.calls)
    }

    @Test
    fun transientError_isRetriedOnce() {
        val src = FakeSource(
            mapOf("/" to listOf(file("f1", "a.pdf"))),
            failOnce = mutableSetOf("/@0"),
        )
        val r = ScanEngine.scan(ScanConfig(), now, src)
        assertEquals(1, r.matched.size)
        assertTrue(r.errors.isEmpty())
        assertEquals(listOf("/@0", "/@0"), src.calls)
    }

    @Test
    fun persistentError_recordsErrorAndContinuesOtherFolders() {
        val src = FakeSource(
            mapOf(
                "/" to listOf(file("f1", "a.pdf"), folder("bad", "坏目录"), folder("ok", "好目录")),
                "bad" to listOf(file("f2", "b.pdf")),
                "ok" to listOf(file("f3", "c.pdf")),
            ),
            alwaysFail = setOf("bad"),
        )
        val r = ScanEngine.scan(ScanConfig(), now, src)
        assertEquals(1, r.errors.size)
        assertTrue(r.errors[0].contains("坏目录"))
        assertEquals(setOf("f1", "f3"), r.matched.map { it.fileId }.toSet())
    }

    @Test
    fun duplicateFileId_isCountedOnce() {
        val src = FakeSource(
            mapOf(
                "/" to listOf(file("dup", "a.pdf"), file("dup", "a.pdf"), file("u", "b.pdf")),
            ),
        )
        val r = ScanEngine.scan(ScanConfig(), now, src)
        assertEquals(3, r.files)
        assertEquals(2, r.matched.size)
    }

    @Test
    fun folderLoop_isDetectedByVisitedSet() {
        // 文件夹互相引用成环：/ → d1 → d2 → d1，不应死循环
        val src = FakeSource(
            mapOf(
                "/" to listOf(folder("d1", "一")),
                "d1" to listOf(folder("d2", "二"), file("f1", "a.pdf")),
                "d2" to listOf(folder("d1", "回到一"), file("f2", "b.pdf")),
            ),
        )
        val r = ScanEngine.scan(ScanConfig(), now, src)
        assertEquals(3, r.folders)
        assertEquals(2, r.matched.size)
    }

    @Test
    fun maxFolders_stopsAndReports() {
        val src = FakeSource(
            mapOf(
                "/" to listOf(folder("d1", "一"), folder("d2", "二"), folder("d3", "三")),
                "d1" to listOf(file("f1", "a.pdf")),
                "d2" to listOf(file("f2", "b.pdf")),
                "d3" to listOf(file("f3", "c.pdf")),
            ),
        )
        val r = ScanEngine.scan(ScanConfig(), now, src, maxFolders = 2)
        assertEquals(2, r.folders)
        assertTrue(r.errors.any { it.contains("文件夹上限") })
        assertTrue(r.matched.size <= 2)
    }

    @Test
    fun cancellation_stopsScan() {
        val src = FakeSource(
            mapOf("/" to (1..10).map { file("f$it", "n$it.pdf") }),
        )
        var count = 0
        val r = ScanEngine.scan(ScanConfig(), now, src, pageSize = 2, isCancelled = { ++count > 2 })
        assertTrue(r.cancelled)
        assertTrue(r.matched.size <= 4)
    }

    @Test
    fun progress_isReportedAndDoesNotCrash() {
        val src = FakeSource(mapOf("/" to listOf(file("f1", "a.pdf"), file("f2", "b.mp4"))))
        val events = ArrayList<ScanProgress>()
        ScanEngine.scan(ScanConfig(types = setOf(FileCategory.DOC)), now, src, onProgress = { events.add(it) })
        assertTrue(events.isNotEmpty())
        assertEquals(1, events.last().matched)
        assertEquals(2, events.last().filesSeen)
    }

    @Test
    fun keywordAndExclude_applyInScan() {
        val src = FakeSource(
            mapOf("/" to listOf(file("1", "数学讲义.pdf"), file("2", "数学答案.pdf"), file("3", "英语.pdf"))),
        )
        val r = ScanEngine.scan(ScanConfig(keyword = "数学", excludeKeyword = "答案"), now, src)
        assertEquals(listOf("1"), r.matched.map { it.fileId })
    }

    @Test
    fun scan_stampsGroupInfoFromConfigOnMatches() {
        val src = FakeSource(mapOf("/" to listOf(file("f1", "a.pdf"))))
        val cfg = ScanConfig(groupCode = 1057026802L, groupName = "roblox脚本群2")
        val r = ScanEngine.scan(cfg, now, src)
        assertEquals(1, r.matched.size)
        assertEquals(1057026802L, r.matched[0].groupCode)
        assertEquals("roblox脚本群2", r.matched[0].groupName)
    }

    @Test
    fun pathKeyword_limitsMatchesToFoldersWhosePathContainsIt() {
        val src = FakeSource(
            mapOf(
                "/" to listOf(file("f1", "root.pdf"), folder("d1", "资料"), folder("d2", "图片")),
                "d1" to listOf(file("f2", "b.pdf"), folder("d11", "子目录")),
                "d2" to listOf(file("f3", "c.pdf")),
                "d11" to listOf(file("f4", "d.docx")),
            ),
        )
        val r = ScanEngine.scan(ScanConfig(pathKeyword = "资料"), now, src)
        assertEquals(setOf("f2", "f4"), r.matched.map { it.fileId }.toSet())
        // 扫描本身没被裁掉：所有目录/文件都读到了
        assertEquals(4, r.files)
    }

    @Test
    fun uploaderKeyword_filtersByUploader() {
        val a = RawItem.FileItem(FileEntry(fileId = "u1", name = "a.pdf", folderId = "/", size = 1, busId = 1, uploader = "张三", uploadTimeSec = now))
        val b = RawItem.FileItem(FileEntry(fileId = "u2", name = "b.pdf", folderId = "/", size = 1, busId = 1, uploader = "李四", uploadTimeSec = now))
        val src = FakeSource(mapOf("/" to listOf(a, b)))
        val r = ScanEngine.scan(ScanConfig(uploaderKeyword = "张三"), now, src)
        assertEquals(listOf("u1"), r.matched.map { it.fileId })
    }

    @Test
    fun statsByCategory_countsAndBytes() {
        val list = listOf(
            MatchEntry("1", "a.pdf", "", FileCategory.DOC, 100, 102),
            MatchEntry("2", "b.docx", "", FileCategory.DOC, 50, 102),
            MatchEntry("3", "c.mp4", "", FileCategory.VIDEO, 1000, 102),
        )
        val stats = ScanEngine.statsByCategory(list)
        assertEquals(2 to 150L, stats[FileCategory.DOC])
        assertEquals(1 to 1000L, stats[FileCategory.VIDEO])
        assertFalse(stats.containsKey(FileCategory.AUDIO))
    }

    // ---------- v1.0.8：最多抓前 N 个（maxResults） ----------

    @Test
    fun maxResults_capsAndStopsEarly() {
        val many = (1..5).map { file("f$it", "n$it.pdf") }
        val src = FakeSource(mapOf("/" to many))
        val r = ScanEngine.scan(ScanConfig(maxResults = 2), now, src, pageSize = 2)
        assertEquals(2, r.matched.size)
        assertTrue(r.hitMaxResults)
        // 第 1 页就凑满 2 个：后面的页不再请求
        assertEquals(listOf("/@0"), src.calls)

        // 上限设得很大 = 照常全扫，不算触顶
        val src2 = FakeSource(mapOf("/" to many))
        val r2 = ScanEngine.scan(ScanConfig(maxResults = 99), now, src2, pageSize = 2)
        assertEquals(5, r2.matched.size)
        assertFalse(r2.hitMaxResults)
        assertEquals(listOf("/@0", "/@2", "/@4"), src2.calls)
    }

    // ---------- v1.2.0：跳过这些目录（剪枝） ----------

    @Test
    fun pruneFolder_skipsWholeSubtree() {
        val root = listOf(folder("d1", "备份"), folder("d2", "资料"), file("f1", "a.pdf"))
        val d1 = listOf(file("f2", "bak.pdf"), folder("d11", "深层"))
        val d11 = listOf(file("f3", "deep.pdf"))
        val d2 = listOf(file("f4", "keep.pdf"))
        val folders = mapOf("/" to root, "d1" to d1, "d11" to d11, "d2" to d2)

        // 命中「备份」：/备份 整棵子树（含更深层）都不请求、不命中
        val src = FakeSource(folders)
        val r = ScanEngine.scan(ScanConfig(pruneKeywords = "备份"), now, src)
        assertEquals(listOf("f1", "f4"), r.matched.map { it.fileId })
        assertEquals(2, r.folders) // 只算了 根 + /资料
        assertTrue(src.calls.none { it.startsWith("d1@") || it.startsWith("d11@") })
        assertTrue(r.errors.isEmpty())

        // 按路径词剪：只剪 /备份/深层，/备份 本身照常扫
        val src2 = FakeSource(folders)
        val r2 = ScanEngine.scan(ScanConfig(pruneKeywords = "备份/深层"), now, src2)
        assertEquals(listOf("f1", "f2", "f4"), r2.matched.map { it.fileId })
        assertTrue(src2.calls.any { it.startsWith("d1@") })
        assertTrue(src2.calls.none { it.startsWith("d11@") })

        // 不配跳过目录：全部照常扫
        val src3 = FakeSource(folders)
        val r3 = ScanEngine.scan(ScanConfig(), now, src3)
        assertEquals(4, r3.matched.size)
        assertTrue(src3.calls.any { it.startsWith("d11@") })
    }

    // ---------- v1.3.0：最大目录深度 ----------

    @Test
    fun maxDepth_limitsSubfolderDepth() {
        val root = listOf(file("f1", "a.pdf"), folder("d1", "资料"), folder("d2", "图片"))
        val d1 = listOf(file("f2", "b.pdf"), folder("d11", "深层"))
        val d2 = listOf(file("f3", "c.png"))
        val d11 = listOf(file("f4", "d.docx"))
        val folders = mapOf("/" to root, "d1" to d1, "d2" to d2, "d11" to d11)

        // 只下探 1 层：扫 根 + /资料 + /图片，不进 /资料/深层
        val src1 = FakeSource(folders)
        val r1 = ScanEngine.scan(ScanConfig(maxDepth = 1), now, src1)
        assertEquals(listOf("f1", "f2", "f3"), r1.matched.map { it.fileId })
        assertEquals(3, r1.folders)
        assertTrue(src1.calls.none { it.startsWith("d11@") })
        assertTrue(r1.errors.isEmpty())

        // 2 层：全部扫到
        val src2 = FakeSource(folders)
        val r2 = ScanEngine.scan(ScanConfig(maxDepth = 2), now, src2)
        assertEquals(4, r2.matched.size)
        assertEquals(4, r2.folders)
        assertTrue(src2.calls.any { it.startsWith("d11@") })

        // 0 = 不限（和默认一样）
        val src3 = FakeSource(folders)
        val r3 = ScanEngine.scan(ScanConfig(maxDepth = 0), now, src3)
        assertEquals(4, r3.matched.size)
    }

    // ---------- v1.3.0：单群扫描限时 ----------

    @Test
    fun maxScanSeconds_stopsWhenClockPassesLimit() {
        val root = listOf(file("f0", "root.pdf"), folder("d1", "资料"), folder("d2", "图片"))
        val d1 = listOf(file("f1", "a.pdf"))
        val d2 = listOf(file("f2", "b.pdf"))
        val folders = mapOf("/" to root, "d1" to d1, "d2" to d2)

        // 假时钟：每次读表前进 1 秒；上限 3 秒 → 扫完根目录后再进下一层就超时
        var t = 0L
        val r = ScanEngine.scan(ScanConfig(maxScanSeconds = 3), now, FakeSource(folders), clock = { t += 1000; t })
        assertFalse(r.cancelled)
        assertTrue(r.errors.any { it.contains("时长上限") && it.contains("3") })
        assertEquals(1, r.folders)
        assertEquals(listOf("f0"), r.matched.map { it.fileId })
        assertTrue(r.elapsedMs >= 3000L)

        // 0 = 不限时：全扫
        val r2 = ScanEngine.scan(ScanConfig(maxScanSeconds = 0), now, FakeSource(folders))
        assertEquals(3, r2.matched.size)
        assertTrue(r2.errors.isEmpty())
    }
}
