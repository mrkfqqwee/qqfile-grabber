package io.github.qqfilegrabber.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewSortTest {

    private fun m(name: String, size: Long, time: Long) = MatchEntry(
        fileId = "id-$name", name = name, folderPath = "", category = FileCategory.OTHER,
        size = size, busId = 102, uploadTimeSec = time,
    )

    @Test
    fun options_andKeyFallback() {
        assertEquals(32, PreviewSort.OPTIONS.size) // v1.7.23 新增按类型→新到旧
        assertEquals(PreviewSort.DEFAULT, PreviewSort.fromKey(null).key)
        assertEquals(PreviewSort.DEFAULT, PreviewSort.fromKey("").key)
        assertEquals(PreviewSort.DEFAULT, PreviewSort.fromKey("bogus").key)
        assertEquals(PreviewSort.SIZE_DESC, PreviewSort.fromKey(" SIZE_DESC ").key)
        assertEquals("小到大", PreviewSort.fromKey("size_asc").label)
        assertEquals(PreviewSort.DEFAULT, PreviewSort.fromKey("   ").key)
        assertEquals(PreviewSort.NAME_ASC, PreviewSort.fromKey("name_asc").key)
        assertEquals(PreviewSort.NATURAL_ASC, PreviewSort.fromKey(" NATURAL_ASC ").key)
        assertEquals("自然顺序", PreviewSort.fromKey("natural_asc").label)
        // v1.7.0：新增按上传者 / 下载最多
        assertEquals(PreviewSort.UPLOADER_ASC, PreviewSort.fromKey(" UPLOADER_ASC ").key)
        assertEquals("按上传者", PreviewSort.fromKey("uploader_asc").label)
        assertEquals(PreviewSort.DOWNLOADS_DESC, PreviewSort.fromKey("downloads_desc").key)
        assertEquals("下载最多", PreviewSort.fromKey("DOWNLOADS_DESC").label)
        // v1.7.1：新增旧到新 / 冷门优先
        assertEquals(PreviewSort.TIME_ASC, PreviewSort.fromKey(" TIME_ASC ").key)
        assertEquals("旧到新", PreviewSort.fromKey("time_asc").label)
        assertEquals(PreviewSort.DOWNLOADS_ASC, PreviewSort.fromKey("DOWNLOADS_ASC").key)
        assertEquals("冷门优先", PreviewSort.fromKey("downloads_asc").label)
    }

    @Test
    fun v160_naturalSort_numbersByValue_andTieBreaksBySize() {
        val list = listOf(
            m("第10课.pdf", 10, 0),
            m("第2课.pdf", 30, 0),
            m("第1课.pdf", 20, 0),
            m("第2课.pdf", 5, 0),
            m("A.pdf", 1, 0),
        )
        // 数字按数值：第1课 < 第2课（同名再按大小 5 < 30） < 第10课；A.pdf 忽略大小写排最前
        assertEquals(
            listOf("A.pdf", "第1课.pdf", "第2课.pdf", "第2课.pdf", "第10课.pdf"),
            PreviewSort.sort(list, PreviewSort.NATURAL_ASC).map { it.name },
        )
        assertEquals(
            listOf(5L, 30L),
            PreviewSort.sort(list, PreviewSort.NATURAL_ASC).filter { it.name == "第2课.pdf" }.map { it.size },
        )
        // 不改原列表
        assertEquals("第10课.pdf", list.first().name)
    }

    @Test
    fun v161_naturalSort_leadingZerosDoNotOverrideFollowingChars() {
        val list = listOf(
            m("第02a课.pdf", 1, 0),
            m("第2z课.pdf", 1, 0),
            m("第2a课.pdf", 1, 0),
        )
        // 数字段数值相等（02 == 2）时继续比后面的字符：a < z，所以第02a课在前；后缀相同再用前导零个数裁决（2a 在 02a 前）
        assertEquals(
            listOf("第2a课.pdf", "第02a课.pdf", "第2z课.pdf"),
            PreviewSort.sort(list, PreviewSort.NATURAL_ASC).map { it.name },
        )
        // 自然键相同时才用大小兜底；前导零不同但其余相同仍保持确定性
        val sameSuffix = listOf(m("a2b.pdf", 9, 0), m("a02b.pdf", 1, 0), m("a01b.pdf", 5, 0))
        assertEquals(
            listOf("a01b.pdf", "a2b.pdf", "a02b.pdf"),
            PreviewSort.sort(sameSuffix, PreviewSort.NATURAL_ASC).map { it.name },
        )
    }

    @Test
    fun sort_bySizeTimeAndName_withTieBreakers() {
        val list = listOf(
            m("b.pdf", 200, 100),
            m("a.pdf", 200, 100),
            m("big.zip", 900, 50),
            m("old.txt", 10, 10),
            m("new.pdf", 300, 900),
        )
        // 大到小：同大小按文件名升序
        assertEquals(
            listOf("big.zip", "new.pdf", "a.pdf", "b.pdf", "old.txt"),
            PreviewSort.sort(list, PreviewSort.SIZE_DESC).map { it.name },
        )
        // 小到大：同大小按文件名升序
        assertEquals(
            listOf("old.txt", "a.pdf", "b.pdf", "new.pdf", "big.zip"),
            PreviewSort.sort(list, PreviewSort.SIZE_ASC).map { it.name },
        )
        // 新到旧：上传时间未知（0）自然排最后
        val withUnknown = list + m("unknown.bin", 1, 0)
        assertEquals(
            listOf("new.pdf", "a.pdf", "b.pdf", "big.zip", "old.txt", "unknown.bin"),
            PreviewSort.sort(withUnknown, PreviewSort.TIME_DESC).map { it.name },
        )
        // 按名字：忽略大小写升序，同名字按大小
        assertEquals(
            listOf("a.pdf", "b.pdf", "big.zip", "new.pdf", "old.txt"),
            PreviewSort.sort(list, PreviewSort.NAME_ASC).map { it.name },
        )
        // 不改原列表
        assertEquals(listOf("b.pdf", "a.pdf", "big.zip", "old.txt", "new.pdf"), list.map { it.name })
    }

    @Test
    fun defaultAndUnknownKeepOriginalOrder() {
        val list = listOf(m("b.pdf", 1, 0), m("a.pdf", 9, 0), m("c.pdf", 5, 0))
        assertEquals(listOf("b.pdf", "a.pdf", "c.pdf"), PreviewSort.sort(list, PreviewSort.DEFAULT).map { it.name })
        assertEquals(listOf("b.pdf", "a.pdf", "c.pdf"), PreviewSort.sort(list, "nope").map { it.name })
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.SIZE_DESC).isEmpty())
    }


    // ---------- v1.7.0：按上传者 / 下载最多 ----------

    @Test
    fun v170_sortByUploader_andByDownloads_withTieBreakers() {
        fun full(name: String, size: Long, uploader: String, dl: Int) = MatchEntry(
            fileId = "id-$name-$size-$dl", name = name, folderPath = "", category = FileCategory.OTHER,
            size = size, busId = 102, uploader = uploader, downloadTimes = dl,
        )
        val list = listOf(
            full("b.pdf", 10, "张三", 5),
            full("a.pdf", 20, "李四", 50),
            full("c.pdf", 30, "李四", 5),
            full("z.pdf", 40, "", 100),
            full("d.pdf", 5, "李四", 5),
            full("e.pdf", 50, "王五", 50),
        )
        // 按上传者：升序；空上传者排最后；同上传者按名字忽略大小写，再按大小（李四的 c 5 < d 5? c 在 d 前，a 20 在 c 30 前）
        assertEquals(
            listOf("b.pdf", "a.pdf", "c.pdf", "d.pdf", "e.pdf", "z.pdf"),
            PreviewSort.sort(list, PreviewSort.UPLOADER_ASC).map { it.name },
        )
        // 同名同上传者按大小
        val same = listOf(full("x.pdf", 9, "张三", 0), full("x.pdf", 2, "张三", 0))
        assertEquals(listOf(2L, 9L), PreviewSort.sort(same, PreviewSort.UPLOADER_ASC).map { it.size })
        // 下载最多：次数从高到低；同次数按名字、再按大小；0 次也排在后面不乱
        assertEquals(
            listOf("z.pdf", "a.pdf", "e.pdf", "b.pdf", "c.pdf", "d.pdf"),
            PreviewSort.sort(list, PreviewSort.DOWNLOADS_DESC).map { it.name },
        )
        val tie = listOf(full("b.pdf", 7, "x", 3), full("a.pdf", 4, "x", 3), full("a.pdf", 1, "x", 3))
        assertEquals(listOf("a.pdf", "a.pdf", "b.pdf"), PreviewSort.sort(tie, PreviewSort.DOWNLOADS_DESC).map { it.name })
        assertEquals(listOf(1L, 4L), PreviewSort.sort(tie, PreviewSort.DOWNLOADS_DESC).filter { it.name == "a.pdf" }.map { it.size })
        // 不改原列表
        assertEquals(listOf("b.pdf", "a.pdf", "c.pdf", "z.pdf", "d.pdf", "e.pdf"), list.map { it.name })
    }

    // ---------- v1.7.1：旧到新 / 冷门优先 ----------

    @Test
    fun v171_sortByTimeAscending_andDownloadsAscending_withTieBreakers() {
        fun full(name: String, size: Long, time: Long, dl: Int) = MatchEntry(
            fileId = "id-$name-$size-$time-$dl", name = name, folderPath = "", category = FileCategory.OTHER,
            size = size, busId = 102, uploadTimeSec = time, downloadTimes = dl,
        )
        val list = listOf(
            full("b.pdf", 20, 100, 50),
            full("a.pdf", 10, 100, 3),
            full("new.pdf", 30, 900, 10),
            full("old.pdf", 40, 10, 0),
            full("unknown.bin", 1, 0, 7),
        )
        // 旧到新：上传时间升序；未知时间（0）排最后；同一时间按名字忽略大小写、再按大小
        assertEquals(
            listOf("old.pdf", "a.pdf", "b.pdf", "new.pdf", "unknown.bin"),
            PreviewSort.sort(list, PreviewSort.TIME_ASC).map { it.name },
        )
        // 冷门优先：下载次数少到多；同次数按名字、再按大小；0 次排最前
        assertEquals(
            listOf("old.pdf", "a.pdf", "unknown.bin", "new.pdf", "b.pdf"),
            PreviewSort.sort(list, PreviewSort.DOWNLOADS_ASC).map { it.name },
        )
        // 同下载次数同名字时按大小升序
        val tie = listOf(full("x.pdf", 9, 1, 3), full("x.pdf", 2, 2, 3), full("a.pdf", 5, 3, 3))
        assertEquals(
            listOf("a.pdf", "x.pdf", "x.pdf"),
            PreviewSort.sort(tie, PreviewSort.DOWNLOADS_ASC).map { it.name },
        )
        assertEquals(
            listOf(2L, 9L),
            PreviewSort.sort(tie, PreviewSort.DOWNLOADS_ASC).filter { it.name == "x.pdf" }.map { it.size },
        )
        // 不改原列表
        assertEquals(listOf("b.pdf", "a.pdf", "new.pdf", "old.pdf", "unknown.bin"), list.map { it.name })
    }

    // ---------- v1.7.3：按扩展名 / 按文件夹 / 按群聊 ----------

    @Test
    fun v173_optionsAndSortByExtensionFolderGroup_withTieBreakers() {
        assertEquals(32, PreviewSort.OPTIONS.size)
        assertEquals(PreviewSort.EXT_ASC, PreviewSort.fromKey(" EXT_ASC ").key)
        assertEquals("按扩展名", PreviewSort.fromKey("ext_asc").label)
        assertEquals(PreviewSort.PATH_ASC, PreviewSort.fromKey("PATH_ASC").key)
        assertEquals("按文件夹", PreviewSort.fromKey("path_asc").label)
        assertEquals(PreviewSort.GROUP_ASC, PreviewSort.fromKey("GROUP_ASC").key)
        assertEquals("按群聊", PreviewSort.fromKey("group_asc").label)

        fun e(id: String, name: String, folder: String, groupName: String, groupCode: Long, size: Long = 10) = MatchEntry(
            fileId = id, name = name, folderPath = folder, category = FileCategory.OTHER,
            size = size, busId = 102, groupName = groupName, groupCode = groupCode,
        )
        val list = listOf(
            e("1", "z.pdf", "/b", "Beta", 200),
            e("2", "m.txt", "", "Alpha", 100),
            e("3", "a", "/b", "Beta", 200),
            e("4", "c.pdf", "/c", "", 300),
            e("5", "d.docx", "/a", "Alpha", 100),
            e("6", "b.pdf", "/a", "Beta", 200),
        )
        // 按扩展名：docx → pdf（名字升序 b/c/z）→ txt → 无后缀排最后
        assertEquals(
            listOf("d.docx", "b.pdf", "c.pdf", "z.pdf", "m.txt", "a"),
            PreviewSort.sort(list, PreviewSort.EXT_ASC).map { it.name },
        )
        // 按文件夹：根目录 "" 排最前；/a 里按名字 b.pdf < d.docx；/b 里 a < z.pdf；/c 最后
        assertEquals(
            listOf("m.txt", "b.pdf", "d.docx", "a", "z.pdf", "c.pdf"),
            PreviewSort.sort(list, PreviewSort.PATH_ASC).map { it.name },
        )
        // 按群聊：Alpha 100（d.docx、m.txt）→ Beta 200（a、b.pdf、z.pdf）→ 空群名排最后（c.pdf）
        assertEquals(
            listOf("d.docx", "m.txt", "a", "b.pdf", "z.pdf", "c.pdf"),
            PreviewSort.sort(list, PreviewSort.GROUP_ASC).map { it.name },
        )
        // 同扩展名 / 同文件夹 / 同群聊且同名时按大小升序
        assertArrayEquals(longArrayOf(2L, 9L), PreviewSort.sort(listOf(e("x1", "x.pdf", "/a", "G", 1, 9), e("x2", "x.pdf", "/a", "G", 1, 2)), PreviewSort.EXT_ASC).map { it.size }.toLongArray())
        assertArrayEquals(longArrayOf(1L, 5L), PreviewSort.sort(listOf(e("x1", "x.pdf", "/a", "G", 1, 5), e("x2", "x.pdf", "/a", "G", 1, 1)), PreviewSort.PATH_ASC).map { it.size }.toLongArray())
        assertArrayEquals(longArrayOf(3L, 8L), PreviewSort.sort(listOf(e("x1", "x.pdf", "/a", "G", 1, 8), e("x2", "x.pdf", "/a", "G", 1, 3)), PreviewSort.GROUP_ASC).map { it.size }.toLongArray())
        // 不改原列表
        assertEquals(listOf("z.pdf", "m.txt", "a", "c.pdf", "d.docx", "b.pdf"), list.map { it.name })
    }

    // ---------- v1.7.4：按扩展名排序支持 NFKC（全角点 / 全角后缀） ----------

    @Test
    fun v174_extAsc_nfkcFullwidthDotAndLetters() {
        fun en(id: String, name: String) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileCategory.OTHER,
            size = 10, busId = 102,
        )
        val list = listOf(en("1", "报告．ＰＤＦ"), en("2", "a.txt"), en("3", "b.pdf"), en("4", "README"))
        // 关 NFKC：全角点识别不出扩展名，和 README 一样当无后缀排最后（按名字排序）
        assertEquals(
            listOf("b.pdf", "a.txt", "README", "报告．ＰＤＦ"),
            PreviewSort.sort(list, PreviewSort.EXT_ASC).map { it.name },
        )
        // 开 NFKC：报告．ＰＤＦ 归一化成 报告.PDF → 扩展名 pdf，排在 b.pdf 后面（b < 报）、a.txt 前面
        assertEquals(
            listOf("b.pdf", "报告．ＰＤＦ", "a.txt", "README"),
            PreviewSort.sort(list, PreviewSort.EXT_ASC, nfkc = true).map { it.name },
        )
        // 其他排序不受 nfkc 参数影响（默认参数兼容旧调用）
        assertEquals(
            PreviewSort.sort(list, PreviewSort.PATH_ASC).map { it.name },
            PreviewSort.sort(list, PreviewSort.PATH_ASC, nfkc = true).map { it.name },
        )
    }

    // ---------- v1.7.5：名字短→长 ----------

    @Test
    fun v175_nameLenAsc_byCodePointsWithTieBreakers() {
        assertEquals(PreviewSort.NAME_LEN_ASC, PreviewSort.fromKey(" NAME_LEN_ASC ").key)
        assertEquals("名字短→长", PreviewSort.fromKey("name_len_asc").label)

        fun e(id: String, name: String, size: Long = 10) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileCategory.OTHER,
            size = size, busId = 102,
        )
        val list = listOf(
            e("1", "很长很长的名字.pdf"),
            e("2", "a.pdf"),
            e("3", "abcd.pdf"),
            e("4", "abc.pdf", size = 99),
            e("5", "abc.pdf", size = 5),
            e("6", "  abc.pdf"), // trim 后 7 个字，和 abc.pdf 同长
            e("7", "😀😀.pdf"), // 两个 emoji 各算 1 个码点 → 6 个字
        )
        // 码点长度升序：a.pdf(5) < abc.pdf(7) < abc.pdf(7) < "  abc.pdf"(trim 后 7) < 😀😀.pdf(6? 见下) ...
        // 直接按长度断言更直观：验证首尾和同长排序规则
        val sorted = PreviewSort.sort(list, PreviewSort.NAME_LEN_ASC)
        assertEquals("a.pdf", sorted.first().name)
        assertEquals("很长很长的名字.pdf", sorted.last().name)
        // 同长度按名字忽略大小写，再按大小升序
        val sameLen = listOf(e("x", "bbb.pdf", 9), e("y", "AAA.pdf", 3), e("z", "AAA.pdf", 1))
        assertEquals(listOf("AAA.pdf", "AAA.pdf", "bbb.pdf"), PreviewSort.sort(sameLen, PreviewSort.NAME_LEN_ASC).map { it.name })
        assertEquals(listOf(1L, 3L, 9L), PreviewSort.sort(sameLen, PreviewSort.NAME_LEN_ASC).map { it.size })
        // emoji 按码点算 1 个字：😀😀.pdf 是 6 个码点，和 5 个码点的 a.pdf 比排后面，但排在更长的中文名前面
        val emoji = e("emo", "😀😀.pdf")
        val order = PreviewSort.sort(list + emoji, PreviewSort.NAME_LEN_ASC).map { it.fileId }
        assertTrue(order.indexOf("2") < order.indexOf("emo"))
        assertTrue(order.indexOf("emo") < order.indexOf("1"))
    }

    @Test
    fun v176_nameLenAsc_tieBreakerUsesTrimmedNameLikeLength() {
        fun e(id: String, name: String, size: Long) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileCategory.OTHER,
            size = size, busId = 102,
        )
        // 两个名字 trim 后都是 abc.pdf（同长度）；先按名字（相等）再按大小升序 → 5 在前
        // 旧实现按未 trim 的名字排（前导空格排最前），会把 size=10 的排到 size=5 前面
        val list = listOf(e("spaced", "  abc.pdf", 10), e("plain", "abc.pdf", 5))
        assertEquals(listOf(5L, 10L), PreviewSort.sort(list, PreviewSort.NAME_LEN_ASC).map { it.size })
    }

    // ---------- v1.7.7：名字长→短 / 按类型 ----------

    @Test
    fun v177_nameLenDesc_andCategoryAsc_withTieBreakers() {
        assertEquals(PreviewSort.NAME_LEN_DESC, PreviewSort.fromKey(" NAME_LEN_DESC ").key)
        assertEquals("名字长→短", PreviewSort.fromKey("name_len_desc").label)
        assertEquals(PreviewSort.CATEGORY_ASC, PreviewSort.fromKey(" CATEGORY_ASC ").key)
        assertEquals("按类型", PreviewSort.fromKey("category_asc").label)

        fun e(id: String, name: String, category: FileCategory, size: Long = 10) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = category,
            size = size, busId = 102,
        )
        val list = listOf(
            e("1", "a.pdf", FileCategory.DOC, 9),
            e("2", "笔记.pdf", FileCategory.DOC, 5),
            e("3", "zz.png", FileCategory.IMAGE, 3),
            e("4", "mp4", FileCategory.VIDEO, 1),
            e("5", "a.pdf", FileCategory.DOC, 2),
        )
        // 名字长→短：按 trim 后码点数降序；同长度按名字忽略大小写、再按大小升序
        assertEquals(
            listOf("zz.png", "笔记.pdf", "a.pdf", "a.pdf", "mp4"),
            PreviewSort.sort(list, PreviewSort.NAME_LEN_DESC).map { it.name },
        )
        assertEquals(
            listOf(2L, 9L),
            PreviewSort.sort(list, PreviewSort.NAME_LEN_DESC).filter { it.name == "a.pdf" }.map { it.size },
        )
        // 按类型：按类型标签排序（文档 < 图片 < 视频... 实际按中文字符串顺序：「图片」<「文档」<「视频」? 以 label 为准）
        val catOrder = PreviewSort.sort(list, PreviewSort.CATEGORY_ASC).map { it.category }
        assertEquals(catOrder.sortedBy { it.label }.toSet(), catOrder.toSet())
        for (i in 1 until catOrder.size) {
            assertTrue(catOrder[i - 1].label <= catOrder[i].label)
        }
        // 同类型内按名字忽略大小写、再按大小升序（a.pdf 2 < a.pdf 9 < 笔记.pdf）
        val docNames = PreviewSort.sort(list, PreviewSort.CATEGORY_ASC)
            .filter { it.category == FileCategory.DOC }
            .map { it.name to it.size }
        assertEquals(listOf("a.pdf" to 2L, "a.pdf" to 9L, "笔记.pdf" to 5L), docNames)
        // 不改原列表
        assertEquals(listOf("a.pdf", "笔记.pdf", "zz.png", "mp4", "a.pdf"), list.map { it.name })
    }

    // ---------- v1.7.8：按群聊→新到旧 ----------

    @Test
    fun v178_groupTimeDesc_groupsThenNewestFirst() {
        fun gm(code: Long, gname: String, name: String, size: Long, time: Long) =
            m(name, size, time).copy(groupCode = code, groupName = gname)
        val list = listOf(
            gm(200, "B群", "b_old.pdf", 1, 100),
            gm(100, "A群", "a_old.pdf", 1, 100),
            gm(100, "A群", "a_new.pdf", 5, 300),
            gm(300, "", "empty_old.pdf", 1, 100),
            gm(100, "A群", "a_new.pdf", 3, 300),
            gm(100, "A群", "a_new2.pdf", 7, 300),
            gm(300, "", "empty_new.pdf", 1, 200),
        )
        val sorted = PreviewSort.sort(list, PreviewSort.GROUP_TIME_DESC)
        assertEquals(
            listOf("a_new.pdf", "a_new.pdf", "a_new2.pdf", "a_old.pdf", "b_old.pdf", "empty_new.pdf", "empty_old.pdf"),
            sorted.map { it.name },
        )
        assertEquals(listOf(3L, 5L), sorted.filter { it.name == "a_new.pdf" }.map { it.size })
        assertEquals("按群聊→新到旧", PreviewSort.fromKey(" GROUP_TIME_DESC ").label)
        assertEquals(PreviewSort.GROUP_TIME_DESC, PreviewSort.fromKey("group_time_desc").key)
        // 不改原列表
        assertEquals("b_old.pdf", list.first().name)
    }

    // ---------- v1.7.10：按名字倒序 ----------

    @Test
    fun v1710_nameDesc_ignoresCaseAndTieBreaksBySize() {
        val list = listOf(m("b.pdf", 2, 0), m("A.pdf", 5, 0), m("a.pdf", 1, 0), m("C.pdf", 3, 0))
        val sorted = PreviewSort.sort(list, PreviewSort.NAME_DESC)
        assertEquals(listOf("C.pdf", "b.pdf", "a.pdf", "A.pdf"), sorted.map { it.name })
        assertEquals(listOf(1L, 5L), sorted.filter { it.name.equals("a.pdf", ignoreCase = true) }.map { it.size })
        assertEquals("按名字倒序", PreviewSort.fromKey(" NAME_DESC ").label)
        assertEquals(PreviewSort.NAME_DESC, PreviewSort.fromKey("name_desc").key)
        // 空列表安全、不改原列表
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.NAME_DESC).isEmpty())
        assertEquals(listOf("b.pdf", "A.pdf", "a.pdf", "C.pdf"), list.map { it.name })
    }

    // ---------- v1.7.12：按群聊→旧到新 ----------

    @Test
    fun v1712_groupTimeAsc_groupsThenOldToNew_unknownLast() {
        fun gm(size: Long, groupName: String, name: String, time: Long, gcode: Long) = MatchEntry(
            fileId = "id-$groupName-$name-$size-$time", name = name, folderPath = "", category = FileCategory.OTHER,
            size = size, busId = 102, uploadTimeSec = time, groupName = groupName, groupCode = gcode,
        )
        val list = listOf(
            gm(200, "B群", "b_old.pdf", 100, 200),
            gm(100, "A群", "a_old.pdf", 100, 100),
            gm(100, "A群", "a_new.pdf", 300, 100),
            gm(300, "", "empty_old.pdf", 100, 300),
            gm(100, "A群", "a_new.pdf", 400, 100),
            gm(100, "A群", "a_zero.pdf", 0, 100),
            gm(300, "", "empty_new.pdf", 50, 300),
            gm(300, "", "empty_zero.pdf", 0, 300),
        )
        val sorted = PreviewSort.sort(list, PreviewSort.GROUP_TIME_ASC)
        assertEquals(
            listOf("a_old.pdf", "a_new.pdf", "a_new.pdf", "a_zero.pdf", "b_old.pdf", "empty_new.pdf", "empty_old.pdf", "empty_zero.pdf"),
            sorted.map { it.name },
        )
        assertEquals(listOf(300L, 400L), sorted.filter { it.name == "a_new.pdf" }.map { it.uploadTimeSec })
        assertEquals("按群聊→旧到新", PreviewSort.fromKey(" GROUP_TIME_ASC ").label)
        assertEquals(PreviewSort.GROUP_TIME_ASC, PreviewSort.fromKey("group_time_asc").key)
        // 不改原列表
        assertEquals("b_old.pdf", list.first().name)
    }

    // ---------- v1.7.18：按上传者→新到旧 ----------

    @Test
    fun v1718_uploaderTimeDesc_uploaderAscThenNewestFirst_unknownAndBlankLast() {
        fun mu(id: String, uploader: String, time: Long, name: String = "$id.pdf", size: Long = 10) = MatchEntry(
            fileId = id, name = name, folderPath = "", category = FileCategory.OTHER,
            size = size, busId = 102, uploader = uploader, uploadTimeSec = time,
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
        // 上传者忽略大小写/trim 升序（alice < Bob，空上传者最后）；同上传者内上传时间降序（未知时间最后）；
        // 同时间按名字忽略大小写，同名的再按大小升序（A.pdf 10 在 A.pdf 50 前）
        assertEquals(
            listOf(
                "alice_300", "alice_100_A", "alice_100_A_small", "alice_100_b",
                "alice_unknown", "bob_old", "blank_new",
            ),
            PreviewSort.sort(list, PreviewSort.UPLOADER_TIME_DESC).map { it.fileId },
        )
        assertEquals(PreviewSort.UPLOADER_TIME_DESC, PreviewSort.fromKey(" UPLOADER_TIME_DESC ").key)
        assertEquals("按上传者→新到旧", PreviewSort.fromKey("uploader_time_desc").label)
        // 不改原列表；空列表安全
        assertEquals("bob_old", list.first().fileId)
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.UPLOADER_TIME_DESC).isEmpty())
    }

    // ---------- v1.7.19：按扩展名→新到旧 ----------

    @Test
    fun v1719_extTimeDesc_extAscThenNewestFirst_unknownAndNoExtLast() {
        fun me(id: String, name: String, t: Long, size: Long = 10) = m(name, size, t).copy(fileId = id)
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
        // 扩展名忽略大小写升序（apk < pdf < zip，无后缀最后）；同扩展名内上传时间降序（未知时间最后）；
        // 同时间按名字忽略大小写，同名的再按大小升序
        assertEquals(
            listOf(
                "apk_new", "pdf_300", "pdf_100_A", "pdf_100_A_small", "pdf_100_b",
                "pdf_unknown", "zip_old", "none_new",
            ),
            PreviewSort.sort(list, PreviewSort.EXT_TIME_DESC).map { it.fileId },
        )
        // 注意：这个测试的 m(name, size, t) 构造里同名 A.pdf 的 size 10 / 50 按大小升序 → A.pdf(10) 在 A.pdf(50) 前
        assertEquals(PreviewSort.EXT_TIME_DESC, PreviewSort.fromKey(" EXT_TIME_DESC ").key)
        assertEquals("按扩展名→新到旧", PreviewSort.fromKey("ext_time_desc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
        // 不改原列表；空列表安全
        assertEquals("zip_old", list.first().fileId)
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.EXT_TIME_DESC).isEmpty())
    }

    // ---------- v1.7.21：按扩展名→旧到新 ----------

    @Test
    fun v1721_extTimeAsc_extAscThenOldestFirst_unknownAndNoExtLast() {
        fun me(id: String, name: String, t: Long, size: Long = 10) = m(name, size, t).copy(fileId = id)
        val list = listOf(
            me("zip_old", "pack.ZIP", 100),
            me("apk_new", "app.apk", 300),
            me("pdf_unknown", "note.pdf", 0),
            me("pdf_300", "b.pdf", 300),
            me("pdf_100_b", "b.pdf", 100),
            me("pdf_100_A", "A.pdf", 100),
            me("pdf_100_A_small", "A.pdf", 100, 5),
            me("none_new", "README", 999),
        )
        // 扩展名忽略大小写升序（apk < pdf < zip，无后缀最后）；同扩展名内上传时间升序（旧到新，未知时间最后）；
        // 同时间按名字忽略大小写，同名的再按大小升序
        assertEquals(
            listOf(
                "apk_new", "pdf_100_A_small", "pdf_100_A", "pdf_100_b", "pdf_300",
                "pdf_unknown", "zip_old", "none_new",
            ),
            PreviewSort.sort(list, PreviewSort.EXT_TIME_ASC).map { it.fileId },
        )
        assertEquals(PreviewSort.EXT_TIME_ASC, PreviewSort.fromKey(" EXT_TIME_ASC ").key)
        assertEquals("按扩展名→旧到新", PreviewSort.fromKey("ext_time_asc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
        // 不改原列表；空列表安全
        assertEquals("zip_old", list.first().fileId)
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.EXT_TIME_ASC).isEmpty())
    }

    @Test
    fun v1723_typeTimeDesc_groupsByTypeOrdinalThenNewest() {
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
        // 类型顺序同下载排序：文档 → 图片 → 压缩包；同类型内新到旧、未知时间最后；同时间按名字忽略大小写
        val expected = listOf(
            "doc_tie_a", "doc_tie_b", "doc_new", "doc_old", "doc_unknown",
            "img_new", "img_old", "zip_new",
        )
        assertEquals(expected, PreviewSort.sort(list, PreviewSort.TYPE_TIME_DESC).map { it.fileId })
        assertEquals(PreviewSort.TYPE_TIME_DESC, PreviewSort.fromKey(" TYPE_TIME_DESC ").key)
        assertEquals("按类型→新到旧", PreviewSort.fromKey("type_time_desc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
    }

    @Test
    fun v1724_sizeTimeDesc_sizeDescThenNewest_unknownLast() {
        fun me(id: String, name: String, size: Long, t: Long) = m(name, size, t).copy(fileId = id)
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
        // 大小降序；同大小内上传时间降序（未知时间最后）；同时间按名字忽略大小写
        val expected = listOf(
            "s500_big",
            "s300_a", "s300_b", "s300_old", "s300_unknown",
            "s100_new", "s100_unknown",
            "s50_small",
        )
        assertEquals(expected, PreviewSort.sort(list, PreviewSort.SIZE_TIME_DESC).map { it.fileId })
        assertEquals(PreviewSort.SIZE_TIME_DESC, PreviewSort.fromKey(" SIZE_TIME_DESC ").key)
        assertEquals("按大小→新到旧", PreviewSort.fromKey("size_time_desc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
        assertEquals("s100_new", list.first().fileId) // 不改原列表
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.SIZE_TIME_DESC).isEmpty())
    }

    @Test
    fun v1725_sizeTimeAsc_sizeDescThenOldest_unknownLast() {
        fun me(id: String, name: String, size: Long, t: Long) = m(name, size, t).copy(fileId = id)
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
        // 大小降序；同大小内上传时间升序（旧到新，未知时间最后）；同时间按名字忽略大小写
        val expected = listOf(
            "s500_big",
            "s300_old", "s300_a", "s300_b", "s300_unknown",
            "s100_new", "s100_unknown",
            "s50_small",
        )
        assertEquals(expected, PreviewSort.sort(list, PreviewSort.SIZE_TIME_ASC).map { it.fileId })
        assertEquals(PreviewSort.SIZE_TIME_ASC, PreviewSort.fromKey(" SIZE_TIME_ASC ").key)
        assertEquals("按大小→旧到新", PreviewSort.fromKey("size_time_asc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.SIZE_TIME_ASC).isEmpty())
    }


    @Test
    fun v1727_uploaderTimeAsc_uploaderThenOldest_unknownLast() {
        fun me(id: String, name: String, uploader: String, t: Long, size: Long = 10) =
            m(name, size, t).copy(fileId = id, uploader = uploader)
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
        val expected = listOf(
            "alice_old", "alice_tie_a", "alice_tie_b", "alice_new", "alice_unknown",
            "bob_old", "bob_unknown",
            "empty",
        )
        assertEquals(expected, PreviewSort.sort(list, PreviewSort.UPLOADER_TIME_ASC).map { it.fileId })
        assertEquals(PreviewSort.UPLOADER_TIME_ASC, PreviewSort.fromKey(" UPLOADER_TIME_ASC ").key)
        assertEquals("按上传者→旧到新", PreviewSort.fromKey("uploader_time_asc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
        assertEquals("alice_new", list.first().fileId) // 不改原列表
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.UPLOADER_TIME_ASC).isEmpty())
    }

    @Test
    fun v1729_typeTimeAsc_categoryOrderThenOldest_unknownLast() {
        fun me(id: String, name: String, t: Long, size: Long = 10) =
            m(name, size, t).copy(fileId = id, category = FileClassifier.categoryOf(name))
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
        val expected = listOf(
            "doc_old", "doc_tie_a", "doc_tie_b", "doc_new", "doc_unknown",
            "img_old", "img_unknown",
            "v",
        )
        assertEquals(expected, PreviewSort.sort(list, PreviewSort.TYPE_TIME_ASC).map { it.fileId })
        assertEquals(PreviewSort.TYPE_TIME_ASC, PreviewSort.fromKey(" TYPE_TIME_ASC ").key)
        assertEquals("按类型→旧到新", PreviewSort.fromKey("type_time_asc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
        assertEquals("v", list.first().fileId) // 不改原列表
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.TYPE_TIME_ASC).isEmpty())
    }

    @Test
    fun v1731_weekdayTimeAsc_weekdayOrderThenOldest_unknownLast() {
        fun me(id: String, name: String, t: Long, size: Long = 10) =
            m(name, size, t).copy(fileId = id)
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
        val expected = listOf(
            "mon_old", "mon_tie_a", "mon_tie_b", "mon_new", "tue", "sun",
            "unk_a", "unk_b",
        )
        assertEquals(expected, PreviewSort.sort(list, PreviewSort.WEEKDAY_TIME_ASC).map { it.fileId })
        assertEquals(PreviewSort.WEEKDAY_TIME_ASC, PreviewSort.fromKey(" WEEKDAY_TIME_ASC ").key)
        assertEquals("按星期→旧到新", PreviewSort.fromKey("weekday_time_asc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
        assertEquals("sun", list.first().fileId) // 不改原列表
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.WEEKDAY_TIME_ASC).isEmpty())
    }

    @Test
    fun v1733_weekdayTypeAsc_weekdayOrderThenCategoryOrder() {
        fun me(id: String, name: String, t: Long, size: Long = 10) =
            m(name, size, t).copy(fileId = id)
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
        val expected = listOf(
            "mon_doc_a", "mon_doc_b", "mon_img", "tue_vid", "sun_doc", "unk_img",
        )
        assertEquals(expected, PreviewSort.sort(list, PreviewSort.WEEKDAY_TYPE_ASC).map { it.fileId })
        assertEquals(PreviewSort.WEEKDAY_TYPE_ASC, PreviewSort.fromKey(" WEEKDAY_TYPE_ASC ").key)
        assertEquals("按星期→类型", PreviewSort.fromKey("weekday_type_asc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
        assertEquals("sun_doc", list.first().fileId) // 不改原列表
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.WEEKDAY_TYPE_ASC).isEmpty())
    }



    @Test
    fun v1735_typeSizeDesc_categoryOrderThenSizeDesc_thenNewest() {
        fun me(id: String, name: String, t: Long, size: Long = 10) =
            m(name, size, t).copy(fileId = id, category = FileClassifier.categoryOf(name))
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
        val expected = listOf(
            "doc_big",
            "doc_mid_new", "doc_mid_old_tie_a", "doc_mid_old_tie_b", "doc_mid_unknown",
            "doc_small",
            "img_big",
            "vid_small",
        )
        assertEquals(expected, PreviewSort.sort(list, PreviewSort.TYPE_SIZE_DESC).map { it.fileId })
        assertEquals(PreviewSort.TYPE_SIZE_DESC, PreviewSort.fromKey(" TYPE_SIZE_DESC ").key)
        assertEquals("按类型→大到小", PreviewSort.fromKey("type_size_desc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
        assertEquals("vid_small", list.first().fileId) // 不改原列表
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.TYPE_SIZE_DESC).isEmpty())
    }

    @Test
    fun v1737_typeSizeAsc_categoryOrderThenSizeAsc_thenNewest() {
        fun me(id: String, name: String, t: Long, size: Long = 10) =
            m(name, size, t).copy(fileId = id, category = FileClassifier.categoryOf(name))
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
        val expected = listOf(
            "doc_small",
            "doc_mid_new", "doc_mid_old_tie_a", "doc_mid_old_tie_b", "doc_mid_unknown",
            "doc_big",
            "img_big",
            "vid_small",
        )
        assertEquals(expected, PreviewSort.sort(list, PreviewSort.TYPE_SIZE_ASC).map { it.fileId })
        assertEquals(PreviewSort.TYPE_SIZE_ASC, PreviewSort.fromKey(" TYPE_SIZE_ASC ").key)
        assertEquals("按类型→小到大", PreviewSort.fromKey("type_size_asc").label)
        assertEquals(32, PreviewSort.OPTIONS.size)
        assertEquals("vid_small", list.first().fileId) // 不改原列表
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.TYPE_SIZE_ASC).isEmpty())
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
        val expected = listOf("docx", "pdf-big-new", "pdf-big", "pdf-big-unknown", "pdf-small", "noext")
        assertEquals(expected, PreviewSort.sort(list, PreviewSort.EXT_SIZE_DESC).map { it.fileId })
        assertEquals(PreviewSort.EXT_SIZE_DESC, PreviewSort.fromKey(" EXT_SIZE_DESC ").key)
        assertEquals(32, PreviewSort.OPTIONS.size)
        assertTrue(PreviewSort.OPTIONS.any { it.key == "ext_size_desc" && it.label == "按扩展名→大到小" })
        assertTrue(PreviewSort.sort(emptyList(), PreviewSort.EXT_SIZE_DESC).isEmpty())
        // NFKC 开关：全角 ．ＰＤＦ 开启后按 pdf 排序
        val fw = listOf(
            MatchEntry(fileId = "fw", name = "报告．ＰＤＦ", folderPath = "", category = FileCategory.DOC, size = 1, busId = 102),
            MatchEntry(fileId = "png", name = "a.png", folderPath = "", category = FileCategory.IMAGE, size = 1, busId = 102),
        )
        assertEquals(listOf("png", "fw"), PreviewSort.sort(fw, PreviewSort.EXT_SIZE_DESC, nfkc = false).map { it.fileId })
        assertEquals(listOf("fw", "png"), PreviewSort.sort(fw, PreviewSort.EXT_SIZE_DESC, nfkc = true).map { it.fileId })
    }
}
