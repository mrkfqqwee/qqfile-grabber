package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JobPlanningTest {

    private fun m(id: String, size: Long, t: Long = 100, md5: String = "", name: String = "$id.pdf", downloads: Int = 0) = MatchEntry(
        fileId = id,
        name = name,
        folderPath = "",
        category = FileClassifier.categoryOf(name),
        size = size,
        busId = 102,
        uploader = "u",
        uploadTimeSec = t,
        md5 = md5,
        downloadTimes = downloads,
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

    @Test
    fun applyBudget_alreadyDownloadedFilesDoNotConsumeBudget() {
        val tasks = listOf(task(m("a", 80)), task(m("b", 30)), task(m("c", 10)), task(m("d", 60)))
        // a 已下载过（会被跳过）→ 不占预算：预算 90 时 b(30)+c(10)=40 都能带上，d(60) 会到 100 > 90 跳过
        val budget90 = JobPlanner.applyBudget(tasks, 90) { it.match.fileId == "a" }
        assertEquals(listOf("a", "b", "c"), budget90.map { it.match.fileId })
        // 预算 35：a 不占预算保留；b(30) 放得下；c(10) 会到 40 > 35 跳过；d 跳过
        assertEquals(listOf("a", "b"), JobPlanner.applyBudget(tasks, 35) { it.match.fileId == "a" }.map { it.match.fileId })
        // 不限预算：原样返回（含已下载的）
        assertEquals(4, JobPlanner.applyBudget(tasks, 0) { it.match.fileId == "a" }.size)
        // 没有已下载文件时行为与旧版一致
        assertEquals(listOf("a", "c"), JobPlanner.applyBudget(tasks, 100).map { it.match.fileId })
    }

    // ---------- 重试失败项（v1.1.0） ----------

    @Test
    fun retryPending_keepsOnlyNotDoneTasks_inOriginalOrder() {
        val tasks = listOf(task(m("a", 80)), task(m("b", 30)), task(m("c", 10)), task(m("d", 60)))
        // a、c 已在本地（上次成功）→ 只重试 b、d，且保持原顺序
        val pending = JobPlanner.retryPending(tasks) { it.match.fileId == "a" || it.match.fileId == "c" }
        assertEquals(listOf("b", "d"), pending.map { it.match.fileId })
        // 全都完成 → 没有要重试的
        assertTrue(JobPlanner.retryPending(tasks) { true }.isEmpty())
        // 全都没完成 → 原样全部返回
        assertEquals(4, JobPlanner.retryPending(tasks) { false }.size)
        assertTrue(JobPlanner.retryPending(emptyList()) { false }.isEmpty())
    }

    // ---------- 真正要写盘的字节数（v1.2.1 空间检查修复） ----------

    @Test
    fun downloadBytes_excludesAlreadyDownloadedTasks() {
        val tasks = listOf(task(m("a", 80)), task(m("b", 30)), task(m("c", 10)), task(m("d", 60)))
        // 不限 isAlready：全部加起来
        assertEquals(180L, JobPlanner.downloadBytes(tasks))
        // a、d 本地已有、队列会直接跳过 → 只算 b、c 的 40 字节（之前会把 180 全算成需要的空间）
        assertEquals(40L, JobPlanner.downloadBytes(tasks) { it.match.fileId == "a" || it.match.fileId == "d" })
        // 全都在本地 → 不需要新空间（空间检查直接放行）
        assertEquals(0L, JobPlanner.downloadBytes(tasks) { true })
        // 强制重新下载（isAlready 恒 false）→ 全算
        assertEquals(180L, JobPlanner.downloadBytes(tasks) { false })
        // 空列表 / 负大小按 0 处理
        assertEquals(0L, JobPlanner.downloadBytes(emptyList()) { false })
        assertEquals(0L, JobPlanner.downloadBytes(listOf(task(m("neg", -5)))) { false })
    }

    // ---------- v1.3.0：按类型 / 按上传者排序 ----------

    @Test
    fun sort_byType_ordersByCategoryThenName() {
        val list = listOf(
            m("v", 10, name = "b.mp4"),
            m("d1", 10, name = "z.pdf"),
            m("a", 10, name = "a.apk"),
            m("d2", 10, name = "a.docx"),
            m("x", 10, name = "noext"),
        )
        // FileCategory 枚举顺序：DOC、IMAGE、VIDEO、AUDIO、ARCHIVE、APK、OTHER
        assertEquals(listOf("d2", "d1", "v", "a", "x"), JobPlanner.sort(list, SortMode.TYPE.key).map { it.fileId })
        assertEquals(SortMode.TYPE, SortMode.fromKey("type"))
        assertEquals("按类型", SortMode.labelOf("type"))
        assertTrue(SortMode.KEYS.contains("type"))
    }

    @Test
    fun sort_byUploader_ignoresCaseBlankLastThenByName() {
        fun mu(id: String, uploader: String, name: String) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileCategory.DOC,
            size = 1, busId = 102, uploader = uploader,
        )
        val list = listOf(
            mu("z1", "Zen", "b.pdf"),
            mu("a2", "alice", "z.pdf"),
            mu("blank", "  ", "a.pdf"),
            mu("a1", "Alice", "a.pdf"),
            mu("b", "bob", "m.pdf"),
        )
        // alice 组内按文件名（a1 在 a2 前）→ bob → Zen → 没上传者的排最后
        assertEquals(
            listOf("a1", "a2", "b", "z1", "blank"),
            JobPlanner.sort(list, SortMode.UPLOADER.key).map { it.fileId },
        )
        assertEquals(SortMode.UPLOADER, SortMode.fromKey("uploader"))
        assertEquals("按上传者", SortMode.labelOf("uploader"))
    }

    // ---------- v1.3.2：按扩展名 / 按文件夹排序 ----------

    @Test
    fun sort_byExt_ordersByLowercaseExtensionNoExtLastThenName() {
        val list = listOf(
            m("p1", 10, name = "b.pdf"),
            m("n1", 10, name = "aaa"),
            m("z1", 10, name = "z.zip"),
            m("p2", 10, name = "a.PDF"),
            m("a1", 10, name = "x.apk"),
            m("n2", 10, name = "zzz"),
        )
        assertEquals(
            listOf("a1", "p2", "p1", "z1", "n1", "n2"),
            JobPlanner.sort(list, SortMode.EXT.key).map { it.fileId },
        )
        assertEquals(SortMode.EXT, SortMode.fromKey("ext"))
        assertEquals("按扩展名", SortMode.labelOf("ext"))
        assertTrue(SortMode.KEYS.contains("ext"))
    }

    @Test
    fun sort_byPath_ordersByFolderIgnoreCaseRootFirstThenName() {
        fun mp(id: String, folder: String, name: String) = MatchEntry(
            fileId = id, name = name, folderPath = folder, category = FileClassifier.categoryOf(name),
            size = 1, busId = 102, uploader = "u",
        )
        val list = listOf(
            mp("b2", "/B", "z.pdf"),
            mp("root2", "", "b.pdf"),
            mp("a2", "/a", "z.pdf"),
            mp("b1", "/B", "a.pdf"),
            mp("a1", "/a", "a.pdf"),
            mp("root1", "", "a.pdf"),
        )
        assertEquals(
            listOf("root1", "root2", "a1", "a2", "b1", "b2"),
            JobPlanner.sort(list, SortMode.PATH.key).map { it.fileId },
        )
        assertEquals(SortMode.PATH, SortMode.fromKey("path"))
        assertEquals("按文件夹", SortMode.labelOf("path"))
        assertTrue(SortMode.KEYS.contains("path"))
    }

    // ---------- v1.3.3：重试失败项 + 强制重新下载 ----------

    @Test
    fun retryPending_withFailedIds_keepsFailedOldFiles_andOnlyThose() {
        val a = task(m("a", 10))
        val b = task(m("b", 10))
        val c = task(m("c", 10))
        // 三个旧文件都还在盘上（exists 全 true）：只强制重试上次失败快照里的 b
        val pending = JobPlanner.retryPending(listOf(a, b, c), setOf("b")) { true }
        assertEquals(listOf("b"), pending.map { it.match.fileId })
    }

    @Test
    fun retryPending_withoutFailedIds_keepsOldBehavior() {
        val a = task(m("a", 10))
        val b = task(m("b", 10))
        val c = task(m("c", 10))
        // a 本地已有（完成/跳过），b、c 本地没有（失败/取消）→ 只补 b、c
        val pending = JobPlanner.retryPending(listOf(a, b, c)) { it.match.fileId == "a" }
        assertEquals(listOf("b", "c"), pending.map { it.match.fileId })
        // 失败集合里的 + 本地没有的都保留，顺序不变
        val both = JobPlanner.retryPending(listOf(a, b, c), setOf("a")) { it.match.fileId != "b" }
        assertEquals(listOf("a", "b"), both.map { it.match.fileId })
    }

    // ---------- v1.3.4：文件名 / 按群聊排序 + 去重保留策略 ----------

    @Test
    fun sort_byNameAscDesc_ignoresCase() {
        val list = listOf(
            m("b", 10, name = "beta.pdf"),
            m("A", 10, name = "Alpha.pdf"),
            m("a2", 10, name = "alpha2.pdf"),
            m("z", 10, name = "Zeta.pdf"),
        )
        assertEquals(listOf("A", "a2", "b", "z"), JobPlanner.sort(list, SortMode.NAME_ASC.key).map { it.fileId })
        assertEquals(listOf("z", "b", "a2", "A"), JobPlanner.sort(list, SortMode.NAME_DESC.key).map { it.fileId })
        assertEquals(SortMode.NAME_ASC, SortMode.fromKey("name_asc"))
        assertEquals(SortMode.NAME_DESC, SortMode.fromKey("name_desc"))
        assertEquals("文件名升序", SortMode.labelOf("name_asc"))
        assertEquals("文件名降序", SortMode.labelOf("name_desc"))
    }

    @Test
    fun sort_byGroup_groupNameThenCodeThenFileName_blankGroupLast() {
        fun mg(id: String, groupName: String, code: Long, name: String) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = 1, busId = 102, uploader = "u", groupCode = code, groupName = groupName,
        )
        val list = listOf(
            mg("no1", "", 100L, "a.pdf"),
            mg("b2", "Beta", 2L, "z.pdf"),
            mg("a2", "alpha", 9L, "b.pdf"),
            mg("b1", "Beta", 2L, "a.pdf"),
            mg("a1", "alpha", 9L, "a.pdf"),
            mg("no2", "  ", 1L, "a.pdf"),
        )
        assertEquals(
            listOf("a1", "a2", "b1", "b2", "no2", "no1"),
            JobPlanner.sort(list, SortMode.GROUP.key).map { it.fileId },
        )
        assertEquals(SortMode.GROUP, SortMode.fromKey("group"))
        assertEquals("按群聊", SortMode.labelOf("group"))
        // v1.3.5：key 前后带空格也能认
        assertEquals(SortMode.NAME_ASC, SortMode.fromKey(" name_asc "))
        assertTrue(SortMode.KEYS.containsGroup())
    }

    private fun List<String>.containsGroup(): Boolean = contains("group")

    @Test
    fun dedupe_keepStrategies_pickWinnerButKeepFirstPosition() {
        fun dup(id: String, size: Long, time: Long) = MatchEntry(
            fileId = id, name = "$id.pdf", folderPath = "", category = FileCategory.DOC,
            size = size, busId = 102, uploader = "u", uploadTimeSec = time, md5 = "SAME",
        )
        val list = listOf(
            dup("small", 10, time = 300),
            m("other", 99, name = "other.pdf"),
            dup("big", 100, time = 100),
            dup("new", 50, time = 500),
            dup("tieBig", 100, time = 50),
        )
        assertEquals(listOf("small", "other"), JobPlanner.dedupe(list).map { it.fileId })
        assertEquals(listOf("small", "other"), JobPlanner.dedupe(list, DedupeKeep.FIRST.key).map { it.fileId })
        assertEquals(listOf("big", "other"), JobPlanner.dedupe(list, DedupeKeep.LARGEST.key).map { it.fileId })
        assertEquals(listOf("small", "other"), JobPlanner.dedupe(list, DedupeKeep.SMALLEST.key).map { it.fileId })
        assertEquals(listOf("new", "other"), JobPlanner.dedupe(list, DedupeKeep.NEWEST.key).map { it.fileId })
        // 不认识的策略退回 first
        assertEquals(listOf("small", "other"), JobPlanner.dedupe(list, "bogus").map { it.fileId })
        assertEquals(DedupeKeep.LARGEST, DedupeKeep.fromKey("largest"))
        assertEquals(DedupeKeep.FIRST, DedupeKeep.fromKey(null))
        // v1.3.5：key 前后带空格也能认
        assertEquals(DedupeKeep.NEWEST, DedupeKeep.fromKey(" newest "))
        assertEquals("留最大的", DedupeKeep.labelOf("largest"))
        assertEquals("留最新的", DedupeKeep.labelOf("newest"))
        assertTrue(DedupeKeep.KEYS.contains("smallest"))
    }

    // ---------- v1.4.0 新增 ----------

    @Test
    fun sort_byDownloadTimesDesc_andTimeAscWithUnknownLast() {
        val list = listOf(
            m("a", 1, t = 0, downloads = 5, name = "b.pdf"),
            m("b", 1, t = 200, downloads = 9, name = "z.pdf"),
            m("c", 1, t = 100, downloads = 5, name = "a.pdf"),
            m("d", 1, t = 50, downloads = 1, name = "c.pdf"),
        )
        // 按下载次数降序，并列按文件名
        assertEquals(listOf("b", "c", "a", "d"), JobPlanner.sort(list, SortMode.DOWNLOAD_DESC.key).map { it.fileId })
        // 旧到新：时间升序，时间缺失（0）排最后，不排最前
        assertEquals(listOf("d", "c", "b", "a"), JobPlanner.sort(list, SortMode.TIME_ASC.key).map { it.fileId })
        assertEquals(SortMode.DOWNLOAD_DESC, SortMode.fromKey("downloads_desc"))
        assertEquals(SortMode.TIME_ASC, SortMode.fromKey("time_asc"))
        assertEquals("按下载次数", SortMode.labelOf("downloads_desc"))
        assertEquals("旧到新", SortMode.labelOf("time_asc"))
        assertEquals(33, SortMode.KEYS.size)
        // v1.3.5：key 前后带空格也能认
        assertEquals(SortMode.TIME_ASC, SortMode.fromKey(" time_asc "))
    }

    @Test
    fun applyGroupBudget_limitsEachGroupIndependently() {
        fun gm(id: String, group: Long, size: Long) = MatchEntry(
            fileId = id, name = "$id.pdf", folderPath = "", category = FileCategory.DOC,
            size = size, busId = 102, uploader = "u", groupCode = group, groupName = "群$group",
        )
        val tasks = listOf(
            task(gm("a", 1, 60)),
            task(gm("b", 1, 50)),   // 群1 60+50=110 > 100 → 跳过
            task(gm("c", 2, 80)),
            task(gm("d", 1, 30)),   // 群1 60+30=90 ≤ 100 → 留
            task(gm("e", 2, 30)),   // 群2 80+30=110 > 100 → 跳过
        )
        assertEquals(listOf("a", "c", "d"), JobPlanner.applyGroupBudget(tasks, 100) { false }.map { it.match.fileId })
        // 已存在的任务原样保留且不占预算：b 已存在 → 保留；c 80 后 e 30 仍超（b 属群1 不影响群2）
        assertEquals(
            listOf("a", "b", "c", "d"),
            JobPlanner.applyGroupBudget(tasks, 100) { it.match.fileId == "b" }.map { it.match.fileId },
        )
        // 0 / 负数 = 不限
        assertEquals(tasks, JobPlanner.applyGroupBudget(tasks, 0))
        assertEquals(tasks, JobPlanner.applyGroupBudget(tasks, -1))
    }

    // ---------- v1.4.2 新增 ----------

    @Test
    fun sort_nameNatural_comparesDigitRunsByValue() {
        val list = listOf(
            m("a", 1, name = "img10.png"),
            m("b", 1, name = "img2.PNG"),
            m("c", 1, name = "img1.png"),
            m("d", 1, name = "IMG3.png"),
            m("e", 1, name = "img2补充.png"),
        )
        // 数字按数值比较：1 < 2 < 3 < 10；2.png 排在 2补充.png 前（'.' < '补'）；忽略大小写
        assertEquals(
            listOf("c", "b", "e", "d", "a"),
            JobPlanner.sort(list, SortMode.NAME_NATURAL.key).map { it.fileId },
        )
        assertEquals(SortMode.NAME_NATURAL, SortMode.fromKey("name_natural"))
        assertEquals("自然排序", SortMode.labelOf("name_natural"))
        assertTrue(SortMode.KEYS.contains("name_natural"))
        // key 前后带空格也能认
        assertEquals(SortMode.NAME_NATURAL, SortMode.fromKey(" name_natural "))
    }

    @Test
    fun sort_nameLengthAscAndDesc_usesCodePointsThenName() {
        val list = listOf(
            m("long", 1, name = "verylongname.pdf"),
            m("short", 1, name = "a"),
            m("midB", 1, name = "b.pdf"),
            m("midA", 1, name = "a.pdf"),
            m("emoji", 1, name = "😀.txt"),
        )
        // 名字短到长：a(1) < a.pdf/b.pdf/😀.txt(5，按名字升序) < verylongname.pdf(16)
        assertEquals(
            listOf("short", "midA", "midB", "emoji", "long"),
            JobPlanner.sort(list, SortMode.NAME_LEN_ASC.key).map { it.fileId },
        )
        // 名字长到短：同长度仍按名字升序，不是倒序
        assertEquals(
            listOf("long", "midA", "midB", "emoji", "short"),
            JobPlanner.sort(list, SortMode.NAME_LEN_DESC.key).map { it.fileId },
        )
        assertEquals(SortMode.NAME_LEN_ASC, SortMode.fromKey("name_len_asc"))
        assertEquals(SortMode.NAME_LEN_DESC, SortMode.fromKey(" name_len_desc "))
        assertEquals("名字短到长", SortMode.labelOf("name_len_asc"))
        assertEquals("名字长到短", SortMode.labelOf("name_len_desc"))
        assertTrue(SortMode.KEYS.contains("name_len_asc"))
        assertTrue(SortMode.KEYS.contains("name_len_desc"))
        // 首尾空格不算长度
        assertEquals(5, JobPlanner.nameLen(m("x", 1, name = "  a.pdf  ")))
        // v1.4.7：同长度按文件名升序时忽略大小写，a.pdf 排在 B.pdf 前面（两种长度排序一致）
        val caseList = listOf(m("upperB", 1, name = "B.pdf"), m("lowerA", 1, name = "a.pdf"))
        assertEquals(listOf("lowerA", "upperB"), JobPlanner.sort(caseList, SortMode.NAME_LEN_ASC.key).map { it.fileId })
        assertEquals(listOf("lowerA", "upperB"), JobPlanner.sort(caseList, SortMode.NAME_LEN_DESC.key).map { it.fileId })
        // 空列表不炸
        assertTrue(JobPlanner.sort(emptyList(), SortMode.NAME_LEN_ASC.key).isEmpty())
    }

    @Test
    fun dedupeByName_collapsesSameNameIgnoringSizeAndMd5() {
        val list = listOf(
            m("old", 100, t = 100, md5 = "AAA", name = "讲义.pdf"),
            m("other", 50, t = 100, md5 = "BBB", name = "其他.pdf"),
            m("new", 200, t = 300, md5 = "AAA", name = "讲义.pdf"),
            m("diff", 300, t = 200, md5 = "CCC", name = "讲义.PDF"),
        )
        // 默认（按 MD5 / 同名同大小）：old 和 new 同 MD5 归组，diff 名字大小写不同但 MD5 不同、大小不同 → 另算一条
        assertEquals(listOf("old", "other", "diff"), JobPlanner.dedupe(list).map { it.fileId })
        // 同名去重：讲义.pdf / 讲义.PDF 归一组（不看大小写、大小、MD5）；默认保留第一个
        assertEquals(listOf("old", "other"), JobPlanner.dedupe(list, DedupeKeep.FIRST.key, byNameOnly = true).map { it.fileId })
        // 保留最新的：new（上传时间 300）胜出，位置仍在该组第一次出现处
        assertEquals(listOf("new", "other"), JobPlanner.dedupe(list, DedupeKeep.NEWEST.key, byNameOnly = true).map { it.fileId })
        // 保留最大的：diff（300 字节）胜出
        assertEquals(listOf("diff", "other"), JobPlanner.dedupe(list, DedupeKeep.LARGEST.key, byNameOnly = true).map { it.fileId })
    }

    // ---------- v1.4.4 新增 ----------

    @Test
    fun keepDuplicates_byNameKeepsGroupsWithTwoOrMore() {
        val list = listOf(
            m("a", 10, name = "讲义.pdf"),
            m("b", 20, name = "其他.pdf"),
            m("c", 30, name = "讲义.PDF"),   // 同名（忽略大小写）
            m("d", 40, name = " 讲义.pdf "), // 去首尾空白后同名
            m("e", 50, name = "独一无二.pdf"),
            m("f", 60, name = "讲义.pdf "),  // 同上，同名组共 4 条
        )
        assertEquals(listOf("a", "c", "d", "f"), JobPlanner.keepDuplicates(list).map { it.fileId })
        // 空列表 / 没有重复 → 空
        assertTrue(JobPlanner.keepDuplicates(emptyList()).isEmpty())
        assertEquals(emptyList<String>(), JobPlanner.keepDuplicates(listOf(m("x", 1, name = "x.pdf"))).map { it.fileId })
        // 空文件名不参与重复（不会把一堆空名字当成重复）
        val blankNames = listOf(m("p", 1, name = " "), m("q", 1, name = ""), m("r", 1, name = "a.pdf"))
        assertTrue(JobPlanner.keepDuplicates(blankNames).isEmpty())
    }

    @Test
    fun keepDuplicates_byMd5IgnoresBlankMd5_andPreservesOrder() {
        val list = listOf(
            m("a", 10, md5 = "AAA", name = "x.pdf"),
            m("b", 20, md5 = "", name = "y.pdf"),
            m("c", 30, md5 = "aaa", name = "z.pdf"), // 同 MD5（忽略大小写）但文件名不同
            m("d", 40, md5 = " ", name = "w.pdf"),   // 空白 MD5 不参与
            m("e", 50, md5 = "BBB", name = "v.pdf"),
            m("f", 60, md5 = "AAA", name = "u.pdf"),
        )
        assertEquals(listOf("a", "c", "f"), JobPlanner.keepDuplicates(list, byMd5 = true).map { it.fileId })
        // 没有 MD5 的文件即使同名也不算重复
        val noMd5 = listOf(m("p", 1, name = "同名.pdf"), m("q", 2, name = "同名.pdf"))
        assertTrue(JobPlanner.keepDuplicates(noMd5, byMd5 = true).isEmpty())
    }

    @Test
    fun limitResults_appliesGlobalAndPerGroupCapsInOriginalOrder() {
        val list = listOf(
            m("a", 10).copy(groupCode = 1L),
            m("b", 10).copy(groupCode = 2L),
            m("c", 10).copy(groupCode = 1L),
            m("d", 10).copy(groupCode = 2L),
            m("e", 10).copy(groupCode = 3L),
            m("f", 10).copy(groupCode = 1L),
        )
        // 两个上限都 0：原样返回（不裁剪）
        assertEquals(listOf("a", "b", "c", "d", "e", "f"), JobPlanner.limitResults(list, 0, 0).map { it.fileId })
        // 只限全局：取前 N 个
        assertEquals(listOf("a", "b", "c"), JobPlanner.limitResults(list, 3, 0).map { it.fileId })
        // 只限每群：每个群最多 2 个（群 1 有 a/c/f → 留 a/c；群 2 有 b/d → 都留；群 3 有 e → 留 e）
        assertEquals(listOf("a", "b", "c", "d", "e"), JobPlanner.limitResults(list, 0, 2).map { it.fileId })
        // 两个同时生效：每群最多 1 个，全局最多 3 个 → 群 1 取 a、群 2 取 b、群 3 取 e，后面的 c/d/f 超每群上限跳过
        assertEquals(listOf("a", "b", "e"), JobPlanner.limitResults(list, 3, 1).map { it.fileId })
        // 全局上限比群数还小：先到先得
        assertEquals(listOf("a", "b"), JobPlanner.limitResults(list, 2, 1).map { it.fileId })
        // 空列表
        assertTrue(JobPlanner.limitResults(emptyList(), 5, 2).isEmpty())
    }

    // ---------- v1.4.8 新增 ----------

    @Test
    fun v148_sortDownloadsAsc_andNameNaturalDesc() {
        val list = listOf(
            m("b", 1, name = "第2课.pdf", downloads = 3),
            m("a", 1, name = "第10课.pdf", downloads = 1),
            m("c", 1, name = "第1课.pdf", downloads = 1),
            m("d", 1, name = "B.pdf", downloads = 0),
        )
        // 冷门优先：下载次数少的在前，并列按文件名升序（第10课 < 第1课，因为 '0' < '课'）
        assertEquals(
            listOf("d", "a", "c", "b"),
            JobPlanner.sort(list, SortMode.DOWNLOAD_ASC.key).map { it.fileId },
        )
        // 自然倒序：第10课 > 第2课 > 第1课 > B（自然序里数字按数值比较）
        assertEquals(
            listOf("a", "b", "c", "d"),
            JobPlanner.sort(list, SortMode.NAME_NATURAL_DESC.key).map { it.fileId },
        )
        // 自然序相同的仅大小写不同的名字，倒序并列按原名降序（小写排前）
        val caseList = listOf(m("upperA", 1, name = "A.pdf"), m("lowerA", 1, name = "a.pdf"))
        assertEquals(
            listOf("lowerA", "upperA"),
            JobPlanner.sort(caseList, SortMode.NAME_NATURAL_DESC.key).map { it.fileId },
        )
        assertEquals(SortMode.DOWNLOAD_ASC, SortMode.fromKey("downloads_asc"))
        assertEquals(SortMode.DOWNLOAD_ASC, SortMode.fromKey(" downloads_asc "))
        assertEquals(SortMode.NAME_NATURAL_DESC, SortMode.fromKey("name_natural_desc"))
        assertEquals("冷门优先", SortMode.labelOf("downloads_asc"))
        assertEquals("自然倒序", SortMode.labelOf("name_natural_desc"))
        assertTrue(SortMode.KEYS.contains("downloads_asc"))
        assertTrue(SortMode.KEYS.contains("name_natural_desc"))
        assertEquals(33, SortMode.KEYS.size)
    }

    // ---------- v1.4.9 bug 修复 ----------

    @Test
    fun v149_dedupeWithoutMd5_trimsName_andCollapsesWhitespaceVariants() {
        val list = listOf(
            m("a", 100, name = " Report.pdf"),
            m("b", 100, name = "report.pdf "),
            m("c", 100, name = " report.PDF "),
            m("d", 200, name = "report.pdf"),
        )
        // 无 MD5 按「文件名（trim+忽略大小写）+ 大小」去重：a/b/c 只差首尾空格/大小写，同大小 → 只留 a；d 大小不同另算
        assertEquals(listOf("a", "d"), JobPlanner.dedupe(list).map { it.fileId })
        // 同名去重本来就会 trim：全部同名 → 只留 a
        assertEquals(listOf("a"), JobPlanner.dedupe(list, DedupeKeep.FIRST.key, byNameOnly = true).map { it.fileId })
    }

    // ---------- v1.7.2 修复：自动重试只挑本轮失败任务 ----------

    @Test
    fun v172_retryFailedInRound_onlyFailedTasks_inOriginalOrder() {
        val tasks = listOf(task(m("a", 10)), task(m("b", 10)), task(m("c", 10)))
        // 本轮 a 成功，b/c 失败：只补 b、c，且保持原任务顺序（不能把成功的 a 再下一遍）
        val failures = listOf(
            DownloadFailure("c", "c.pdf", "HTTP 500"),
            DownloadFailure("b", "b.pdf", "超时"),
        )
        assertEquals(listOf("b", "c"), JobPlanner.retryFailedInRound(tasks, failures).map { it.match.fileId })
        // 没有失败项 → 不需要重试（即使强制重新下载时 sink.exists 恒 false）
        assertTrue(JobPlanner.retryFailedInRound(tasks, emptyList()).isEmpty())
        // 失败 fileId 不在任务列表里也不会误加任务
        assertEquals(
            listOf("a"),
            JobPlanner.retryFailedInRound(
                tasks,
                listOf(DownloadFailure("bogus", "x", "e"), DownloadFailure("a", "a.pdf", "e")),
            ).map { it.match.fileId },
        )
    }

    // ---------- v1.7.14：按群聊→旧到新 ----------

    @Test
    fun v1714_sortGroupTimeAsc_groupsThenOldToNew() {
        fun g(id: String, groupName: String, groupCode: Long, t: Long, name: String = "$id.pdf", size: Long = 100) =
            MatchEntry(
                fileId = id,
                name = name,
                folderPath = "",
                category = FileClassifier.categoryOf(name),
                size = size,
                busId = 102,
                uploader = "u",
                uploadTimeSec = t,
                groupCode = groupCode,
                groupName = groupName,
            )
        val list = listOf(
            g("beta50", "Beta", 20L, 50L),
            g("empty", "", 5L, 10L),
            g("a11_200", "alpha", 11L, 200L),
            g("a10_unknown", "Alpha", 10L, 0L),
            g("a10_300", "Alpha", 10L, 300L),
            g("a10_100_b", "Alpha", 10L, 100L, name = "b.pdf"),
            g("a10_100_A", "Alpha", 10L, 100L, name = "A.pdf"),
            g("a10_100_A_small", "Alpha", 10L, 100L, name = "A.pdf", size = 50L),
        )
        // 群名忽略大小写升序（Alpha 与 alpha 同组名，再按群号 10 < 11；空群名最后）；
        // 群内上传时间升序（0 / 未知时间排最后）；同时间按文件名忽略大小写，再按大小
        assertEquals(
            listOf(
                "a10_100_A_small", "a10_100_A", "a10_100_b", "a10_300", "a10_unknown",
                "a11_200", "beta50", "empty",
            ),
            JobPlanner.sort(list, SortMode.GROUP_TIME_ASC.key).map { it.fileId },
        )
        assertEquals(SortMode.GROUP_TIME_ASC, SortMode.fromKey("group_time_asc"))
        assertEquals(SortMode.GROUP_TIME_ASC, SortMode.fromKey(" group_time_asc "))
        assertEquals("按群聊→旧到新", SortMode.labelOf("group_time_asc"))
        assertTrue(SortMode.KEYS.contains("group_time_asc"))
        // 不改原列表；空列表安全
        assertEquals("beta50", list.first().fileId)
        assertTrue(JobPlanner.sort(emptyList(), "group_time_asc").isEmpty())
    }

// ---------- v1.7.16：按群聊→新到旧 ----------

    @Test
    fun v1716_sortGroupTimeDesc_groupsThenNewToOld() {
        fun g(id: String, groupName: String, groupCode: Long, t: Long, name: String = "$id.pdf", size: Long = 100) =
            MatchEntry(
                fileId = id,
                name = name,
                folderPath = "",
                category = FileClassifier.categoryOf(name),
                size = size,
                busId = 102,
                uploader = "u",
                uploadTimeSec = t,
                groupCode = groupCode,
                groupName = groupName,
            )
        val list = listOf(
            g("beta50", "Beta", 20L, 50L),
            g("empty", "", 5L, 10L),
            g("a11_200", "alpha", 11L, 200L),
            g("a10_unknown", "Alpha", 10L, 0L),
            g("a10_300", "Alpha", 10L, 300L),
            g("a10_100_b", "Alpha", 10L, 100L, name = "b.pdf"),
            g("a10_100_A", "Alpha", 10L, 100L, name = "A.pdf"),
            g("a10_100_A_small", "Alpha", 10L, 100L, name = "A.pdf", size = 50L),
        )
        // 群排序和「旧到新」一致（群名忽略大小写升序、空群名最后、同群按群号）；
        // 群内上传时间降序（未知时间排最后）；同时间按文件名忽略大小写，再按大小
        assertEquals(
            listOf(
                "a10_300", "a10_100_A_small", "a10_100_A", "a10_100_b", "a10_unknown",
                "a11_200", "beta50", "empty",
            ),
            JobPlanner.sort(list, SortMode.GROUP_TIME_DESC.key).map { it.fileId },
        )
        assertEquals(SortMode.GROUP_TIME_DESC, SortMode.fromKey("group_time_desc"))
        assertEquals(SortMode.GROUP_TIME_DESC, SortMode.fromKey(" group_time_desc "))
        assertEquals("按群聊→新到旧", SortMode.labelOf("group_time_desc"))
        assertTrue(SortMode.KEYS.contains("group_time_desc"))
        // 不改原列表；空列表安全
        assertEquals("beta50", list.first().fileId)
        assertTrue(JobPlanner.sort(emptyList(), "group_time_desc").isEmpty())
    }

    // ---------- v1.7.18：按上传者→新到旧 ----------

    @Test
    fun v1718_sortUploaderTimeDesc_uploaderAscThenNewToOld() {
        fun mu(id: String, uploader: String, t: Long, name: String = "$id.pdf", size: Long = 100) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploader = uploader, uploadTimeSec = t,
        )
        val list = listOf(
            mu("bob_old", "Bob", 100),
            mu("alice_unknown", " Alice ", 0),
            mu("alice_300", "alice", 300),
            mu("alice_100_b", "alice", 100, name = "b.pdf"),
            mu("alice_100_A", "alice", 100, name = "A.pdf"),
            mu("alice_100_A_small", "alice", 100, name = "A.pdf", size = 50),
            mu("blank_new", "", 999),
        )
        assertEquals(
            listOf(
                "alice_300", "alice_100_A_small", "alice_100_A", "alice_100_b",
                "alice_unknown", "bob_old", "blank_new",
            ),
            JobPlanner.sort(list, SortMode.UPLOADER_TIME_DESC.key).map { it.fileId },
        )
        assertEquals(SortMode.UPLOADER_TIME_DESC, SortMode.fromKey("uploader_time_desc"))
        assertEquals(SortMode.UPLOADER_TIME_DESC, SortMode.fromKey(" uploader_time_desc "))
        assertEquals("按上传者→新到旧", SortMode.labelOf("uploader_time_desc"))
        assertTrue(SortMode.KEYS.contains("uploader_time_desc"))
        // 不改原列表；空列表安全
        assertEquals("bob_old", list.first().fileId)
        assertTrue(JobPlanner.sort(emptyList(), "uploader_time_desc").isEmpty())
    }

    // ---------- v1.7.19：按扩展名→新到旧 ----------

    @Test
    fun v1719_sortExtTimeDesc_extAscThenNewToOld() {
        fun me(id: String, name: String, t: Long, size: Long = 100) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploadTimeSec = t,
        )
        val list = listOf(
            me("zip_old", "pack.ZIP", 100),
            me("apk_new", "app.apk", 300),
            me("pdf_unknown", "note.pdf", 0),
            me("pdf_300", "b.pdf", 300),
            me("pdf_100_b", "b.pdf", 100),
            me("pdf_100_A", "A.pdf", 100),
            me("pdf_100_A_small", "A.pdf", 100, 50),
            me("none_new", "README", 999),
        )
        // 扩展名忽略大小写升序（apk < pdf < zip，无后缀排最后）；同扩展名内上传时间降序（未知时间最后）；
        // 同时间按文件名忽略大小写，同名的再按大小升序（A.pdf 50 在 A.pdf 100 前）
        assertEquals(
            listOf(
                "apk_new", "pdf_300", "pdf_100_A_small", "pdf_100_A", "pdf_100_b",
                "pdf_unknown", "zip_old", "none_new",
            ),
            JobPlanner.sort(list, SortMode.EXT_TIME_DESC.key).map { it.fileId },
        )
        assertEquals(SortMode.EXT_TIME_DESC, SortMode.fromKey("ext_time_desc"))
        assertEquals(SortMode.EXT_TIME_DESC, SortMode.fromKey(" ext_time_desc "))
        assertEquals("按扩展名→新到旧", SortMode.labelOf("ext_time_desc"))
        assertTrue(SortMode.KEYS.contains("ext_time_desc"))
        assertEquals(33, SortMode.KEYS.size)
        // 不改原列表；空列表安全
        assertEquals("zip_old", list.first().fileId)
        assertTrue(JobPlanner.sort(emptyList(), "ext_time_desc").isEmpty())
    }

    // ---------- v1.7.21：按扩展名→旧到新 ----------

    @Test
    fun v1721_sortExtTimeAsc_extAscThenOldToNew_unknownAndNoExtLast() {
        fun me(id: String, name: String, t: Long, size: Long = 100) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploadTimeSec = t,
        )
        val list = listOf(
            me("zip_old", "pack.ZIP", 100),
            me("apk_new", "app.apk", 300),
            me("pdf_unknown", "note.pdf", 0),
            me("pdf_300", "b.pdf", 300),
            me("pdf_100_b", "b.pdf", 100),
            me("pdf_100_A", "A.pdf", 100),
            me("pdf_100_A_small", "A.pdf", 100, 50),
            me("none_new", "README", 999),
        )
        // 扩展名忽略大小写升序（apk < pdf < zip，无后缀最后）；同扩展名内上传时间升序（旧到新，未知时间最后）；
        // 同时间按文件名忽略大小写，同名的再按大小升序
        assertEquals(
            listOf(
                "apk_new", "pdf_100_A_small", "pdf_100_A", "pdf_100_b", "pdf_300",
                "pdf_unknown", "zip_old", "none_new",
            ),
            JobPlanner.sort(list, SortMode.EXT_TIME_ASC.key).map { it.fileId },
        )
        assertEquals(SortMode.EXT_TIME_ASC, SortMode.fromKey("ext_time_asc"))
        assertEquals(SortMode.EXT_TIME_ASC, SortMode.fromKey(" ext_time_asc "))
        assertEquals("按扩展名→旧到新", SortMode.labelOf("ext_time_asc"))
        assertTrue(SortMode.KEYS.contains("ext_time_asc"))
        assertEquals(33, SortMode.KEYS.size)
        // 不改原列表；空列表安全
        assertEquals("zip_old", list.first().fileId)
        assertTrue(JobPlanner.sort(emptyList(), "ext_time_asc").isEmpty())
    }

    // ---------- v1.7.22：下载顺序扩展名排序跟随 NFKC ----------

    @Test
    fun v1722_extSortModes_followNfkc_fullwidthDotNotNoExt() {
        fun me(id: String, name: String, t: Long) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = 100, busId = 102, uploadTimeSec = t,
        )
        val list = listOf(
            me("full_old", "报告．ＰＤＦ", 100), // 关闭 NFKC 时被当成无后缀；开启后是 pdf
            me("ascii_new", "报告.pdf", 300),
            me("none", "README", 200),
        )
        // 关闭 NFKC：full_old 和 none 都是无后缀，按时间排
        assertEquals(
            listOf("ascii_new", "full_old", "none"),
            JobPlanner.sort(list, SortMode.EXT_TIME_ASC.key).map { it.fileId },
        )
        // 开启 NFKC：full_old 归 pdf，和 ascii_new 同组，旧到新；无后缀排最后
        assertEquals(
            listOf("full_old", "ascii_new", "none"),
            JobPlanner.sort(list, SortMode.EXT_TIME_ASC.key, nfkc = true).map { it.fileId },
        )
        // 按扩展名→新到旧：开启后同组内新到旧，无后缀最后
        assertEquals(
            listOf("ascii_new", "full_old", "none"),
            JobPlanner.sort(list, SortMode.EXT_TIME_DESC.key, nfkc = true).map { it.fileId },
        )
        // 单纯的按扩展名：开启后 full_old 不再和无后缀 README 排在一起
        val extSorted = JobPlanner.sort(list, SortMode.EXT.key, nfkc = true).map { it.fileId }
        assertEquals("none", extSorted.last())
        assertEquals(setOf("full_old", "ascii_new"), extSorted.take(2).toSet())
        // 默认参数保持旧行为，不传 nfkc 的调用不受影响
        assertEquals(
            listOf("ascii_new", "full_old", "none"),
            JobPlanner.sort(list, SortMode.EXT_TIME_ASC.key, false).map { it.fileId },
        )
    }

    @Test
    fun v1723_typeTimeDesc_groupsByCategoryThenNewestUnknownLast() {
        fun me(id: String, name: String, t: Long) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = 10, busId = 102, uploadTimeSec = t,
        )
        val list = listOf(
            me("doc_old", "a.pdf", 100),
            me("zip_new", "z.zip", 500),
            me("doc_unknown", "b.pdf", 0),
            me("img_new", "c.jpg", 400),
            me("doc_new", "c.pdf", 300),
            me("img_old", "d.jpg", 50),
            me("doc_tie_b", "B.pdf", 300),
            me("doc_tie_a", "a.PDF", 300),
        )
        // 类型顺序：文档 → 图片 → 压缩包；同类型内新到旧、未知时间最后；同时间按名字忽略大小写、再按大小
        val expected = listOf(
            "doc_tie_a", "doc_tie_b", "doc_new", "doc_old", "doc_unknown",
            "img_new", "img_old", "zip_new",
        )
        assertEquals(expected, JobPlanner.sort(list, SortMode.TYPE_TIME_DESC.key).map { it.fileId })
        assertEquals(expected, JobPlanner.sort(list, " type_time_desc ").map { it.fileId })
        assertEquals("按类型→新到旧", SortMode.labelOf("type_time_desc"))
        assertEquals(SortMode.TYPE_TIME_DESC, SortMode.fromKey("type_time_desc"))
        assertTrue(SortMode.KEYS.contains("type_time_desc"))
    }

    @Test
    fun v1724_sizeTimeDesc_sizeDescThenNewest_unknownLast() {
        fun me(id: String, name: String, size: Long, t: Long) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploadTimeSec = t,
        )
        val list = listOf(
            me("s100_new", "new.pdf", 100, 500),
            me("s300_old", "old.pdf", 300, 100),
            me("s500_big", "big.pdf", 500, 50),
            me("s300_b", "B.pdf", 300, 400),
            me("s300_unknown", "unknown.pdf", 300, 0),
            me("s100_unknown", "none.pdf", 100, 0),
            me("s300_a", "A.pdf", 300, 400),
            me("s50_small", "small.pdf", 50, 999),
        )
        // 大小降序（大的在前）；同大小内上传时间降序（未知时间最后）；同时间按名字忽略大小写
        val expected = listOf(
            "s500_big",
            "s300_a", "s300_b", "s300_old", "s300_unknown",
            "s100_new", "s100_unknown",
            "s50_small",
        )
        assertEquals(expected, JobPlanner.sort(list, SortMode.SIZE_TIME_DESC.key).map { it.fileId })
        assertEquals(expected, JobPlanner.sort(list, " size_time_desc ").map { it.fileId })
        assertEquals("按大小→新到旧", SortMode.labelOf("size_time_desc"))
        assertEquals(SortMode.SIZE_TIME_DESC, SortMode.fromKey("size_time_desc"))
        assertTrue(SortMode.KEYS.contains("size_time_desc"))
    }

    @Test
    fun v1725_sizeTimeAsc_sizeDescThenOldest_unknownLast() {
        fun me(id: String, name: String, size: Long, t: Long) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploadTimeSec = t,
        )
        val list = listOf(
            me("s100_new", "new.pdf", 100, 500),
            me("s300_old", "old.pdf", 300, 100),
            me("s500_big", "big.pdf", 500, 50),
            me("s300_b", "B.pdf", 300, 400),
            me("s300_unknown", "unknown.pdf", 300, 0),
            me("s100_unknown", "none.pdf", 100, 0),
            me("s300_a", "A.pdf", 300, 400),
            me("s50_small", "small.pdf", 50, 999),
        )
        // 大小降序（大的在前）；同大小内上传时间升序（旧到新，未知时间最后）；同时间按名字忽略大小写
        val expected = listOf(
            "s500_big",
            "s300_old", "s300_a", "s300_b", "s300_unknown",
            "s100_new", "s100_unknown",
            "s50_small",
        )
        assertEquals(expected, JobPlanner.sort(list, SortMode.SIZE_TIME_ASC.key).map { it.fileId })
        assertEquals(expected, JobPlanner.sort(list, " size_time_asc ").map { it.fileId })
        assertEquals("按大小→旧到新", SortMode.labelOf("size_time_asc"))
        assertEquals(SortMode.SIZE_TIME_ASC, SortMode.fromKey("size_time_asc"))
        assertTrue(SortMode.KEYS.contains("size_time_asc"))
        assertEquals(33, SortMode.KEYS.size)
    }


    @Test
    fun v1727_uploaderTimeAsc_uploaderThenOldest_unknownLast() {
        fun me(id: String, name: String, uploader: String, t: Long, size: Long = 10) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploader = uploader, uploadTimeSec = t,
        )
        val list = listOf(
            me("alice_new", "c.pdf", "alice", 500),
            me("alice_old", "a.pdf", "alice", 50),
            me("alice_unknown", "d.pdf", "alice", 0),
            me("alice_tie_b", "B.pdf", "  alice ", 400),
            me("alice_tie_a", "a.PDF", "alice", 400),
            me("bob_old", "b.pdf", "Bob", 100),
            me("bob_unknown", "a.pdf", "Bob", 0),
            me("empty", "z.pdf", "", 10),
        )
        // 上传者忽略大小写升序（空上传者最后）；同上传者内上传时间升序（旧到新，未知时间最后）；
        // 同时间按文件名忽略大小写升序，再按大小
        val expected = listOf(
            "alice_old", "alice_tie_a", "alice_tie_b", "alice_new", "alice_unknown",
            "bob_old", "bob_unknown",
            "empty",
        )
        assertEquals(expected, JobPlanner.sort(list, SortMode.UPLOADER_TIME_ASC.key).map { it.fileId })
        assertEquals(expected, JobPlanner.sort(list, " uploader_time_asc ").map { it.fileId })
        assertEquals("按上传者→旧到新", SortMode.labelOf("uploader_time_asc"))
        assertEquals(SortMode.UPLOADER_TIME_ASC, SortMode.fromKey("uploader_time_asc"))
        assertTrue(SortMode.KEYS.contains("uploader_time_asc"))
        assertEquals(33, SortMode.KEYS.size)
    }

    @Test
    fun v1729_typeTimeAsc_categoryOrderThenOldest_unknownLast() {
        fun me(id: String, name: String, t: Long, size: Long = 10) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploadTimeSec = t,
        )
        val list = listOf(
            me("v", "v.mp4", 100),
            me("img_unknown", "a.jpg", 0),
            me("doc_unknown", "a.pdf", 0),
            me("doc_new", "a.pdf", 500),
            me("doc_old", "z.pdf", 100),
            me("doc_tie_b", "B.PDF", 200),
            me("doc_tie_a", "a.pdf", 200),
            me("img_old", "b.jpg", 50),
        )
        // 类型顺序：文档→图片→视频→…；同类型内上传时间升序（旧到新，未知时间最后）；
        // 同时间按文件名忽略大小写、再按大小
        val expected = listOf(
            "doc_old", "doc_tie_a", "doc_tie_b", "doc_new", "doc_unknown",
            "img_old", "img_unknown",
            "v",
        )
        assertEquals(expected, JobPlanner.sort(list, SortMode.TYPE_TIME_ASC.key).map { it.fileId })
        assertEquals(expected, JobPlanner.sort(list, " type_time_asc ").map { it.fileId })
        assertEquals("按类型→旧到新", SortMode.labelOf("type_time_asc"))
        assertEquals(SortMode.TYPE_TIME_ASC, SortMode.fromKey("type_time_asc"))
        assertTrue(SortMode.KEYS.contains("type_time_asc"))
        assertEquals(33, SortMode.KEYS.size)
    }

    @Test
    fun v1731_weekdayTimeAsc_weekdayOrderThenOldest_unknownLast() {
        fun me(id: String, name: String, t: Long, size: Long = 10) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploadTimeSec = t,
        )
        val mon = java.time.LocalDateTime.of(2027, 1, 4, 8, 0)
            .toEpochSecond(java.time.ZoneOffset.ofHours(8))
        val list = listOf(
            me("sun", "a.pdf", mon + 6 * 86400),
            me("unk_b", "b.pdf", 0L),
            me("mon_new", "n.pdf", mon + 7200),
            me("tue", "x.pdf", mon + 86400),
            me("mon_tie_b", "B.PDF", mon + 3600),
            me("mon_tie_a", "a.pdf", mon + 3600),
            me("mon_old", "z.pdf", mon),
            me("unk_a", "a.pdf", -5L),
        )
        // 北京时间周一→周日（未知时间最后）；同星期内上传时间升序（未知时间最后）；
        // 同时间按文件名忽略大小写、再按大小
        val expected = listOf(
            "mon_old", "mon_tie_a", "mon_tie_b", "mon_new", "tue", "sun",
            "unk_a", "unk_b",
        )
        assertEquals(expected, JobPlanner.sort(list, SortMode.WEEKDAY_TIME_ASC.key).map { it.fileId })
        assertEquals(expected, JobPlanner.sort(list, " weekday_time_asc ").map { it.fileId })
        assertEquals("按星期→旧到新", SortMode.labelOf("weekday_time_asc"))
        assertEquals(SortMode.WEEKDAY_TIME_ASC, SortMode.fromKey("weekday_time_asc"))
        assertTrue(SortMode.KEYS.contains("weekday_time_asc"))
        assertEquals(33, SortMode.KEYS.size)
    }

    @Test
    fun v1733_weekdayTypeAsc_weekdayOrderThenCategoryOrder() {
        fun me(id: String, name: String, t: Long, size: Long = 10) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploadTimeSec = t,
        )
        val mon = java.time.LocalDateTime.of(2027, 1, 4, 8, 0)
            .toEpochSecond(java.time.ZoneOffset.ofHours(8))
        val list = listOf(
            me("sun_doc", "a.pdf", mon + 6 * 86400),
            me("unk_img", "b.jpg", 0L),
            me("mon_img", "c.jpg", mon + 100),
            me("mon_doc_b", "B.PDF", mon + 200),
            me("mon_doc_a", "a.pdf", mon + 200),
            me("tue_vid", "d.mp4", mon + 86400),
        )
        // 周一→周日（未知时间最后）；同星期内按类型枚举顺序（文档→图片→视频）；同类型按文件名忽略大小写、大小
        val expected = listOf(
            "mon_doc_a", "mon_doc_b", "mon_img", "tue_vid", "sun_doc", "unk_img",
        )
        assertEquals(expected, JobPlanner.sort(list, SortMode.WEEKDAY_TYPE_ASC.key).map { it.fileId })
        assertEquals(expected, JobPlanner.sort(list, " weekday_type_asc ").map { it.fileId })
        assertEquals("按星期→类型", SortMode.labelOf("weekday_type_asc"))
        assertEquals(SortMode.WEEKDAY_TYPE_ASC, SortMode.fromKey("weekday_type_asc"))
        assertTrue(SortMode.KEYS.contains("weekday_type_asc"))
        assertEquals(33, SortMode.KEYS.size)
    }



    @Test
    fun v1735_typeSizeDesc_categoryOrderThenSizeDesc_thenNewest() {
        fun me(id: String, name: String, t: Long, size: Long = 10) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploadTimeSec = t,
        )
        val list = listOf(
            me("vid_small", "v.mp4", 900, 10),
            me("img_big", "p.jpg", 100, 900),
            me("doc_small", "a.pdf", 900, 50),
            me("doc_mid_unknown", "a.pdf", 0L, 200),
            me("doc_mid_new", "c.pdf", 500, 200),
            me("doc_mid_old_tie_b", "B.pdf", 300, 200),
            me("doc_mid_old_tie_a", "a.pdf", 300, 200),
            me("doc_big", "z.pdf", 100, 500),
        )
        // 类型顺序 文档→图片→视频；同类型大小降序；同大小上传时间降序（未知时间最后）；
        // 同时间按文件名忽略大小写，再按大小
        val expected = listOf(
            "doc_big",
            "doc_mid_new", "doc_mid_old_tie_a", "doc_mid_old_tie_b", "doc_mid_unknown",
            "doc_small",
            "img_big",
            "vid_small",
        )
        assertEquals(expected, JobPlanner.sort(list, SortMode.TYPE_SIZE_DESC.key).map { it.fileId })
        assertEquals(expected, JobPlanner.sort(list, " type_size_desc ").map { it.fileId })
        assertEquals("按类型→大到小", SortMode.labelOf("type_size_desc"))
        assertEquals(SortMode.TYPE_SIZE_DESC, SortMode.fromKey("type_size_desc"))
        assertTrue(SortMode.KEYS.contains("type_size_desc"))
        assertEquals(33, SortMode.KEYS.size)
        assertEquals("vid_small", list.first().fileId) // 不改原列表
    }

    @Test
    fun v1737_typeSizeAsc_categoryOrderThenSizeAsc_thenNewest() {
        fun me(id: String, name: String, t: Long, size: Long = 10) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileClassifier.categoryOf(name),
            size = size, busId = 102, uploadTimeSec = t,
        )
        val list = listOf(
            me("vid_small", "v.mp4", 900, 10),
            me("img_big", "p.jpg", 100, 900),
            me("doc_big", "z.pdf", 100, 500),
            me("doc_small", "a.pdf", 900, 50),
            me("doc_mid_unknown", "a.pdf", 0L, 200),
            me("doc_mid_new", "c.pdf", 500, 200),
            me("doc_mid_old_tie_b", "B.pdf", 300, 200),
            me("doc_mid_old_tie_a", "a.pdf", 300, 200),
        )
        // 类型顺序 文档→图片→视频；同类型大小升序；同大小上传时间降序（未知时间最后）；
        // 同时间按文件名忽略大小写，再按大小
        val expected = listOf(
            "doc_small",
            "doc_mid_new", "doc_mid_old_tie_a", "doc_mid_old_tie_b", "doc_mid_unknown",
            "doc_big",
            "img_big",
            "vid_small",
        )
        assertEquals(expected, JobPlanner.sort(list, SortMode.TYPE_SIZE_ASC.key).map { it.fileId })
        assertEquals(expected, JobPlanner.sort(list, " type_size_asc ").map { it.fileId })
        assertEquals("按类型→小到大", SortMode.labelOf("type_size_asc"))
        assertEquals(SortMode.TYPE_SIZE_ASC, SortMode.fromKey("type_size_asc"))
        assertTrue(SortMode.KEYS.contains("type_size_asc"))
        assertEquals(33, SortMode.KEYS.size)
        assertEquals("vid_small", list.first().fileId) // 不改原列表
    }

    @Test
    fun v1739_extSizeDesc_extensionOrderThenSizeDescThenTimeUnknownLast() {
        val list = listOf(
            MatchEntry(fileId = "pdf-small", name = "a.pdf", folderPath = "", category = FileCategory.DOC, size = 10, busId = 102, uploadTimeSec = 100L),
            MatchEntry(fileId = "pdf-big", name = "b.PDF", folderPath = "", category = FileCategory.DOC, size = 50, busId = 102, uploadTimeSec = 100L),
            MatchEntry(fileId = "pdf-big-new", name = "c.pdf", folderPath = "", category = FileCategory.DOC, size = 50, busId = 102, uploadTimeSec = 200L),
            MatchEntry(fileId = "pdf-big-unknown", name = "d.pdf", folderPath = "", category = FileCategory.DOC, size = 50, busId = 102, uploadTimeSec = 0L),
            MatchEntry(fileId = "docx", name = "e.docx", folderPath = "", category = FileCategory.DOC, size = 100, busId = 102, uploadTimeSec = 50L),
            MatchEntry(fileId = "noext", name = "README", folderPath = "", category = FileCategory.OTHER, size = 500, busId = 102, uploadTimeSec = 50L),
        )
        // 扩展名升序：docx → pdf（同扩展名内大小降序，同大小上传时间降序未知最后）→ 无后缀最后
        assertEquals(
            listOf("docx", "pdf-big-new", "pdf-big", "pdf-big-unknown", "pdf-small", "noext"),
            JobPlanner.sort(list, SortMode.EXT_SIZE_DESC.key).map { it.fileId },
        )
        assertEquals(SortMode.EXT_SIZE_DESC, SortMode.fromKey("ext_size_desc"))
        assertTrue(SortMode.KEYS.contains("ext_size_desc"))
        assertEquals(33, SortMode.KEYS.size)
        assertTrue(JobPlanner.sort(emptyList(), SortMode.EXT_SIZE_DESC.key).isEmpty())
        // NFKC 开关：开启后全角 ．ＰＤＦ 按 pdf 排序，不再当无后缀排最后
        val fw = listOf(
            MatchEntry(fileId = "fw", name = "报告．ＰＤＦ", folderPath = "", category = FileCategory.DOC, size = 1, busId = 102),
            MatchEntry(fileId = "png", name = "a.png", folderPath = "", category = FileCategory.IMAGE, size = 1, busId = 102),
        )
        assertEquals(listOf("png", "fw"), JobPlanner.sort(fw, SortMode.EXT_SIZE_DESC.key, nfkc = false).map { it.fileId })
        assertEquals(listOf("fw", "png"), JobPlanner.sort(fw, SortMode.EXT_SIZE_DESC.key, nfkc = true).map { it.fileId })
    }
}
