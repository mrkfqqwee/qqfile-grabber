package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanStatsTest {

    private fun m(name: String) = MatchEntry("id-" + name, name, "", FileCategory.OTHER, 1, 102)

    @Test
    fun countsLowercaseAndSortsByCountThenName() {
        val list = listOf(
            m("a.pdf"), m("b.PDF"), m("c.pdf"), m("d.zip"), m("e.zip"),
            m("README"), m("Makefile"), m("f.png"),
        )
        assertEquals(
            listOf("pdf" to 3, "zip" to 2, "无后缀" to 2, "png" to 1),
            ScanStats.topExtensions(list, limit = 8),
        )
    }

    @Test
    fun limitAndEmpty() {
        val list = listOf(m("a.pdf"), m("b.png"), m("c.zip"))
        // 数量相同按扩展名升序；limit 截断
        assertEquals(listOf("pdf" to 1, "png" to 1), ScanStats.topExtensions(list, limit = 2))
        assertTrue(ScanStats.topExtensions(emptyList()).isEmpty())
        assertTrue(ScanStats.topExtensions(list, limit = 0).isEmpty())
        assertTrue(ScanStats.topExtensions(list, limit = -1).isEmpty())
    }

    @Test
    fun multiDotAndOddNames() {
        val list = listOf(m("备份.tar.gz"), m("v1.2"), m("."), m("  "))
        // 备份.tar.gz → gz；v1.2 → 2；"." 和空白 → 无后缀（共 2 个）
        assertEquals(listOf("无后缀" to 2, "2" to 1, "gz" to 1), ScanStats.topExtensions(list))
    }

    @Test
    fun v179_topExtensions_followsNfkcSwitch() {
        val list = listOf(m("报告．ＰＤＦ"), m("报告2.pdf"), m("图．ＰＮＧ"), m("README"))
        // NFKC 开：全角点 + 全角字母先归一化，报告．ＰＤＦ 归 pdf、图．ＰＮＧ 归 png，无后缀只剩 README
        assertEquals(
            listOf("pdf" to 2, "png" to 1, "无后缀" to 1),
            ScanStats.topExtensions(list, limit = 8, nfkc = true),
        )
        // NFKC 关（默认）：全角点不识别，两个全角文件名 + README 都归无后缀，pdf 只剩 1 个
        assertEquals(
            listOf("无后缀" to 3, "pdf" to 1),
            ScanStats.topExtensions(list, limit = 8),
        )
    }

    // ---------- v1.3.0：上传者 Top ----------

    private fun up(name: String, uploader: String) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = 1, busId = 102, uploader = uploader,
    )

    @Test
    fun topUploaders_countsBlankAsUnknownAndSortsByCountThenName() {
        val list = listOf(
            up("a.pdf", "bob"), up("b.pdf", "bob"),
            up("c.pdf", "amy"), up("d.pdf", "amy"),
            up("e.pdf", ""), up("f.pdf", "   "),
            up("g.pdf", "cat"),
            up("h.pdf", " amy "),
        )
        assertEquals(
            listOf("amy" to 3, "bob" to 2, "未知上传者" to 2, "cat" to 1),
            ScanStats.topUploaders(list, limit = 8),
        )
        assertEquals(listOf("amy" to 3, "bob" to 2), ScanStats.topUploaders(list, limit = 2))
    }

    @Test
    fun topUploaders_emptyAndZeroLimit() {
        assertTrue(ScanStats.topUploaders(emptyList()).isEmpty())
        val list = listOf(up("a.pdf", "x"))
        assertTrue(ScanStats.topUploaders(list, limit = 0).isEmpty())
        assertTrue(ScanStats.topUploaders(list, limit = -1).isEmpty())
        assertEquals(listOf("未知上传者" to 1), ScanStats.topUploaders(listOf(up("a.pdf", ""))))
    }

    @Test
    fun v1728_topExtensionsAndUploaders_keepRealSentinelNamesSeparate() {
        // 真实扩展名 .无后缀 与无后缀 README 分开计数：真实后缀 2 个排前，README 与 pdf 各 1 个，
        // 同数量时显示名「无后缀」按真实扩展名在前、空后缀在后，结果确定
        val exts = ScanStats.topExtensions(
            listOf(m("a.无后缀"), m("README"), m("b.无后缀"), m("c.pdf")),
        )
        assertEquals(listOf("无后缀" to 2, "pdf" to 1, "无后缀" to 1), exts)

        // 真实上传者「未知上传者」与空上传者分开计数：各 2 个，不能合并成 4 个
        val ups = ScanStats.topUploaders(
            listOf(
                up("1.pdf", ""), up("2.pdf", "   "),
                up("3.pdf", "未知上传者"), up("4.pdf", " 未知上传者 "),
                up("5.pdf", "阿明"),
            ),
        )
        assertEquals(listOf("未知上传者" to 2, "未知上传者" to 2, "阿明" to 1), ups)
    }

    // ---------- v1.3.2：预览只看未下载 ----------

    @Test
    fun onlyUndone_filtersDoneAndKeepsOriginalOrder() {
        val list = listOf(up("a.pdf", "x"), up("b.pdf", "x"), up("c.pdf", "x"), up("d.pdf", "x"))
        val done = setOf("id-b.pdf", "id-d.pdf")
        val left = ScanStats.onlyUndone(list) { it.fileId in done }
        assertEquals(listOf("id-a.pdf", "id-c.pdf"), left.map { it.fileId })
    }

    @Test
    fun onlyUndone_allDoneOrAllUndoneAndEmpty() {
        val list = listOf(up("a.pdf", "x"), up("b.pdf", "x"))
        assertTrue(ScanStats.onlyUndone(list) { true }.isEmpty())
        assertEquals(list, ScanStats.onlyUndone(list) { false })
        assertTrue(ScanStats.onlyUndone(emptyList()) { true }.isEmpty())
    }

    // ---------- v1.4.6：重复文件统计 + 已下载/未下载数量 ----------

    private fun dup(name: String, md5: String = "") = MatchEntry(
        fileId = "id-$name-$md5", name = name, folderPath = "", category = FileCategory.OTHER,
        size = 1, busId = 102, uploader = "u", md5 = md5,
    )

    @Test
    fun duplicateStats_byNameIgnoresCaseAndWhitespace() {
        val list = listOf(
            dup("讲义.pdf"), dup(" 讲义.PDF "), dup("讲义.pdf"),
            dup("独一份.txt"),
            dup("  "), dup(""),
        )
        val s = ScanStats.duplicateStats(list, byMd5 = false)
        // 1 组重复（讲义，3 条）；独一份不算；空名字不参与
        assertEquals(DuplicateStats(groups = 1, files = 3), s)
        assertEquals(DuplicateStats(), ScanStats.duplicateStats(emptyList()))
        assertEquals(DuplicateStats(), ScanStats.duplicateStats(listOf(dup("a"), dup("b"))))
    }

    @Test
    fun duplicateStats_byMd5SkipsEmptyMd5() {
        val list = listOf(
            dup("a.pdf", "AAA"), dup("b.pdf", "aaa"), dup("c.pdf", " AAA "),
            dup("d.pdf", "BBB"), dup("e.pdf", "CCC"),
            dup("f.pdf", ""), dup("g.pdf", "   "),
        )
        val s = ScanStats.duplicateStats(list, byMd5 = true)
        assertEquals(DuplicateStats(groups = 1, files = 3), s)
        // 空 MD5 两条不算一组重复
        val onlyEmpty = listOf(dup("a.pdf", ""), dup("b.pdf", "  "))
        assertEquals(DuplicateStats(), ScanStats.duplicateStats(onlyEmpty, byMd5 = true))
    }

    @Test
    fun doneCounts_countsDoneAndUndone() {
        val list = listOf(up("a.pdf", "x"), up("b.pdf", "x"), up("c.pdf", "x"))
        val done = setOf("id-a.pdf", "id-c.pdf")
        assertEquals(DoneCounts(done = 2, undone = 1), ScanStats.doneCounts(list) { it.fileId in done })
        assertEquals(DoneCounts(0, 3), ScanStats.doneCounts(list) { false })
        assertEquals(DoneCounts(3, 0), ScanStats.doneCounts(list) { true })
        assertEquals(DoneCounts(0, 0), ScanStats.doneCounts(emptyList()) { true })
    }

    // ---------- v1.4.9：最大文件 Top ----------

    @Test
    fun v149_topLargest_sortsBySizeDescThenNameAsc_andLimits() {
        fun big(name: String, size: Long) = MatchEntry(
            fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
            size = size, busId = 102,
        )
        val list = listOf(
            big("b.mp4", 500),
            big("a.mp4", 500),
            big("huge.zip", 900),
            big("tiny.txt", 1),
            big("mid.pdf", 200),
        )
        val top3 = ScanStats.topLargest(list, 5).take(3)
        assertEquals(listOf("huge.zip", "a.mp4", "b.mp4"), top3.map { it.name })
        assertEquals(listOf("huge.zip", "a.mp4", "b.mp4"), ScanStats.topLargest(list, 3).map { it.name })
        assertTrue(ScanStats.topLargest(emptyList(), 5).isEmpty())
        assertTrue(ScanStats.topLargest(list, 0).isEmpty())
        // 不改原列表
        assertEquals(listOf("b.mp4", "a.mp4", "huge.zip", "tiny.txt", "mid.pdf"), list.map { it.name })
    }

    // ---------- v1.5.0：文件夹 Top ----------

    @Test
    fun v150_topFolders_groupsByGroupAndFolder_sortsAndLimits() {
        fun f(name: String, code: Long, gname: String, folder: String) = MatchEntry(
            fileId = "id-$code-$folder-$name", name = name, folderPath = folder, category = FileCategory.OTHER,
            size = 1, busId = 102, groupCode = code, groupName = gname,
        )
        val list = listOf(
            f("a.pdf", 100, "学习群", "资料"),
            f("b.pdf", 100, "学习群", "资料"),
            f("c.pdf", 100, "学习群", ""),
            f("d.pdf", 200, "别的群", "资料"),
            f("e.pdf", 200, "别的群", "资料"),
        )
        val top = ScanStats.topFolders(list, 5)
        assertEquals(
            listOf(
                ScanStats.FolderCount(100, "学习群", "资料", 2),
                ScanStats.FolderCount(200, "别的群", "资料", 2),
                ScanStats.FolderCount(100, "学习群", "/", 1),
            ),
            top,
        )
        // limit 截断按排序后的前 N 个；根目录空白归一成 "/"
        assertEquals(
            listOf(ScanStats.FolderCount(100, "学习群", "资料", 2)),
            ScanStats.topFolders(list, 1),
        )
        assertTrue(ScanStats.topFolders(emptyList(), 5).isEmpty())
        assertTrue(ScanStats.topFolders(list, 0).isEmpty())
        assertTrue(ScanStats.topFolders(list, -1).isEmpty())
        // 空群名 / 全空格的群名显示为空串
        val blankName = ScanStats.topFolders(listOf(f("x", 300, "  ", "资料")), 5)
        assertEquals("", blankName[0].groupName)
    }

// ---------- v1.6.0：下载次数 Top ----------

    @Test
    fun v160_topDownloads_skipsZero_sortsByTimesThenNameAndLimits() {
        fun dl(name: String, times: Int, code: Long, gname: String) = MatchEntry(
            fileId = "id-$code-$name", name = name, folderPath = "", category = FileCategory.OTHER,
            size = 1, busId = 102, downloadTimes = times, groupCode = code, groupName = gname,
        )
        val list = listOf(
            dl("zero.pdf", 0, 9, "零下载"),
            dl("a.pdf", 50, 200, " 二群 "),
            dl("b.pdf", 100, 100, "一群"),
            dl("c.pdf", 50, 100, "一群"),
            dl("d.pdf", 50, 50, "三群"),
            dl("c.pdf", 50, 100, "一群"),
        )
        val top = ScanStats.topDownloads(list, 5)
        // 100 次排第一；50 次按文件名升序 a < c < d；同名同次数的两条重复命中都保留、群号升序稳定
        assertEquals(listOf("b.pdf", "a.pdf", "c.pdf", "c.pdf", "d.pdf"), top.map { it.name })
        assertEquals(100, top[0].downloadTimes)
        assertEquals("二群", top[1].groupName)
        assertEquals(200L, top[1].groupCode)
        // limit 截断
        assertEquals(listOf("b.pdf", "a.pdf"), ScanStats.topDownloads(list, 2).map { it.name })
        assertTrue(ScanStats.topDownloads(emptyList(), 5).isEmpty())
        assertTrue(ScanStats.topDownloads(list, 0).isEmpty())
        assertTrue(ScanStats.topDownloads(list, -1).isEmpty())
        // 没有任何下载次数 > 0 时返回空
        assertTrue(ScanStats.topDownloads(listOf(dl("z.pdf", 0, 1, "群")), 5).isEmpty())
        // 不改原列表
        assertEquals(listOf("zero.pdf", "a.pdf", "b.pdf", "c.pdf", "d.pdf", "c.pdf"), list.map { it.name })
    }


    // ---------- v1.7.0：预览只看已下载 ----------

    @Test
    fun v170_onlyDownloaded_keepsDoneAndOriginalOrder() {
        fun m(name: String) = MatchEntry(
            fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
            size = 1, busId = 102,
        )
        val list = listOf(m("a.pdf"), m("b.pdf"), m("c.pdf"))
        val done = setOf("id-c.pdf", "id-a.pdf")
        assertEquals(listOf("a.pdf", "c.pdf"), ScanStats.onlyDownloaded(list) { it.fileId in done }.map { it.name })
        // 全部未下载 / 全部已下载 / 空列表
        assertTrue(ScanStats.onlyDownloaded(list) { false }.isEmpty())
        assertEquals(list, ScanStats.onlyDownloaded(list) { true })
        assertTrue(ScanStats.onlyDownloaded(emptyList()) { true }.isEmpty())
        // 和 onlyUndone 互补，合起来就是原列表
        val undone = ScanStats.onlyUndone(list) { it.fileId in done }
        assertEquals(listOf("a.pdf", "c.pdf", "b.pdf"), (ScanStats.onlyDownloaded(list) { it.fileId in done } + undone).map { it.name })
        // 不改原列表
        assertEquals(listOf("a.pdf", "b.pdf", "c.pdf"), list.map { it.name })
    }
}
