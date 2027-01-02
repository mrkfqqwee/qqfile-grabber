package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanConfigTest {

    private fun entry(
        name: String,
        size: Long = 100,
        uploadTimeSec: Long = 1_700_000_000L,
        uploader: String = "u",
        downloadTimes: Int = 0,
        deadTime: Int = 0,
        md5: String = "",
    ) = FileEntry(
        fileId = "fid-" + name,
        name = name,
        folderId = "/",
        size = size,
        busId = 102,
        uploader = uploader,
        uploadTimeSec = uploadTimeSec,
        md5 = md5,
        downloadTimes = downloadTimes,
        deadTime = deadTime,
    )

    private val now = 1_700_000_000L
    private val default = ScanConfig()

    @Test
    fun defaultConfig_matchesKnownCategories() {
        assertTrue(default.matches(entry("a.pdf"), now))
        assertTrue(default.matches(entry("a.mp4"), now))
        assertTrue(default.matches(entry("a.apk"), now))
        assertTrue(default.matches(entry("a.sai"), now)) // 默认勾选全部类型，OTHER 也在内
    }

    @Test
    fun typesFilter_onlySelectedCategories() {
        val cfg = ScanConfig(types = setOf(FileCategory.DOC, FileCategory.IMAGE))
        assertTrue(cfg.matches(entry("a.pdf"), now))
        assertTrue(cfg.matches(entry("a.png"), now))
        assertFalse(cfg.matches(entry("a.mp4"), now))
        assertFalse(cfg.matches(entry("a.apk"), now))
    }

    @Test
    fun customExts_workEvenIfCategoryNotSelected() {
        val cfg = ScanConfig(
            types = setOf(FileCategory.DOC),
            customExts = ScanConfig.parseCustomExts("sai, .BLEND，psd"),
        )
        assertEquals(setOf("sai", "blend", "psd"), cfg.customExts)
        assertTrue(cfg.matches(entry("画画.sai"), now))
        assertTrue(cfg.matches(entry("模型.BLEND"), now)) // 忽略大小写
        assertFalse(cfg.matches(entry("视频.mp4"), now))
    }

    @Test
    fun keyword_and_excludeKeyword_areCaseInsensitive() {
        val cfg = ScanConfig(keyword = "数学", excludeKeyword = "答案")
        assertTrue(cfg.matches(entry("数学作业.pdf"), now))
        assertFalse(cfg.matches(entry("数学作业答案.pdf"), now))
        assertFalse(cfg.matches(entry("语文作业.pdf"), now))

        val en = ScanConfig(keyword = "Report")
        assertTrue(en.matches(entry("annual REPORT 2024.pdf"), now))
    }

    @Test
    fun sizeRange_isInclusiveAndOpenEnded() {
        val cfg = ScanConfig(minSizeBytes = 100, maxSizeBytes = 200)
        assertTrue(cfg.matches(entry("a.pdf", size = 100), now))
        assertTrue(cfg.matches(entry("a.pdf", size = 200), now))
        assertFalse(cfg.matches(entry("a.pdf", size = 99), now))
        assertFalse(cfg.matches(entry("a.pdf", size = 201), now))
        assertTrue(ScanConfig(maxSizeBytes = 0).matches(entry("a.pdf", size = 10_000_000), now))
        assertTrue(ScanConfig(minSizeBytes = 0).matches(entry("a.pdf", size = 0), now))
    }

    @Test
    fun afterDays_filtersOldUploadsButIgnoresUnknownTime() {
        val cfg = ScanConfig(afterDays = 7)
        assertTrue(cfg.matches(entry("new.pdf", uploadTimeSec = now - 3 * 86400L), now))
        assertFalse(cfg.matches(entry("old.pdf", uploadTimeSec = now - 30 * 86400L), now))
        assertTrue(cfg.matches(entry("unknown.pdf", uploadTimeSec = 0L), now))
    }

    @Test
    fun parseCustomExts_dedupesAndSanitizes() {
        assertEquals(emptySet<String>(), ScanConfig.parseCustomExts(null))
        assertEquals(emptySet<String>(), ScanConfig.parseCustomExts("  "))
        assertEquals(
            setOf("sai", "blend", "psd"),
            ScanConfig.parseCustomExts("SAI .blend;; psd\n sai"),
        )
        assertEquals(setOf("a-b", "c_d"), ScanConfig.parseCustomExts("a-b,c_d"))
        assertTrue(ScanConfig.parseCustomExts("bad/ext").isEmpty())
    }

    // ---------- v1.0.2 自定义后缀 / 自定义名称 增强 ----------

    @Test
    fun suffix_matchesNameEndingAndBaseNameNotJustExtension() {
        val cfg = ScanConfig(types = emptySet(), customExts = setOf("sai", "_v2", "psd"))
        assertTrue(cfg.matches(entry("画画.sai"), now))
        assertTrue(cfg.matches(entry("报告_v2.pdf"), now))   // 去掉扩展名后的名字以 _v2 结尾
        assertTrue(cfg.matches(entry("报告_v2"), now))       // 整个文件名以 _v2 结尾
        assertTrue(cfg.matches(entry("design.PSD"), now))    // 扩展名完全相等
        assertTrue(!cfg.matches(entry("报告_v3.pdf"), now))
        assertTrue(!cfg.matches(entry("视频.mp4"), now))
    }

    @Test
    fun keyword_multipleTokens_matchAny() {
        val cfg = ScanConfig(keyword = "数学，英语 讲义")
        assertEquals(listOf("数学", "英语", "讲义"), cfg.keywordTokens())
        assertTrue(cfg.matches(entry("数学作业.pdf"), now))
        assertTrue(cfg.matches(entry("英语听力.mp3"), now))
        assertTrue(cfg.matches(entry("期末讲义.docx"), now))
        assertFalse(cfg.matches(entry("物理实验.pdf"), now))
    }

    @Test
    fun exclude_multipleTokens_excludeAny() {
        val cfg = ScanConfig(keyword = "答案", excludeKeyword = "草稿 旧版,备份")
        assertTrue(cfg.matches(entry("数学答案.pdf"), now))
        assertFalse(cfg.matches(entry("数学答案_草稿.pdf"), now))
        assertFalse(cfg.matches(entry("数学答案旧版.pdf"), now))
        assertFalse(cfg.matches(entry("数学答案备份.pdf"), now))
    }

    @Test
    fun noTypesAndNoCustomExts_meansAnyType_keywordOnlySearch() {
        // 只填自定义名称、类型全不选、后缀留空 → 不限类型，任何文件只要名字命中就算
        val cfg = ScanConfig(types = emptySet(), customExts = emptySet(), keyword = "roblox")
        assertTrue(cfg.matches(entry("roblox脚本合集.zip"), now))
        assertTrue(cfg.matches(entry("Roblox动画.mp4"), now))
        assertFalse(cfg.matches(entry("数学作业.pdf"), now))
        // 类型全不选 + 关键词留空 + 后缀留空 → 全部通过（不限类型也不限名称）
        val all = ScanConfig(types = emptySet())
        assertTrue(all.matches(entry("任意文件.xyz"), now))
    }

    @Test
    fun keywordOnly_withSuffix_requiresSuffix() {
        // 类型全不选但填了后缀：仍然只按后缀过滤，不会因为没勾类型就变成不限
        val cfg = ScanConfig(types = emptySet(), customExts = setOf("apk"), keyword = "roblox")
        assertTrue(cfg.matches(entry("roblox助手.apk"), now))
        assertFalse(cfg.matches(entry("roblox视频.mp4"), now))
    }

    @Test
    fun splitTokens_handlesAllSeparators() {
        assertEquals(listOf("a", "b", "c"), ScanConfig.splitTokens("A, b，c、 ; a"))
        assertEquals(emptyList<String>(), ScanConfig.splitTokens("  "))
        assertEquals(emptyList<String>(), ScanConfig.splitTokens(null))
        assertEquals(listOf("roblox", "脚本"), ScanConfig.splitTokens("roblox 脚本"))
    }

    // v1.7.13：只有分隔符的关键词/排除词拆不出词条（界面校验据此拦截，不再静默忽略）
    @Test
    fun splitTokens_delimiterOnlyHasNoTokens() {
        assertEquals(emptyList<String>(), ScanConfig.splitTokens(",,，、;;；"))
        assertEquals(emptyList<String>(), ScanConfig.splitTokens(" \t\n\u3000,，、;；"))
        assertEquals(listOf("数学", "期末"), ScanConfig.splitTokens("，数学、;;期末；"))
    }

    @Test
    fun parseCustomExts_allowsChineseAndUnderscoreSuffix() {
        assertEquals(setOf("_v2", "合集", "2024"), ScanConfig.parseCustomExts("_v2，合集 2024"))
        assertTrue(ScanConfig.parseCustomExts("a\\b:c*").isEmpty())
    }

    // ---------- v1.0.3 空白后缀（无后缀文件） ----------

    @Test
    fun noExt_matchesOnlyFilesWithoutExtension() {
        val cfg = ScanConfig(types = emptySet(), noExt = true)
        assertTrue(cfg.matches(entry("README"), now))
        assertTrue(cfg.matches(entry("Makefile"), now))
        assertTrue(cfg.matches(entry("报告"), now))
        assertTrue(cfg.matches(entry("roblox脚本"), now))
        assertTrue(!cfg.matches(entry("a.pdf"), now))
        assertTrue(!cfg.matches(entry("a.sai"), now))
        assertTrue(!cfg.matches(entry("图.PNG"), now))
    }

    @Test
    fun noExt_treatsHiddenFileAndTrailingDotAsBlankExtension() {
        val cfg = ScanConfig(types = emptySet(), noExt = true)
        assertTrue(cfg.matches(entry(".gitignore"), now))   // 隐藏文件没有扩展名
        assertTrue(cfg.matches(entry("名字."), now))         // 点结尾 = 空扩展名
        assertTrue(!cfg.matches(entry("a.b.pdf"), now))
    }

    @Test
    fun noExt_withKeyword_filtersNoExtFilesByName() {
        val cfg = ScanConfig(types = emptySet(), noExt = true, keyword = "roblox")
        assertTrue(cfg.matches(entry("roblox脚本"), now))
        assertTrue(!cfg.matches(entry("roblox脚本.zip"), now))  // 有后缀，不算空白后缀
        assertTrue(!cfg.matches(entry("数学作业"), now))
    }

    @Test
    fun noExt_withTypes_keepsTypeFilterAndAddsNoExtFiles() {
        // 勾了类型 + 空白后缀：类型命中的文件照常通过，无后缀文件也通过
        val cfg = ScanConfig(types = setOf(FileCategory.DOC), noExt = true)
        assertTrue(cfg.matches(entry("讲义.pdf"), now))   // DOC 类型
        assertTrue(cfg.matches(entry("README"), now))     // 空白后缀
        assertTrue(!cfg.matches(entry("视频.mp4"), now))  // 既非 DOC 也非无后缀
    }

    @Test
    fun noExt_tokenInCustomExtsBox_isRecognized() {
        // 后缀框里写「无后缀」/「(空)」等，等价于勾空白后缀，且不会当普通后缀拿去比对
        assertTrue(ScanConfig.wantsNoExt("无后缀"))
        assertTrue(ScanConfig.wantsNoExt("sai, 无后缀"))
        assertTrue(ScanConfig.wantsNoExt("(空)"))
        assertTrue(ScanConfig.wantsNoExt("（空）"))
        assertTrue(!ScanConfig.wantsNoExt("sai"))
        assertTrue(!ScanConfig.wantsNoExt(null))
        assertEquals(setOf("sai"), ScanConfig.parseCustomExts("sai, 无后缀"))
        assertEquals(emptySet<String>(), ScanConfig.parseCustomExts("无后缀"))
    }

    @Test
    fun noExt_offByDefault_keepsOldBehavior() {
        // 默认 noExt=false：无后缀文件归 OTHER，勾了其他大类时照常命中；不勾类型仍和以前一样按关键词搜
        val cfg = ScanConfig(keyword = "README")
        assertTrue(cfg.matches(entry("README"), now))
        val docOnly = ScanConfig(types = setOf(FileCategory.DOC))
        assertTrue(!docOnly.matches(entry("README"), now))
        val otherOnly = ScanConfig(types = setOf(FileCategory.OTHER))
        assertTrue(otherOnly.matches(entry("README"), now))
    }

    // ---------- v1.0.6 延伸筛选：排除后缀 / 路径关键词 / 上传者关键词 ----------

    @Test
    fun excludeExts_excludesBySuffixOrExtension_caseInsensitive() {
        val cfg = ScanConfig(excludeExts = setOf("png", "zip", "_tmp"))
        assertFalse(cfg.matches(entry("图.png"), now))
        assertFalse(cfg.matches(entry("图.PNG"), now))
        assertFalse(cfg.matches(entry("包.zip"), now))
        assertFalse(cfg.matches(entry("报告_tmp.pdf"), now))   // 去掉扩展名后的名字结尾命中 _tmp
        assertTrue(cfg.matches(entry("讲义.pdf"), now))
        assertTrue(cfg.matches(entry("视频.mp4"), now))
    }

    @Test
    fun excludeExts_beatsInclude_whateverTypesSay() {
        // 自定义后缀放行 sai，但排除后缀也写了 sai → 排除优先
        val cfg = ScanConfig(types = emptySet(), customExts = setOf("sai"), excludeExts = setOf("sai"))
        assertFalse(cfg.matches(entry("画.sai"), now))
        val cfg2 = ScanConfig(types = FileCategory.values().toSet(), excludeExts = setOf("exe"))
        assertFalse(cfg2.matches(entry("工具.exe"), now))
        assertTrue(cfg2.matches(entry("工具.zip"), now))
    }

    @Test
    fun pathKeyword_matchesFolderPath_anyToken_rootNeverMatches() {
        val cfg = ScanConfig(pathKeyword = "资料 2024")
        assertTrue(cfg.matches(entry("a.pdf"), now, "/资料/高数"))
        assertTrue(cfg.matches(entry("b.pdf"), now, "/2024计划"))
        assertTrue(cfg.matches(entry("c.pdf"), now, "/资料/2024/子目录"))
        assertFalse(cfg.matches(entry("d.pdf"), now, "/图片"))
        assertFalse(cfg.matches(entry("e.pdf"), now, ""))       // 根目录（空路径）不算命中
        assertFalse(cfg.matches(entry("f.pdf"), now))            // 不传路径 = 根目录
        // 路径关键词留空 = 不限
        assertTrue(ScanConfig(pathKeyword = "  ").matches(entry("g.pdf"), now, ""))
    }

    @Test
    fun uploaderKeyword_matchesUploaderName_anyToken() {
        val cfg = ScanConfig(uploaderKeyword = "张三 王五")
        assertTrue(cfg.matches(entry("a.pdf", uploader = "张三"), now))
        assertTrue(cfg.matches(entry("b.pdf", uploader = "王五(管理员)"), now))
        assertFalse(cfg.matches(entry("c.pdf", uploader = "李四"), now))
        assertFalse(cfg.matches(entry("d.pdf", uploader = ""), now))
        // 留空 = 不限
        assertTrue(ScanConfig().matches(entry("e.pdf", uploader = ""), now))
    }

    @Test
    fun pathAndUploader_combineWithOtherFilters() {
        val cfg = ScanConfig(keyword = "讲义", pathKeyword = "资料", uploaderKeyword = "张三")
        assertTrue(cfg.matches(entry("讲义.pdf", uploader = "张三"), now, "/资料/高数"))
        assertFalse(cfg.matches(entry("讲义.pdf", uploader = "李四"), now, "/资料/高数"))
        assertFalse(cfg.matches(entry("讲义.pdf", uploader = "张三"), now, "/图片"))
        assertFalse(cfg.matches(entry("试卷.pdf", uploader = "张三"), now, "/资料/高数"))
    }

    // ---------- v1.0.8：排除上传者 / 排除路径 ----------

    @Test
    fun excludeUploaderKeyword_excludesMatchingUploader_anyToken() {
        val cfg = ScanConfig(excludeUploaderKeyword = "李四 广告")
        assertFalse(cfg.matches(entry("a.pdf", uploader = "李四"), now))
        assertFalse(cfg.matches(entry("b.pdf", uploader = "小广告号"), now))
        assertTrue(cfg.matches(entry("c.pdf", uploader = "张三"), now))
        assertTrue(cfg.matches(entry("d.pdf", uploader = ""), now))
        // 排除上传者和上传者关键词同时用：先要命中白名单，再被黑名单踢掉
        val both = ScanConfig(uploaderKeyword = "张", excludeUploaderKeyword = "三")
        assertFalse(both.matches(entry("e.pdf", uploader = "张三"), now))
        assertTrue(both.matches(entry("f.pdf", uploader = "张大"), now))
        assertFalse(both.matches(entry("g.pdf", uploader = "李四"), now))
    }

    @Test
    fun excludePathKeyword_excludesMatchingFolders_rootSafe() {
        val cfg = ScanConfig(excludePathKeyword = "旧版 备份")
        assertFalse(cfg.matches(entry("a.pdf"), now, "/旧版资料"))
        assertFalse(cfg.matches(entry("b.pdf"), now, "/课程/备份/2024"))
        assertTrue(cfg.matches(entry("c.pdf"), now, "/课程/新课"))
        assertTrue(cfg.matches(entry("d.pdf"), now, ""))      // 根目录不命中排除词
        // 路径关键词 + 排除路径：先包含，再排除
        val both = ScanConfig(pathKeyword = "课程", excludePathKeyword = "备份")
        assertTrue(both.matches(entry("e.pdf"), now, "/课程/正课"))
        assertFalse(both.matches(entry("f.pdf"), now, "/课程/备份"))
        assertFalse(both.matches(entry("g.pdf"), now, "/其他"))
        // 留空 = 不排除
        assertTrue(ScanConfig(excludePathKeyword = " ").matches(entry("h.pdf"), now, "/旧版"))
    }

    // ---------- v1.0.9：类型全不选 = 不限类型，可只靠路径/上传者关键词筛 ----------

    @Test
    fun emptyTypes_withPathOrUploaderKeyword_filtersWithoutTypeLimit() {
        val byPath = ScanConfig(types = emptySet(), pathKeyword = "资料")
        assertTrue(byPath.matches(entry("任意后缀.xyz"), now, folderPath = "/资料/高数"))
        assertFalse(byPath.matches(entry("a.pdf"), now, folderPath = "/其他"))
        assertFalse(byPath.matches(entry("a.pdf"), now, folderPath = ""))

        val byUploader = ScanConfig(types = emptySet(), uploaderKeyword = "张三")
        assertTrue(byUploader.matches(entry("a.xyz", uploader = "张三(管理员)"), now))
        assertFalse(byUploader.matches(entry("a.pdf", uploader = "李四"), now))
    }

    // ---------- v1.1.0：关键词通配符 * ? ----------

    @Test
    fun wildcard_keywordStarQuestion_andPlainTokensStillContains() {
        val cfg = ScanConfig(keyword = "*答案* 第?课*", wildcard = true)
        assertTrue(cfg.matches(entry("2024高数答案.pdf"), now))
        assertTrue(cfg.matches(entry("答案.pdf"), now))
        assertTrue(cfg.matches(entry("第3课-函数.mp4"), now))
        assertFalse(cfg.matches(entry("第10课-函数.mp4"), now))
        assertFalse(cfg.matches(entry("高数讲义.pdf"), now))
        // 不带通配符的词仍按包含匹配
        val plain = ScanConfig(keyword = "讲义", wildcard = true)
        assertTrue(plain.matches(entry("高数讲义.pdf"), now))
        assertFalse(plain.matches(entry("高数答案.pdf"), now))
        // 后缀通配：*.pdf
        val pdf = ScanConfig(keyword = "*.pdf", wildcard = true)
        assertTrue(pdf.matches(entry("a.pdf"), now))
        assertFalse(pdf.matches(entry("a.docx"), now))
    }

    @Test
    fun wildcard_off_treatsStarAndQuestionAsLiteralChars() {
        // 没开通配符：* 和 ? 就是普通字符，按包含匹配（和 v1.0.9 一样）
        val cfg = ScanConfig(keyword = "*答案*", wildcard = false)
        assertTrue(cfg.matches(entry("a*答案*b.pdf"), now))
        assertFalse(cfg.matches(entry("答案.pdf"), now))
    }

    @Test
    fun wildcard_appliesToExcludeKeywordToo() {
        val cfg = ScanConfig(excludeKeyword = "*.tmp 草稿?", wildcard = true)
        assertFalse(cfg.matches(entry("缓存.tmp"), now))
        assertFalse(cfg.matches(entry("草稿1"), now))      // 整名通配符：草稿 + 任意 1 个字符
        assertTrue(cfg.matches(entry("正式.pdf"), now))
        // 排除词不依赖 keyword 是否填了通配符：没填 keyword 也会生效
        assertTrue(cfg.matches(entry("草稿10.pdf"), now))
    }

    // ---------- v1.1.0：关键词全部命中（AND） ----------

    @Test
    fun keywordAll_requiresEveryToken_defaultAnyStillWorks() {
        val and = ScanConfig(keyword = "数学 答案", keywordAll = true)
        assertTrue(and.matches(entry("数学答案.pdf"), now))
        assertTrue(and.matches(entry("2024数学期末答案.pdf"), now))
        assertFalse(and.matches(entry("数学讲义.pdf"), now))
        assertFalse(and.matches(entry("英语答案.pdf"), now))
        // 默认（关闭）= 任意一个命中即可
        val any = ScanConfig(keyword = "数学 答案", keywordAll = false)
        assertTrue(any.matches(entry("数学讲义.pdf"), now))
        assertTrue(any.matches(entry("英语答案.pdf"), now))
        assertFalse(any.matches(entry("物理课本.pdf"), now))
        // 只有一个词时两种模式等价；关键词为空时不限
        val one = ScanConfig(keyword = "讲义", keywordAll = true)
        assertTrue(one.matches(entry("高数讲义.pdf"), now))
        assertFalse(one.matches(entry("高数课本.pdf"), now))
        assertTrue(ScanConfig(keyword = "  ", keywordAll = true).matches(entry("任意.pdf"), now))
    }

    @Test
    fun keywordAll_combinedWithWildcard() {
        val cfg = ScanConfig(keyword = "*数学* *第?章*", keywordAll = true, wildcard = true)
        assertTrue(cfg.matches(entry("数学第3章.pdf"), now))
        assertFalse(cfg.matches(entry("数学第10章.pdf"), now))
        assertFalse(cfg.matches(entry("第3章.pdf"), now))
    }

    // ---------- v1.1.0：只抓 N 天前的旧文件 ----------

    @Test
    fun olderThanDays_keepsOnlyOldFiles_missingTimePasses_zeroUnlimited() {
        val day = 86400L
        val old = entry("旧.pdf", uploadTimeSec = now - 40 * day)
        val recent = entry("新.pdf", uploadTimeSec = now - 10 * day)
        val noTime = entry("无时间.pdf", uploadTimeSec = 0)
        val cfg = ScanConfig(olderThanDays = 30)
        assertTrue(cfg.matches(old, now))
        assertFalse(cfg.matches(recent, now))
        assertTrue(cfg.matches(noTime, now)) // 上传时间缺失不过滤
        // 边界：刚好 30 天整不算「早于 30 天」
        assertFalse(cfg.matches(entry("边界.pdf", uploadTimeSec = now - 30 * day), now))
        // 0 = 不限
        val off = ScanConfig(olderThanDays = 0)
        assertTrue(off.matches(old, now))
        assertTrue(off.matches(recent, now))
    }

    @Test
    fun olderThanDays_combinesWithAfterDays() {
        val day = 86400L
        // 最近 5 天内 + 早于 10 天 → 两头不可能同时满足 → 什么都不命中
        val cfg = ScanConfig(afterDays = 5, olderThanDays = 10)
        assertFalse(cfg.matches(entry("3天前.pdf", uploadTimeSec = now - 3 * day), now))
        assertFalse(cfg.matches(entry("20天前.pdf", uploadTimeSec = now - 20 * day), now))
        // 最近 30 天内 + 早于 10 天 → 10~30 天之间的命中
        val range = ScanConfig(afterDays = 30, olderThanDays = 10)
        assertTrue(range.matches(entry("20天前.pdf", uploadTimeSec = now - 20 * day), now))
        assertFalse(range.matches(entry("5天前.pdf", uploadTimeSec = now - 5 * day), now))
        assertFalse(range.matches(entry("40天前.pdf", uploadTimeSec = now - 40 * day), now))
    }

    // ---------- v1.1.0：新增字段默认值（保证老行为不变） ----------

    @Test
    fun v110Fields_defaultValues_keepOldBehaviour() {
        val cfg = ScanConfig()
        assertFalse(cfg.wildcard)
        assertFalse(cfg.keywordAll)
        assertEquals(0, cfg.olderThanDays)
        assertEquals(DirLayout.CATEGORY.key, cfg.dirLayout)
        assertFalse(cfg.forceRedownload)
    }

    // ---------- v1.2.0：跳过 0 字节空文件 / 跳过目录 ----------

    @Test
    fun skipEmpty_filtersZeroByteFiles() {
        val zero = entry("占位.pdf", size = 0)
        val normal = entry("正常.pdf", size = 10)
        // 默认关：空文件照旧命中
        assertTrue(ScanConfig().matches(zero, now))
        val on = ScanConfig(skipEmpty = true)
        assertFalse(on.matches(zero, now))
        assertTrue(on.matches(normal, now))
        // 负数体积（异常数据）也算空文件
        assertFalse(on.matches(entry("坏.pdf", size = -1), now))
    }

    @Test
    fun pruneKeywords_isPrunedFolder_ignoresRootAndCase() {
        val cfg = ScanConfig(pruneKeywords = "备份, 旧版Old")
        // 根目录永不命中，否则整个群都剪没了
        assertFalse(cfg.isPrunedFolder(""))
        assertTrue(cfg.isPrunedFolder("/备份"))
        assertTrue(cfg.isPrunedFolder("/资料/备份/2024"))
        assertTrue(cfg.isPrunedFolder("/资料/旧版OLD")) // 不分大小写
        assertFalse(cfg.isPrunedFolder("/资料"))
        assertFalse(ScanConfig().isPrunedFolder("/备份"))
        // 逗号/空格/全角逗号拆词、小写、去重
        assertEquals(listOf("a", "b"), ScanConfig(pruneKeywords = "A，b a").pruneTokens())
    }

    @Test
    fun v120Fields_defaultValues_keepOldBehaviour() {
        val cfg = ScanConfig()
        assertEquals("", cfg.pruneKeywords)
        assertFalse(cfg.skipEmpty)
        assertFalse(cfg.onlyNew)
        assertEquals(0, cfg.autoRetry)
        assertEquals(0, cfg.speedLimitKbps)
        assertTrue(cfg.pruneTokens().isEmpty())
    }

    @Test
    fun v130Fields_defaultToUnlimited() {
        val cfg = ScanConfig()
        assertEquals(0, cfg.maxDepth)
        assertEquals(0, cfg.maxScanSeconds)
    }

    @Test
    fun v132Fields_defaultOffAndEmpty() {
        val cfg = ScanConfig()
        assertFalse(cfg.autoExportFailures)
        assertEquals("", cfg.filePrefix)
        val on = ScanConfig(autoExportFailures = true, filePrefix = "{群名}_")
        assertTrue(on.autoExportFailures)
        assertEquals("{群名}_", on.filePrefix)
    }

    // ---------- v1.3.4：名称匹配方式 / 上传日期区间 / 新字段默认值 ----------

    @Test
    fun keywordMode_prefixSuffixExact_onKeywordAndExclude() {
        val prefix = ScanConfig(keyword = "第", keywordMode = NameMatchMode.PREFIX.key)
        assertTrue(prefix.matches(entry("第一课.pdf"), now))
        assertFalse(prefix.matches(entry("我的第一课.pdf"), now))
        assertEquals("开头", NameMatchMode.labelOf("prefix"))

        val suffix = ScanConfig(keyword = "答案", keywordMode = NameMatchMode.SUFFIX.key)
        assertTrue(suffix.matches(entry("数学答案.pdf"), now))
        assertFalse(suffix.matches(entry("答案在开头.pdf"), now))
        // 排除词同样按 suffix 匹配：只有以「旧版」结尾的才被排除
        val exSuffix = ScanConfig(keywordMode = NameMatchMode.SUFFIX.key, excludeKeyword = "旧版")
        assertFalse(exSuffix.matches(entry("资料旧版"), now))
        assertTrue(exSuffix.matches(entry("旧版资料.pdf"), now))
        assertFalse(exSuffix.matches(entry("旧版资料旧版.pdf"), now))

        val exact = ScanConfig(keyword = "README", keywordMode = "exact")
        assertTrue(exact.matches(entry("README"), now))
        assertFalse(exact.matches(entry("README2"), now))
        assertFalse(exact.matches(entry("my README"), now))

        // 不认识的 key 退回 includes（contains）老行为
        val bogus = ScanConfig(keyword = "readme", keywordMode = "bogus")
        assertTrue(bogus.matches(entry("my README.pdf"), now))
        // 通配符优先于匹配方式：exact + wildcard 下 a* 仍能命中 abc
        val wc = ScanConfig(keyword = "a*", keywordMode = NameMatchMode.EXACT.key, wildcard = true)
        assertTrue(wc.matches(entry("abc.pdf"), now))
        assertFalse(wc.matches(entry("zabc.pdf"), now))
        assertEquals(NameMatchMode.CONTAINS, NameMatchMode.fromKey(null))
        // v1.3.5：JSON 里带首尾空格的 key 也能认
        assertEquals(NameMatchMode.PREFIX, NameMatchMode.fromKey(" prefix "))
        assertTrue(NameMatchMode.KEYS.containsAll(listOf("contains", "prefix", "suffix", "exact")))
    }

    @Test
    fun dateRange_inclusiveBounds_andInvalidDatesIgnored() {
        val start = Formats.dateStartSec("2026-09-01")!!
        val end = Formats.dateEndSec("2026-09-01")!!
        val cfg = ScanConfig(afterDate = "2026-09-01", beforeDate = "2026-09-01")
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = start), now))
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = end), now))
        assertFalse(cfg.matches(entry("a.pdf", uploadTimeSec = start - 1), now))
        assertFalse(cfg.matches(entry("a.pdf", uploadTimeSec = end + 1), now))
        // 只填开始 / 只填结束
        assertTrue(ScanConfig(afterDate = "2026-09-01").matches(entry("a.pdf", uploadTimeSec = end + 3600), now))
        assertFalse(ScanConfig(beforeDate = "2026-08-31").matches(entry("a.pdf", uploadTimeSec = start), now))
        // 格式不对按不限制处理；上传时间缺失（0）也不滤掉
        assertTrue(ScanConfig(afterDate = "2026-99-99", beforeDate = "bad").matches(entry("a.pdf", uploadTimeSec = 123), now))
        assertTrue(ScanConfig(afterDate = "2026-09-01", beforeDate = "2026-09-01").matches(entry("a.pdf", uploadTimeSec = 0), now))
    }

    @Test
    fun v134Fields_defaultValues() {
        val cfg = ScanConfig()
        assertEquals("", cfg.dirTemplate)
        assertEquals(0, cfg.perGroupLimit)
        assertFalse(cfg.verifyMd5)
        assertEquals(NameMatchMode.CONTAINS.key, cfg.keywordMode)
        assertEquals(DedupeKeep.FIRST.key, cfg.dedupeKeep)
        assertEquals("", cfg.afterDate)
        assertEquals("", cfg.beforeDate)
    }

    // ---------- v1.4.0 新增 ----------

    @Test
    fun minDownloadTimes_filtersHotFiles() {
        val cfg = ScanConfig(minDownloadTimes = 5)
        assertTrue(cfg.matches(entry("hot.pdf", downloadTimes = 5), now))
        assertTrue(cfg.matches(entry("hot.pdf", downloadTimes = 100), now))
        assertFalse(cfg.matches(entry("cold.pdf", downloadTimes = 4), now))
        assertFalse(cfg.matches(entry("zero.pdf", downloadTimes = 0), now))
        // 0 = 不限
        assertTrue(ScanConfig().matches(entry("zero.pdf", downloadTimes = 0), now))
        assertTrue(ScanConfig(minDownloadTimes = 0).matches(entry("zero.pdf", downloadTimes = 0), now))
    }

    @Test
    fun skipDead_excludesDeadEntries() {
        val dead = entry("dead.pdf", deadTime = 1700000001)
        val live = entry("live.pdf", deadTime = 0)
        assertTrue(ScanConfig().matches(dead, now)) // 默认不跳过
        assertFalse(ScanConfig(skipDead = true).matches(dead, now))
        assertTrue(ScanConfig(skipDead = true).matches(live, now))
    }

    @Test
    fun nfkc_normalizesFullWidthNamePathUploaderAndTokens() {
        val fullName = entry("Ｒｅｐｏｒｔ２０２４．ＰＤＦ", uploader = "张Ａ")
        // 默认关：全角字符和半角关键词 / 类型都对不上
        assertFalse(ScanConfig(keyword = "report").matches(fullName, now))
        assertFalse(ScanConfig(types = setOf(FileCategory.DOC)).matches(fullName, now))
        // 开启后：全角文件名 → 半角，关键词 / 类型 / 全角逗号分词 / 上传者都能匹配
        val cfg = ScanConfig(keyword = "report", types = setOf(FileCategory.DOC), nfkc = true)
        assertTrue(cfg.matches(fullName, now))
        // 全角后缀写法 ＰＤＦ / ｐｄｆ 在 NFKC 下等同 pdf
        assertTrue(ScanConfig(types = emptySet(), customExts = setOf("ＰＤＦ"), nfkc = true).matches(fullName, now))
        assertFalse(ScanConfig(types = emptySet(), customExts = setOf("ＰＤＦ"), nfkc = false).matches(fullName, now))
        assertTrue(ScanConfig(keyword = "数学，英语", nfkc = true).matches(entry("数学作业.pdf"), now))
        assertTrue(ScanConfig(uploaderKeyword = "张a", nfkc = true).matches(fullName, now))
        assertFalse(ScanConfig(uploaderKeyword = "张a", nfkc = false).matches(fullName, now))
        // 路径里的全角斜杠 / 全角数字：NFKC 后当半角看
        val pcfg = ScanConfig(pathKeyword = "2024", nfkc = true)
        assertTrue(pcfg.matches(entry("a.pdf"), now, folderPath = "资料／２０２４"))
        assertFalse(ScanConfig(pathKeyword = "2024", nfkc = false).matches(entry("a.pdf"), now, folderPath = "资料／２０２４"))
        // 剪枝目录同样受益
        assertTrue(ScanConfig(pruneKeywords = "old", nfkc = true).isPrunedFolder("备份／ＯＬＤ"))
        assertFalse(ScanConfig(pruneKeywords = "old", nfkc = false).isPrunedFolder("备份／ＯＬＤ"))
    }

    @Test
    fun v140Fields_defaultValues() {
        val cfg = ScanConfig()
        assertEquals("", cfg.fileNameTemplate)
        assertEquals(0, cfg.minDownloadTimes)
        assertFalse(cfg.skipDead)
        assertFalse(cfg.nfkc)
        assertEquals(0L, cfg.perGroupMaxBytes)
        assertFalse(cfg.wifiOnly)
        assertFalse(cfg.chargeOnly)
    }

    @Test
    fun fullWidthSpaceSplitsTokensCustomExtsAndNoExtToken() {
        // v1.4.1 修复：全角空格 U+3000 也当分隔符
        assertEquals(setOf("pdf", "txt"), ScanConfig.parseCustomExts("pdf\u3000txt"))
        val fullExts = ScanConfig.parseCustomExts("ＰＤＦ\u3000ＴＸＴ")
        assertEquals(2, fullExts.size)
        val cfg = ScanConfig(types = emptySet(), customExts = fullExts, nfkc = true)
        assertTrue(cfg.matches(entry("a.pdf"), now))
        assertTrue(cfg.matches(entry("b.txt"), now))
        assertFalse(cfg.matches(entry("c.doc"), now))
        // 全角空格 + 空白后缀词也能拆开识别
        assertTrue(ScanConfig.wantsNoExt("PDF\u3000（空）"))
        assertEquals(setOf("pdf"), ScanConfig.parseCustomExts("PDF\u3000（空）"))
        // 关键词 / 排除词同样按全角空格分词
        assertTrue(ScanConfig(keyword = "数学\u3000英语").matches(entry("英语作业.pdf"), now))
        assertFalse(ScanConfig(excludeKeyword = "旧版\u3000备份").matches(entry("旧版资料.pdf"), now))
        assertTrue(ScanConfig(excludeKeyword = "旧版\u3000备份").matches(entry("新资料.pdf"), now))
    }

    // ---------- v1.4.2 新增 ----------

    @Test
    fun maxDownloadTimes_upperBoundInclusive_andCombinesWithMin() {
        val cfg = ScanConfig(maxDownloadTimes = 10)
        assertTrue(cfg.matches(entry("a.pdf", downloadTimes = 0), now))
        assertTrue(cfg.matches(entry("a.pdf", downloadTimes = 10), now))
        assertFalse(cfg.matches(entry("a.pdf", downloadTimes = 11), now))
        // 0 = 不限
        assertTrue(ScanConfig(maxDownloadTimes = 0).matches(entry("a.pdf", downloadTimes = 1_000_000), now))
        // 和「只抓热门 ≥ N」叠加成区间 [5, 10]
        val range = ScanConfig(minDownloadTimes = 5, maxDownloadTimes = 10)
        assertFalse(range.matches(entry("a.pdf", downloadTimes = 4), now))
        assertTrue(range.matches(entry("a.pdf", downloadTimes = 5), now))
        assertTrue(range.matches(entry("a.pdf", downloadTimes = 10), now))
        assertFalse(range.matches(entry("a.pdf", downloadTimes = 11), now))
    }

    @Test
    fun recentHours_filtersWithinHours_andIgnoresMissingTime() {
        val hour = 3600L
        val cfg = ScanConfig(recentHours = 3)
        assertTrue(cfg.matches(entry("now.pdf", uploadTimeSec = now), now))
        assertTrue(cfg.matches(entry("edge.pdf", uploadTimeSec = now - 3 * hour), now))
        assertFalse(cfg.matches(entry("old.pdf", uploadTimeSec = now - 3 * hour - 1), now))
        assertFalse(cfg.matches(entry("yesterday.pdf", uploadTimeSec = now - 24 * 3600L), now))
        // 上传时间缺失（0）不过滤
        assertTrue(cfg.matches(entry("notime.pdf", uploadTimeSec = 0L), now))
        // 0 = 不限
        assertTrue(ScanConfig(recentHours = 0).matches(entry("ancient.pdf", uploadTimeSec = now - 100 * 86400L), now))
    }

    @Test
    fun nameLengthRange_and_excludeNoExt() {
        val cfg = ScanConfig(minNameLen = 5, maxNameLen = 8)
        assertFalse(cfg.matches(entry("a.b"), now))        // 3 字
        assertTrue(cfg.matches(entry("a.pdf"), now))       // 5 字（下边界）
        assertTrue(cfg.matches(entry("abcd.pdf"), now))    // 8 字（上边界）
        assertFalse(cfg.matches(entry("abcde.pdf"), now))  // 9 字
        assertTrue(cfg.matches(entry(" a.pdf "), now))     // 首尾空白不算长度
        // 只限制一边
        assertTrue(ScanConfig(minNameLen = 5).matches(entry("abcdefghijk.pdf"), now))
        assertTrue(ScanConfig(maxNameLen = 5).matches(entry("a.pdf"), now))
        assertFalse(ScanConfig(maxNameLen = 4).matches(entry("a.pdf"), now))
        // v1.4.3：按完整字符（码点）数，emoji 算 1 个字而不是 2 个 UTF-16 单元（"😀.txt" 共 5 个字）
        assertTrue(ScanConfig(minNameLen = 5, maxNameLen = 5).matches(entry("😀.txt"), now))
        assertFalse(ScanConfig(minNameLen = 6).matches(entry("😀.txt"), now))
        assertFalse(ScanConfig(maxNameLen = 4).matches(entry("😀.txt"), now))

        // 排除空白后缀：没有扩展名的一律不要（默认不排除）
        val noExtCfg = ScanConfig(excludeNoExt = true)
        assertFalse(noExtCfg.matches(entry("README"), now))
        assertFalse(noExtCfg.matches(entry("无后缀"), now))
        assertFalse(noExtCfg.matches(entry("name."), now))
        assertTrue(noExtCfg.matches(entry("a.pdf"), now))
        assertTrue(noExtCfg.matches(entry("photo.PNG"), now))
        assertTrue(ScanConfig().matches(entry("README"), now))
    }

    @Test
    fun v142Fields_defaultValues() {
        val cfg = ScanConfig()
        assertEquals(0, cfg.maxDownloadTimes)
        assertEquals(0, cfg.recentHours)
        assertEquals(0, cfg.minNameLen)
        assertEquals(0, cfg.maxNameLen)
        assertFalse(cfg.excludeNoExt)
        assertFalse(cfg.dedupeByName)
        assertFalse(cfg.autoCleanParts)
        assertFalse(cfg.onlyAdded)
    }

    // ---------- v1.4.4 新增 ----------

    @Test
    fun v144Md5_nameContent_rootAndUnknownTimeFilters() {
        // 只抓带 MD5
        val md5Cfg = ScanConfig(requireMd5 = true)
        assertTrue(md5Cfg.matches(entry("a.pdf", md5 = "ABC123"), now))
        assertFalse(md5Cfg.matches(entry("b.pdf"), now))
        assertFalse(md5Cfg.matches(entry("c.pdf", md5 = "   "), now))
        assertTrue(ScanConfig(requireMd5 = false).matches(entry("b.pdf"), now))

        // 文件名含数字 / 含中文
        val digit = ScanConfig(nameHasDigit = true)
        assertTrue(digit.matches(entry("第3课.pdf"), now))
        assertTrue(digit.matches(entry("2027期末.PDF"), now))
        assertFalse(digit.matches(entry("讲义.pdf"), now))
        val cjk = ScanConfig(nameHasCjk = true)
        assertTrue(cjk.matches(entry("数学讲义.pdf"), now))
        assertTrue(cjk.matches(entry("English_物理.pdf"), now))
        assertFalse(cjk.matches(entry("math_notes_2027.pdf"), now))
        assertTrue(cjk.matches(entry("日本語だけ.pdf"), now)) // 汉字也在 CJK 区间，算含中文
        assertFalse(cjk.matches(entry("ひらがなだけ.pdf"), now)) // 纯假名不算
        assertTrue(cjk.matches(entry("𠮷野家.pdf"), now)) // v1.4.5：扩展 B 生僻字（U+20BB7，代理对）也算含中文
        assertTrue(cjk.matches(entry("𠀀.pdf"), now)) // 扩展 B 起点 U+20000
        // 组合：既含中文又含数字
        val both = ScanConfig(nameHasDigit = true, nameHasCjk = true)
        assertTrue(both.matches(entry("第3课.pdf"), now))
        assertFalse(both.matches(entry("数学讲义.pdf"), now))
        assertFalse(both.matches(entry("lesson3.pdf"), now))

        // 排除根目录文件（根目录 folderPath = ""；子目录路径非空才命中）
        val noRoot = ScanConfig(skipRootFiles = true)
        assertFalse(noRoot.matches(entry("a.pdf"), now, folderPath = ""))
        assertFalse(noRoot.matches(entry("a.pdf"), now, folderPath = "   "))
        assertTrue(noRoot.matches(entry("a.pdf"), now, folderPath = "/资料"))
        assertTrue(noRoot.matches(entry("a.pdf"), now, folderPath = "/资料/子目录"))
        assertTrue(ScanConfig(skipRootFiles = false).matches(entry("a.pdf"), now, folderPath = ""))

        // 跳过上传时间未知的文件
        val known = ScanConfig(skipUnknownTime = true)
        assertTrue(known.matches(entry("a.pdf", uploadTimeSec = now), now))
        assertFalse(known.matches(entry("b.pdf", uploadTimeSec = 0L), now))
        assertFalse(known.matches(entry("c.pdf", uploadTimeSec = -1L), now))
        assertTrue(ScanConfig(skipUnknownTime = false).matches(entry("b.pdf", uploadTimeSec = 0L), now))
    }

    @Test
    fun v144Fields_defaultValues() {
        val cfg = ScanConfig()
        assertFalse(cfg.duplicatesOnly)
        assertFalse(cfg.duplicatesByMd5)
        assertFalse(cfg.requireMd5)
        assertFalse(cfg.nameHasDigit)
        assertFalse(cfg.nameHasCjk)
        assertFalse(cfg.skipRootFiles)
        assertFalse(cfg.skipUnknownTime)
    }

    // ---------- v1.4.6 新增：只抓含英文字母 / 排除含中文 / 排除含数字 ----------

    @Test
    fun v146NameLetterAndExcludeCjkDigitFilters() {
        // 只抓含英文字母
        val letter = ScanConfig(nameHasLetter = true)
        assertTrue(letter.matches(entry("lesson.pdf"), now))
        assertTrue(letter.matches(entry("Unit2.PDF"), now))
        assertTrue(letter.matches(entry("2027期末_English.pdf"), now))
        assertTrue(letter.matches(entry("ＡＢＣ.pdf"), now)) // 全角字母也算
        assertFalse(letter.matches(entry("数学讲义.pdf"), now))
        assertFalse(letter.matches(entry("12345.pdf"), now))
        assertFalse(letter.matches(entry("题目_（1）.pdf"), now))
        assertTrue(ScanConfig(nameHasLetter = false).matches(entry("数学讲义.pdf"), now))
        assertTrue(ScanConfig.containsLatinLetter("abc"))
        assertTrue(ScanConfig.containsLatinLetter("ｂ"))
        assertFalse(ScanConfig.containsLatinLetter("汉字123"))
        // 扩展名不算进「名字主体」：12345.pdf 的主体是 12345，不是英文命名
        assertEquals("12345", ScanConfig.baseNameWithoutExt("  12345.pdf  "))
        assertEquals("README", ScanConfig.baseNameWithoutExt("README"))
        assertEquals(".hidden", ScanConfig.baseNameWithoutExt(".hidden"))

        // 排除文件名含中文
        val noCjk = ScanConfig(excludeNameCjk = true)
        assertFalse(noCjk.matches(entry("数学讲义.pdf"), now))
        assertFalse(noCjk.matches(entry("English_物理.pdf"), now))
        assertFalse(noCjk.matches(entry("𠮷野家.pdf"), now)) // 扩展 B 汉字也排除
        assertTrue(noCjk.matches(entry("math_notes_2027.pdf"), now))
        assertTrue(noCjk.matches(entry("ひらがなだけ.pdf"), now)) // 纯假名不算中文
        assertTrue(ScanConfig(excludeNameCjk = false).matches(entry("数学讲义.pdf"), now))

        // 排除文件名含数字
        val noDigit = ScanConfig(excludeNameDigit = true)
        assertFalse(noDigit.matches(entry("第3课.pdf"), now))
        assertFalse(noDigit.matches(entry("2027期末.pdf"), now))
        assertTrue(noDigit.matches(entry("数学讲义.pdf"), now))
        assertTrue(noDigit.matches(entry("lesson.pdf"), now))
        assertTrue(ScanConfig(excludeNameDigit = false).matches(entry("第3课.pdf"), now))

        // 组合：只抓含字母 + 排除含数字（英文命名且不带数字）
        val combo = ScanConfig(nameHasLetter = true, excludeNameDigit = true, excludeNameCjk = true)
        assertTrue(combo.matches(entry("lesson.pdf"), now))
        assertFalse(combo.matches(entry("lesson2.pdf"), now))
        assertFalse(combo.matches(entry("第3课English.pdf"), now))
        assertFalse(combo.matches(entry("中文English.pdf"), now))
        assertFalse(combo.matches(entry("123.pdf"), now))
    }

    @Test
    fun v146Fields_defaultValues() {
        val cfg = ScanConfig()
        assertFalse(cfg.nameHasLetter)
        assertFalse(cfg.excludeNameCjk)
        assertFalse(cfg.excludeNameDigit)
    }

    // ---------- v1.4.7 修复：数字筛选按名字主体、新筛选走 NFKC 归一化 ----------

    @Test
    fun v147DigitFilters_ignoreExtensionDigits_andNameFiltersUseNfkc() {
        // 只抓文件名含数字：按去掉扩展名后的名字主体判断，mp3/mp4/7z 扩展名里的数字不算
        val hasDigit = ScanConfig(nameHasDigit = true)
        assertTrue(hasDigit.matches(entry("lesson2.pdf"), now))
        assertTrue(hasDigit.matches(entry("第3课.mp3"), now))
        assertTrue(hasDigit.matches(entry("track05.flac"), now))
        assertFalse(hasDigit.matches(entry("lesson.mp3"), now))
        assertFalse(hasDigit.matches(entry("archive.7z"), now))
        assertFalse(hasDigit.matches(entry("clip.mp4"), now))
        // 排除文件名含数字：同样按名字主体判断，lesson.mp3 / archive.7z 不再被误排除
        val noDigit = ScanConfig(excludeNameDigit = true)
        assertTrue(noDigit.matches(entry("lesson.mp3"), now))
        assertTrue(noDigit.matches(entry("archive.7z"), now))
        assertTrue(noDigit.matches(entry("clip.mp4"), now))
        assertFalse(noDigit.matches(entry("第3课.mp3"), now))
        assertFalse(noDigit.matches(entry("2027期末.pdf"), now))
        assertFalse(noDigit.matches(entry("track05.flac"), now))
        // 两者同时为 true 在核心层按 AND 组合永远不命中（界面上 v1.4.7 起互斥，不会同时传下来）
        val combo = ScanConfig(nameHasDigit = true, excludeNameDigit = true)
        assertFalse(combo.matches(entry("lesson2.pdf"), now))
        assertFalse(combo.matches(entry("lesson.pdf"), now))

        // NFKC 开启：全角点被归一成扩展名分隔符，全角字母扩展名不算名字主体里的英文字母
        val nfkcLetter = ScanConfig(nameHasLetter = true, nfkc = true)
        assertFalse(nfkcLetter.matches(entry("数学讲义．ｐｄｆ"), now))
        assertTrue(nfkcLetter.matches(entry("lesson．ｐｄｆ"), now))
        assertTrue(nfkcLetter.matches(entry("ＡＢＣ.pdf"), now))
        assertFalse(nfkcLetter.matches(entry("１２３.pdf"), now))
        // NFKC 开启：上标数字 ² 归一成 2，也算名字主体里的数字；关闭时不等同
        assertFalse(ScanConfig(excludeNameDigit = true, nfkc = true).matches(entry("x².pdf"), now))
        assertTrue(ScanConfig(excludeNameDigit = true, nfkc = false).matches(entry("x².pdf"), now))
        assertTrue(ScanConfig(nameHasDigit = true, nfkc = true).matches(entry("x².pdf"), now))
        assertFalse(ScanConfig(nameHasDigit = true, nfkc = false).matches(entry("x².pdf"), now))
    }

    // ---------- v1.4.8 新增 ----------

    @Test
    fun v148_nameRegex_matchesFullNameIgnoringCase_andInvalidRegexNeverHits() {
        val cfg = ScanConfig(nameRegex = "^第[0-9]+课.*\\.pdf$")
        assertTrue(cfg.matches(entry("第12课 数学.PDF"), now))
        assertFalse(cfg.matches(entry("第12课 数学.mp4"), now))
        assertFalse(cfg.matches(entry("数学 第12课.pdf"), now))
        // 空正则 = 不用，不拦任何文件
        assertTrue(ScanConfig().matches(entry("任意文件.xyz"), now))
        // 非法正则核心层不抛异常，按不命中处理
        val bad = ScanConfig(nameRegex = "[")
        assertFalse(bad.matches(entry("任意.pdf"), now))
        // NFKC 开启时全角数字归一后再匹配
        val nf = ScanConfig(nameRegex = "第123课", nfkc = true)
        assertTrue(nf.matches(entry("第１２３课.pdf"), now))
    }

    @Test
    fun v148_keywordBaseNameOnly_ignoresExtensionForKeywordAndExclude() {
        // 默认（不勾）：搜 pdf 会命中所有 pdf 文件（因为扩展名也在 lower 里）
        assertTrue(ScanConfig(keyword = "pdf").matches(entry("数学.pdf"), now))
        // 勾上后只匹配去掉扩展名的主体：数学.pdf 的主体是 数学，不含 pdf
        val cfg = ScanConfig(keyword = "pdf", keywordBaseNameOnly = true)
        assertFalse(cfg.matches(entry("数学.pdf"), now))
        assertTrue(cfg.matches(entry("pdf资料.txt"), now))
        // 排除词也走名字主体：资料答案.pdf 的主体含答案 → 排除；资料.txt 不排除
        val ex = ScanConfig(keyword = "资料", excludeKeyword = "答案", keywordBaseNameOnly = true)
        assertFalse(ex.matches(entry("资料答案.pdf"), now))
        assertTrue(ex.matches(entry("资料.txt"), now))
        // 结尾匹配 + 只匹配主体：答案 能命中 数学答案.pdf；pdf 不会因扩展名命中 a.pdf
        val suffix = ScanConfig(keyword = "答案", keywordMode = NameMatchMode.SUFFIX.key, keywordBaseNameOnly = true)
        assertTrue(suffix.matches(entry("数学答案.pdf"), now))
        val suffixPdf = ScanConfig(keyword = "pdf", keywordMode = NameMatchMode.SUFFIX.key, keywordBaseNameOnly = true)
        assertFalse(suffixPdf.matches(entry("a.pdf"), now))
        // 通配符也作用在名字主体上：*.pdf 不会命中数学.pdf
        val wild = ScanConfig(keyword = "*.pdf", wildcard = true, keywordBaseNameOnly = true)
        assertFalse(wild.matches(entry("数学.pdf"), now))
        assertTrue(wild.matches(entry("数学.pdf.txt"), now)) // 主体 数学.pdf，能命中 *.pdf
    }

    @Test
    fun v148_uploadHourRange_usesBeijingHour_supportsOpenEndsAndOvernight() {
        fun tsAt(hour: Int): Long = 86400L + ((hour - 8 + 24) % 24) * 3600L
        val night = ScanConfig(uploadHourStart = 22, uploadHourEnd = 6)
        assertTrue(night.matches(entry("a.pdf", uploadTimeSec = tsAt(22)), now))
        assertTrue(night.matches(entry("a.pdf", uploadTimeSec = tsAt(23)), now))
        assertTrue(night.matches(entry("a.pdf", uploadTimeSec = tsAt(0)), now))
        assertTrue(night.matches(entry("a.pdf", uploadTimeSec = tsAt(6)), now))
        assertFalse(night.matches(entry("a.pdf", uploadTimeSec = tsAt(7)), now))
        assertFalse(night.matches(entry("a.pdf", uploadTimeSec = tsAt(12)), now))
        assertFalse(night.matches(entry("a.pdf", uploadTimeSec = tsAt(21)), now))
        // 上传时间未知（<=0）不过滤
        assertTrue(night.matches(entry("a.pdf", uploadTimeSec = 0), now))
        // 只填开始 / 只填结束
        val startOnly = ScanConfig(uploadHourStart = 20)
        assertTrue(startOnly.matches(entry("a.pdf", uploadTimeSec = tsAt(20)), now))
        assertTrue(startOnly.matches(entry("a.pdf", uploadTimeSec = tsAt(23)), now))
        assertFalse(startOnly.matches(entry("a.pdf", uploadTimeSec = tsAt(19)), now))
        val endOnly = ScanConfig(uploadHourEnd = 6)
        assertTrue(endOnly.matches(entry("a.pdf", uploadTimeSec = tsAt(0)), now))
        assertTrue(endOnly.matches(entry("a.pdf", uploadTimeSec = tsAt(6)), now))
        assertFalse(endOnly.matches(entry("a.pdf", uploadTimeSec = tsAt(7)), now))
        // 白天区间
        val day = ScanConfig(uploadHourStart = 9, uploadHourEnd = 17)
        assertTrue(day.matches(entry("a.pdf", uploadTimeSec = tsAt(9)), now))
        assertTrue(day.matches(entry("a.pdf", uploadTimeSec = tsAt(17)), now))
        assertFalse(day.matches(entry("a.pdf", uploadTimeSec = tsAt(8)), now))
        assertFalse(day.matches(entry("a.pdf", uploadTimeSec = tsAt(18)), now))
        // 未设置 = 不限
        assertTrue(ScanConfig().matches(entry("a.pdf", uploadTimeSec = tsAt(3)), now))
    }

    @Test
    fun v148_folderDepth_countsPathSegments_andFiltersRange() {
        assertEquals(0, ScanConfig.folderDepth(""))
        assertEquals(0, ScanConfig.folderDepth("/"))
        assertEquals(1, ScanConfig.folderDepth("/资料"))
        assertEquals(2, ScanConfig.folderDepth("/资料/子目录"))
        assertEquals(2, ScanConfig.folderDepth("//资料//子目录/"))
        assertEquals(2, ScanConfig.folderDepth("资料\\子目录"))
        val min1 = ScanConfig(minFolderDepth = 1)
        assertFalse(min1.matches(entry("a.pdf"), now, ""))
        assertFalse(min1.matches(entry("a.pdf"), now, "/"))
        assertTrue(min1.matches(entry("a.pdf"), now, "/资料"))
        assertTrue(min1.matches(entry("a.pdf"), now, "/资料/子目录"))
        val max1 = ScanConfig(maxFolderDepth = 1)
        assertTrue(max1.matches(entry("a.pdf"), now, ""))
        assertTrue(max1.matches(entry("a.pdf"), now, "/资料"))
        assertFalse(max1.matches(entry("a.pdf"), now, "/资料/子目录"))
        val exactly1 = ScanConfig(minFolderDepth = 1, maxFolderDepth = 1)
        assertFalse(exactly1.matches(entry("a.pdf"), now, ""))
        assertTrue(exactly1.matches(entry("a.pdf"), now, "/资料"))
        assertFalse(exactly1.matches(entry("a.pdf"), now, "/资料/子目录"))
        // 默认 0/0 = 不限
        assertTrue(ScanConfig().matches(entry("a.pdf"), now, "/资料/子目录"))
    }

    // ---------- v1.4.9 bug 修复 ----------

    @Test
    fun v149_nameRegex_supportsInlineCaseSensitiveFlag_andBlankMeansNoFilter() {
        // 默认忽略大小写照旧
        val ci = ScanConfig(nameRegex = "pdf$")
        assertTrue(ci.matches(entry("report.PDF"), now))
        // 显式 (?-i:...) 区分大小写：对保留原始大小写的文件名匹配（之前先把文件名转小写，永远命中不了）
        val cs = ScanConfig(nameRegex = "(?-i:PDF)$")
        assertTrue(cs.matches(entry("report.PDF"), now))
        assertFalse(cs.matches(entry("report.pdf"), now))
        // 纯空白正则 = 没填（之前把空白当正则，普通文件全不命中）
        assertTrue(ScanConfig(nameRegex = "   ").matches(entry("任意文件.xyz"), now))
    }

    @Test
    fun v149_nameRegex_veryLongPatternStillWorks() {
        // 超过 200 字符的合法正则（v1.4.8 服务端 parseConfig 之前 .take(200) 会截成非法正则→静默 0 命中）
        val longAlt = (1..60).joinToString("|") { "prefix_$it" }
        assertTrue(longAlt.length > 200)
        val cfg = ScanConfig(nameRegex = "^($longAlt)_.*\\.pdf$")
        assertTrue(cfg.matches(entry("prefix_59_讲义.pdf"), now))
        assertFalse(cfg.matches(entry("other_59_讲义.pdf"), now))
        // 同一配置多次匹配都正常（编译结果缓存复用，不改变语义）
        assertTrue(cfg.matches(entry("prefix_1_二.pdf"), now))
        assertFalse(cfg.matches(entry("prefix_1_二.mp4"), now))
    }

    // ---------- v1.4.9 新增筛选 ----------

    @Test
    fun v149_excludeNameRegex_excludesCaseInsensitive_andInvalidIsIgnored() {
        val cfg = ScanConfig(excludeNameRegex = "^临时|备份$")
        assertFalse(cfg.matches(entry("临时_说明.pdf"), now))
        assertFalse(cfg.matches(entry("重要备份"), now))
        assertTrue(cfg.matches(entry("讲义.pdf"), now))
        // 默认忽略大小写；显式 (?-i:...) 区分大小写
        val cs = ScanConfig(excludeNameRegex = "(?-i:TEMP)")
        assertFalse(cs.matches(entry("TEMP_1.pdf"), now))
        assertTrue(cs.matches(entry("temp_1.pdf"), now))
        // 非法 / 空白排除正则当作未填，不能把所有文件都排除
        assertTrue(ScanConfig(excludeNameRegex = "(").matches(entry("任意.pdf"), now))
        assertTrue(ScanConfig(excludeNameRegex = "   ").matches(entry("任意.pdf"), now))
    }

    @Test
    fun v149_uploadWeekdays_parseAndFilterByBeijingWeekday() {
        // 北京 2027-01-02 12:00 是周六（6），2027-01-03 是周日（7），2027-01-04 是周一（1）
        fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
            java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        val sat = ts(2027, 1, 2)
        val sun = ts(2027, 1, 3)
        val mon = ts(2027, 1, 4)
        assertEquals(6, ScanConfig.beijingWeekday(sat))
        assertEquals(7, ScanConfig.beijingWeekday(sun))
        assertEquals(1, ScanConfig.beijingWeekday(mon))
        // 北京时间跨日：UTC 2027-01-01 17:00 = 北京 2027-01-02 01:00（周六）
        assertEquals(6, ScanConfig.beijingWeekday(ts(2027, 1, 2, 1)))

        assertEquals(0, ScanConfig.parseWeekdayMask(""))
        assertEquals(0, ScanConfig.parseWeekdayMask("abc,0,8,5-1,1--3"))
        assertEquals(0b0010101, ScanConfig.parseWeekdayMask("1,3,5"))
        assertEquals(0b0011111, ScanConfig.parseWeekdayMask("1-5"))
        assertEquals(0b0011111, ScanConfig.parseWeekdayMask("周一~周五"))
        assertEquals(0b1100000, ScanConfig.parseWeekdayMask("周六,周日"))
        assertEquals(0b1111111, ScanConfig.parseWeekdayMask("星期天, 一 二 三 四 五 六"))
        assertEquals(0b0000111, ScanConfig.parseWeekdayMask("１-３")) // 全角数字
        // v1.7.1 修复：区间符号两侧带空格也要认
        assertEquals(0b0011111, ScanConfig.parseWeekdayMask("1 - 5"))
        assertEquals(0b0011111, ScanConfig.parseWeekdayMask("周一 至 周五"))
        assertEquals(0b1100000, ScanConfig.parseWeekdayMask("周六 — 周日"))

        val weekend = ScanConfig(uploadWeekdays = "6,7")
        assertTrue(weekend.matches(entry("a.pdf", uploadTimeSec = sat), sat))
        assertTrue(weekend.matches(entry("a.pdf", uploadTimeSec = sun), sat))
        assertFalse(weekend.matches(entry("a.pdf", uploadTimeSec = mon), sat))
        // 上传时间未知不过滤
        assertTrue(weekend.matches(entry("a.pdf", uploadTimeSec = 0L), sat))
        val monday = ScanConfig(uploadWeekdays = "周一")
        assertFalse(monday.matches(entry("a.pdf", uploadTimeSec = sat), sat))
        assertTrue(monday.matches(entry("a.pdf", uploadTimeSec = mon), sat))
    }

    // ---------- v1.5.0 新增筛选：路径正则 / 排除上传者正则 / 上传年份 ----------

    @Test
    fun v150_pathRegex_matchesFolderPath_andInvalidMatchesNothing() {
        val cfg = ScanConfig(pathRegex = "资料/2024")
        // 对所在文件夹完整路径做忽略大小写的包含匹配
        assertTrue(cfg.matches(entry("a.pdf"), now, "学习/资料/2024/数学"))
        assertFalse(cfg.matches(entry("a.pdf"), now, "学习/资料/2023/数学"))
        // 根目录（folderPath 为空）有路径正则时不命中
        assertFalse(cfg.matches(entry("a.pdf"), now, ""))
        // 默认忽略大小写；显式 (?-i:...) 区分大小写
        val ci = ScanConfig(pathRegex = "abc")
        assertTrue(ci.matches(entry("a.pdf"), now, "xABC/y"))
        val cs = ScanConfig(pathRegex = "(?-i:ABC)")
        assertTrue(cs.matches(entry("a.pdf"), now, "xABC/y"))
        assertFalse(cs.matches(entry("a.pdf"), now, "xabc/y"))
        // 语法不对的理论正则按「不命中」处理（界面会先拦下），空白 = 没填
        assertFalse(ScanConfig(pathRegex = "(").matches(entry("a.pdf"), now, "资料/2024"))
        assertTrue(ScanConfig(pathRegex = "   ").matches(entry("a.pdf"), now, ""))
        // NFKC 开关同样作用于文件夹路径（全角字母归一成全角→半角后能匹配）
        assertTrue(ScanConfig(pathRegex = "ABC", nfkc = true).matches(entry("a.pdf"), now, "xＡＢＣ/y"))
        assertFalse(ScanConfig(pathRegex = "ABC", nfkc = false).matches(entry("a.pdf"), now, "xＡＢＣ/y"))
    }

    @Test
    fun v150_excludeUploaderRegex_excludesCaseInsensitive_andInvalidIsIgnored() {
        val cfg = ScanConfig(excludeUploaderRegex = "bot|测试")
        assertFalse(cfg.matches(entry("a.pdf", uploader = "MyBot"), now))
        assertFalse(cfg.matches(entry("a.pdf", uploader = "测试员"), now))
        assertTrue(cfg.matches(entry("a.pdf", uploader = "张三"), now))
        assertTrue(cfg.matches(entry("a.pdf", uploader = ""), now))
        // 显式区分大小写
        val cs = ScanConfig(excludeUploaderRegex = "(?-i:Admin)")
        assertFalse(cs.matches(entry("a.pdf", uploader = "Admin"), now))
        assertTrue(cs.matches(entry("a.pdf", uploader = "admin"), now))
        // 非法 / 空白排除正则当作未填，不能误排除
        assertTrue(ScanConfig(excludeUploaderRegex = "(").matches(entry("a.pdf", uploader = "任何人"), now))
        assertTrue(ScanConfig(excludeUploaderRegex = "   ").matches(entry("a.pdf", uploader = "任何人"), now))
    }

    @Test
    fun v150_uploadYears_parseAndFilterByBeijingYear() {
        fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0): Long =
            java.time.LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(0, ScanConfig.beijingYear(0L))
        assertEquals(2027, ScanConfig.beijingYear(ts(2027, 1, 1, 0, 30)))
        assertEquals(2026, ScanConfig.beijingYear(ts(2026, 12, 31, 23, 30)))

        assertTrue(ScanConfig.parseYearSet("").isEmpty())
        assertTrue(ScanConfig.parseYearSet("   ").isEmpty())
        assertTrue(ScanConfig.parseYearSet("abc,1800,2101,2024-2020,20x6").isEmpty())
        assertEquals(setOf(2024, 2026), ScanConfig.parseYearSet("2024, 2026"))
        assertEquals(setOf(2024, 2026), ScanConfig.parseYearSet("2024，2026"))
        assertEquals((2024..2027).toSet(), ScanConfig.parseYearSet("2024-2027"))
        assertEquals((2024..2026).toSet(), ScanConfig.parseYearSet("2024 ~ 2026"))
        assertEquals((2024..2025).toSet(), ScanConfig.parseYearSet("２０２４～２０２５"))
        assertEquals((2024..2027).toSet(), ScanConfig.parseYearSet("2024, 2025-2027"))

        val cfg = ScanConfig(uploadYears = "2026,2028")
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = ts(2026, 5, 1, 12)), now))
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = ts(2028, 1, 1, 0, 5)), now))
        assertFalse(cfg.matches(entry("a.pdf", uploadTimeSec = ts(2027, 5, 1, 12)), now))
        // 上传时间未知不过滤
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = 0L), now))
    }

// ---------- v1.6.0 新增：排除路径正则 / 上传者正则 / 上传月份 / 只抓时间未知 ----------

    @Test
    fun v160_excludePathRegex_excludesCaseInsensitive_andInvalidIsIgnored() {
        val cfg = ScanConfig(excludePathRegex = "旧版|备份$")
        assertFalse(cfg.matches(entry("a.pdf"), now, "资料/旧版"))
        assertFalse(cfg.matches(entry("a.pdf"), now, "资料/备份"))
        assertTrue(cfg.matches(entry("a.pdf"), now, "资料/新版"))
        // 根目录（空路径）没命中就不排除
        assertTrue(cfg.matches(entry("a.pdf"), now, ""))
        // 显式 ^$ 可以排除根目录文件
        assertFalse(ScanConfig(excludePathRegex = "^$").matches(entry("a.pdf"), now, ""))
        assertTrue(ScanConfig(excludePathRegex = "^$").matches(entry("a.pdf"), now, "/资料"))
        // 默认忽略大小写；显式 (?-i:...) 区分大小写
        assertFalse(ScanConfig(excludePathRegex = "ABC").matches(entry("a.pdf"), now, "xABC/y"))
        assertFalse(ScanConfig(excludePathRegex = "(?-i:ABC)").matches(entry("a.pdf"), now, "xABC/y"))
        assertTrue(ScanConfig(excludePathRegex = "(?-i:ABC)").matches(entry("a.pdf"), now, "xabc/y"))
        // 非法 / 空白排除正则当作未填，不能误排除
        assertTrue(ScanConfig(excludePathRegex = "(").matches(entry("a.pdf"), now, "资料/旧版"))
        assertTrue(ScanConfig(excludePathRegex = "   ").matches(entry("a.pdf"), now, "资料/旧版"))
        // NFKC 开关同样作用于文件夹路径
        assertFalse(ScanConfig(excludePathRegex = "ABC", nfkc = true).matches(entry("a.pdf"), now, "xＡＢＣ/y"))
        assertTrue(ScanConfig(excludePathRegex = "ABC", nfkc = false).matches(entry("a.pdf"), now, "xＡＢＣ/y"))
    }

    @Test
    fun v160_uploaderRegex_requiresMatchCaseInsensitive_nfkc_andInvalidMatchesNothing() {
        val cfg = ScanConfig(uploaderRegex = "张三|老师")
        assertTrue(cfg.matches(entry("a.pdf", uploader = "张三"), now))
        assertTrue(cfg.matches(entry("a.pdf", uploader = "李老师"), now))
        assertFalse(cfg.matches(entry("a.pdf", uploader = "王五"), now))
        assertFalse(cfg.matches(entry("a.pdf", uploader = ""), now))
        // 默认忽略大小写；显式 (?-i:...) 区分大小写
        assertTrue(ScanConfig(uploaderRegex = "teacher").matches(entry("a.pdf", uploader = "Teacher"), now))
        val cs = ScanConfig(uploaderRegex = "(?-i:Teacher)")
        assertTrue(cs.matches(entry("a.pdf", uploader = "Teacher"), now))
        assertFalse(cs.matches(entry("a.pdf", uploader = "teacher"), now))
        // 语法不对按不命中；空白 = 不限
        assertFalse(ScanConfig(uploaderRegex = "(").matches(entry("a.pdf", uploader = "任何人"), now))
        assertTrue(ScanConfig(uploaderRegex = "   ").matches(entry("a.pdf", uploader = "任何人"), now))
        // 匹配空上传者
        assertTrue(ScanConfig(uploaderRegex = "^$").matches(entry("a.pdf", uploader = ""), now))
        assertFalse(ScanConfig(uploaderRegex = "^$").matches(entry("a.pdf", uploader = "张三"), now))
        // NFKC 开关
        assertTrue(ScanConfig(uploaderRegex = "TEACHER", nfkc = true).matches(entry("a.pdf", uploader = "ＴＥＡＣＨＥＲ"), now))
        assertFalse(ScanConfig(uploaderRegex = "TEACHER", nfkc = false).matches(entry("a.pdf", uploader = "ＴＥＡＣＨＥＲ"), now))
    }

    @Test
    fun v160_uploadMonths_parseAndFilterByBeijingMonth() {
        fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0): Long =
            java.time.LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(0, ScanConfig.beijingMonth(0L))
        assertEquals(1, ScanConfig.beijingMonth(ts(2027, 1, 1, 0, 30)))
        assertEquals(12, ScanConfig.beijingMonth(ts(2026, 12, 31, 23, 30)))
        assertEquals(6, ScanConfig.beijingMonth(ts(2026, 6, 15, 12)))

        assertTrue(ScanConfig.parseMonthSet("").isEmpty())
        assertTrue(ScanConfig.parseMonthSet("   ").isEmpty())
        assertTrue(ScanConfig.parseMonthSet("abc,0,13,6-3,1--3,2024-01").isEmpty())
        assertEquals(setOf(1, 3, 12), ScanConfig.parseMonthSet("1, 3, 12"))
        assertEquals(setOf(1, 3, 12), ScanConfig.parseMonthSet("１，３，１２"))
        assertEquals((1..6).toSet(), ScanConfig.parseMonthSet("1-6"))
        assertEquals((1..3).toSet(), ScanConfig.parseMonthSet("1 ~ 3"))
        assertEquals((1..3).toSet(), ScanConfig.parseMonthSet("１～３"))
        assertEquals(setOf(1, 9, 10, 11), ScanConfig.parseMonthSet("1, 9-11"))

        val cfg = ScanConfig(uploadMonths = "1,12")
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 1, 0, 30)), now))
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = ts(2026, 12, 31, 23, 30)), now))
        assertFalse(cfg.matches(entry("a.pdf", uploadTimeSec = ts(2026, 6, 15, 12)), now))
        // 上传时间未知不过滤
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = 0L), now))
        val range = ScanConfig(uploadMonths = "7-9")
        assertTrue(range.matches(entry("a.pdf", uploadTimeSec = ts(2026, 8, 1, 9)), now))
        assertFalse(range.matches(entry("a.pdf", uploadTimeSec = ts(2026, 10, 1, 9)), now))
    }

    @Test
    fun v160_onlyUnknownTime_keepsOnlyUnknown_andContradictsSkipUnknown() {
        val onlyUnknown = ScanConfig(onlyUnknownTime = true)
        assertTrue(onlyUnknown.matches(entry("a.pdf", uploadTimeSec = 0L), now))
        assertTrue(onlyUnknown.matches(entry("a.pdf", uploadTimeSec = -5L), now))
        assertFalse(onlyUnknown.matches(entry("a.pdf", uploadTimeSec = 1_700_000_000L), now))
        // 默认两个都不勾，全都放行
        assertTrue(ScanConfig().matches(entry("a.pdf", uploadTimeSec = 0L), now))
        assertTrue(ScanConfig().matches(entry("a.pdf", uploadTimeSec = 1_700_000_000L), now))
        // 两个同时开时没有任何文件能命中
        val both = ScanConfig(skipUnknownTime = true, onlyUnknownTime = true)
        assertFalse(both.matches(entry("a.pdf", uploadTimeSec = 0L), now))
        assertFalse(both.matches(entry("a.pdf", uploadTimeSec = 1_700_000_000L), now))
    }


    // ---------- v1.7.0 新增：排除上传年份 / 月份 / 星期 / 排除文件名含英文字母 ----------

    @Test
    fun v170_excludeYearsMonthsWeekdays_areComplements_andUnknownTimePasses() {
        fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0): Long =
            java.time.LocalDateTime.of(y, mo, d, h, mi).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        // 排除年份：2023/2024 之外的才命中；北京时间跨年边界按北京时间算；未知时间不过滤
        val exYears = ScanConfig(excludeYears = "2023,2024")
        assertFalse(exYears.matches(entry("a.pdf", uploadTimeSec = ts(2024, 6, 1, 12)), now))
        assertFalse(exYears.matches(entry("a.pdf", uploadTimeSec = ts(2023, 1, 1, 0, 5)), now))
        assertTrue(exYears.matches(entry("a.pdf", uploadTimeSec = ts(2025, 1, 1, 0, 5)), now))
        assertFalse(exYears.matches(entry("a.pdf", uploadTimeSec = ts(2023, 12, 31, 23, 30)), now)) // 北京 2023 已排除
        assertTrue(exYears.matches(entry("a.pdf", uploadTimeSec = 0L), now))
        // 空/非法当不排除
        assertTrue(ScanConfig(excludeYears = "   ").matches(entry("a.pdf", uploadTimeSec = ts(2024, 6, 1, 12)), now))
        assertTrue(ScanConfig(excludeYears = "abc,1800").matches(entry("a.pdf", uploadTimeSec = ts(2024, 6, 1, 12)), now))

        // 排除月份：7、8 月排除，含全角/区间解析复用；未知时间不过滤
        val exMonths = ScanConfig(excludeMonths = "７-８")
        assertFalse(exMonths.matches(entry("a.pdf", uploadTimeSec = ts(2026, 7, 15, 12)), now))
        assertFalse(exMonths.matches(entry("a.pdf", uploadTimeSec = ts(2026, 8, 31, 23, 30)), now))
        assertTrue(exMonths.matches(entry("a.pdf", uploadTimeSec = ts(2026, 6, 30, 23, 30)), now))
        assertTrue(exMonths.matches(entry("a.pdf", uploadTimeSec = ts(2026, 9, 1, 0, 30)), now))
        assertTrue(exMonths.matches(entry("a.pdf", uploadTimeSec = 0L), now))

        // 排除星期：周末排除（6,7），周一到周五命中；北京时间换算；未知时间不过滤
        val exWeekend = ScanConfig(excludeWeekdays = "周六~周日")
        assertFalse(exWeekend.matches(entry("a.pdf", uploadTimeSec = ts(2026, 12, 26, 10)), now)) // 周六
        assertFalse(exWeekend.matches(entry("a.pdf", uploadTimeSec = ts(2026, 12, 27, 10)), now)) // 周日
        assertTrue(exWeekend.matches(entry("a.pdf", uploadTimeSec = ts(2026, 12, 28, 10)), now)) // 周一
        assertTrue(exWeekend.matches(entry("a.pdf", uploadTimeSec = 0L), now))
        // 可和包含项叠加：只抓 2026 且排除 12 月
        val combo = ScanConfig(uploadYears = "2026", excludeMonths = "12")
        assertTrue(combo.matches(entry("a.pdf", uploadTimeSec = ts(2026, 11, 30, 23, 30)), now))
        assertFalse(combo.matches(entry("a.pdf", uploadTimeSec = ts(2026, 12, 1, 0, 30)), now))
        assertFalse(combo.matches(entry("a.pdf", uploadTimeSec = ts(2025, 11, 30, 12)), now))
    }

    @Test
    fun v170_excludeNameLetter_nameBodyOnly_andFullwidthLetters() {
        val cfg = ScanConfig(excludeNameLetter = true)
        // 名字主体含英文字母 → 排除（扩展名里的字母不算）
        assertFalse(cfg.matches(entry("lesson.pdf"), now))
        assertFalse(cfg.matches(entry("Unit2 讲义.docx"), now))
        assertFalse(cfg.matches(entry("Ｌｅｓｓｏｎ１.pdf"), now))
        // 名字主体纯中文/数字/符号 → 命中；扩展名 pdf/mp4 里的字母不算
        assertTrue(cfg.matches(entry("数学讲义.pdf"), now))
        assertTrue(cfg.matches(entry("第3课.mp4"), now))
        assertTrue(cfg.matches(entry("2027 期末.7z"), now))
        assertTrue(cfg.matches(entry("12345"), now))
        // 和「只抓文件名含英文字母」互补（同一判定口径）
        val has = ScanConfig(nameHasLetter = true)
        assertTrue(has.matches(entry("lesson.pdf"), now))
        assertFalse(has.matches(entry("数学讲义.pdf"), now))
        // 默认不排除 / 空白配置无影响
        assertTrue(ScanConfig().matches(entry("lesson.pdf"), now))
        assertTrue(ScanConfig(excludeNameLetter = false).matches(entry("lesson.pdf"), now))
    }

    // ---------- v1.7.1 新增：排除上传时段 / 排除上传日期区间 / 排除文件名长度范围 ----------

    @Test
    fun v171_excludeUploadHour_singleSidesAndOvernight_andUnknownTimePasses() {
        fun ts(y: Int, mo: Int, d: Int, h: Int): Long =
            java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        // 跨夜 22 到 6：22/23/0/6 排除，7 点/21 点命中
        val night = ScanConfig(excludeHourStart = 22, excludeHourEnd = 6)
        assertFalse(night.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 22)), now))
        assertFalse(night.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 23)), now))
        assertFalse(night.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 3, 0)), now))
        assertFalse(night.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 3, 6)), now))
        assertTrue(night.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 3, 7)), now))
        assertTrue(night.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 3, 21)), now))
        // 只填从：该小时到 23 点都排除
        val fromOnly = ScanConfig(excludeHourStart = 20)
        assertFalse(fromOnly.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 20)), now))
        assertFalse(fromOnly.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 23)), now))
        assertTrue(fromOnly.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 19)), now))
        // 只填到：0 点到该小时都排除
        val toOnly = ScanConfig(excludeHourEnd = 8)
        assertFalse(toOnly.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 0)), now))
        assertFalse(toOnly.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 8)), now))
        assertTrue(toOnly.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 9)), now))
        // 同日区间 9~17 含边界
        val day = ScanConfig(excludeHourStart = 9, excludeHourEnd = 17)
        assertTrue(day.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 8)), now))
        assertFalse(day.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 9)), now))
        assertFalse(day.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 17)), now))
        assertTrue(day.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 18)), now))
        // 上传时间未知不过滤；越界值当未设置；北京时间换算
        assertTrue(night.matches(entry("a.pdf", uploadTimeSec = 0L), now))
        assertTrue(ScanConfig(excludeHourStart = 24, excludeHourEnd = -2).matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 22)), now))
        assertEquals(22, ScanConfig.beijingHour(ts(2027, 1, 2, 22)))
        assertEquals(0, ScanConfig.beijingHour(0L))
        // 可和包含项叠加：只抓 20~23 点，再排除 22~23 点 → 只剩 20/21
        val combo = ScanConfig(uploadHourStart = 20, uploadHourEnd = 23, excludeHourStart = 22, excludeHourEnd = 23)
        assertTrue(combo.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 20)), now))
        assertFalse(combo.matches(entry("a.pdf", uploadTimeSec = ts(2027, 1, 2, 22)), now))
    }

    @Test
    fun v171_excludeUploadDateRange_boundaries_singleSides_andUnknownTimePasses() {
        val start = Formats.dateStartSec("2026-12-01")!!
        val end = Formats.dateEndSec("2026-12-31")!!
        val cfg = ScanConfig(excludeAfterDate = "2026-12-01", excludeBeforeDate = "2026-12-31")
        // 起止边界含当天：start-1 秒命中，start/end/end 前 1 秒都排除，end+1 秒命中
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = start - 1), now))
        assertFalse(cfg.matches(entry("a.pdf", uploadTimeSec = start), now))
        assertFalse(cfg.matches(entry("a.pdf", uploadTimeSec = end - 1), now))
        assertFalse(cfg.matches(entry("a.pdf", uploadTimeSec = end), now))
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = end + 1), now))
        // 只填开始 = 该天及以后都排除
        val fromOnly = ScanConfig(excludeAfterDate = "2026-12-01")
        assertTrue(fromOnly.matches(entry("a.pdf", uploadTimeSec = start - 1), now))
        assertFalse(fromOnly.matches(entry("a.pdf", uploadTimeSec = start), now))
        assertFalse(fromOnly.matches(entry("a.pdf", uploadTimeSec = end + 86400L * 365), now))
        // 只填结束 = 该天及以前都排除
        val toOnly = ScanConfig(excludeBeforeDate = "2026-12-31")
        assertFalse(toOnly.matches(entry("a.pdf", uploadTimeSec = start - 86400L * 365), now))
        assertFalse(toOnly.matches(entry("a.pdf", uploadTimeSec = end), now))
        assertTrue(toOnly.matches(entry("a.pdf", uploadTimeSec = end + 1), now))
        // 上传时间未知不过滤；非法日期当未填
        assertTrue(cfg.matches(entry("a.pdf", uploadTimeSec = 0L), now))
        assertTrue(ScanConfig(excludeAfterDate = "2026-13-40", excludeBeforeDate = "abc").matches(entry("a.pdf", uploadTimeSec = start), now))
    }

    @Test
    fun v171_excludeNameLenRange_byCodePointAndTrim() {
        // 两侧含边界：3~5 个字的名字排除
        val cfg = ScanConfig(excludeMinNameLen = 3, excludeMaxNameLen = 5)
        assertTrue(cfg.matches(entry("ab.pdf"), now)) // 6 字（含扩展名）不在范围内
        assertFalse(cfg.matches(entry("a.pdf"), now)) // 5 字：落在 3~5 范围内 → 排除
        assertFalse(cfg.matches(entry("abc"), now)) // 3 包含边界
        assertFalse(cfg.matches(entry("abcde"), now)) // 5 包含边界
        assertTrue(cfg.matches(entry("abcdef"), now)) // 6 超出
        assertTrue(cfg.matches(entry("ab"), now)) // 2 低于下界
        // trim 后再数字符数；码点计数（😀 算 1 个）
        assertFalse(cfg.matches(entry("  abc  "), now))
        val emoji = ScanConfig(excludeMinNameLen = 4, excludeMaxNameLen = 4)
        assertFalse(emoji.matches(entry("😀abc"), now)) // 4 个码点
        assertTrue(emoji.matches(entry("😀ab"), now)) // 3 个码点
        // 只填一侧 = 该侧外全排除：只填最短 3 → 长度 >=3 都排除；<3 命中
        val minOnly = ScanConfig(excludeMinNameLen = 3)
        assertTrue(minOnly.matches(entry("ab"), now))
        assertFalse(minOnly.matches(entry("abc"), now))
        assertFalse(minOnly.matches(entry("abcdef"), now))
        // 只填最长 3 → 长度 <=3 都排除；>3 命中
        val maxOnly = ScanConfig(excludeMaxNameLen = 3)
        assertFalse(maxOnly.matches(entry("a"), now))
        assertFalse(maxOnly.matches(entry("abc"), now))
        assertTrue(maxOnly.matches(entry("abcd"), now))
        // 默认 / 0 不排除
        assertTrue(ScanConfig().matches(entry("abc"), now))
        assertTrue(ScanConfig(excludeMinNameLen = 0, excludeMaxNameLen = 0).matches(entry("abc"), now))
    }


    // ---------- v1.7.3 新增：后缀严格模式 / 关键词大小写敏感 / 排除词全部命中 ----------

    @Test
    fun v173_strictExtMatch_customAndExclude_exactExtensionOnly() {
        // 自定义后缀：严格模式只认扩展名完全相等，不再按文件名结尾 / 基名结尾泛匹配
        val strict = ScanConfig(types = emptySet(), customExts = setOf("pdf"), strictExtMatch = true)
        assertTrue(strict.matches(entry("a.pdf"), now))
        assertTrue(strict.matches(entry("A.PDF"), now))
        assertFalse(strict.matches(entry("mypdf.txt"), now))
        assertFalse(strict.matches(entry("wordpdf"), now))
        assertFalse(strict.matches(entry("a.pdf.bak"), now))
        // 默认（关闭）保持旧泛匹配：mypdf.txt / wordpdf 都因名字以 pdf 结尾而命中
        val loose = ScanConfig(types = emptySet(), customExts = setOf("pdf"))
        assertTrue(loose.matches(entry("mypdf.txt"), now))
        assertTrue(loose.matches(entry("wordpdf"), now))
        // 空白后缀独立：严格模式下 noExt 仍然能搜没有扩展名的文件
        val strictNoExt = ScanConfig(types = emptySet(), customExts = setOf("pdf"), noExt = true, strictExtMatch = true)
        assertTrue(strictNoExt.matches(entry("README"), now))
        assertTrue(strictNoExt.matches(entry("a.pdf"), now))
        assertFalse(strictNoExt.matches(entry("mypdf.txt"), now))
        // 排除后缀同样严格：只排扩展名恰好等于 pdf 的，误伤消失
        val exStrict = ScanConfig(excludeExts = setOf("pdf"), strictExtMatch = true)
        assertFalse(exStrict.matches(entry("a.pdf"), now))
        assertFalse(exStrict.matches(entry("A.PDF"), now))
        assertTrue(exStrict.matches(entry("mypdf.txt"), now))
        assertTrue(exStrict.matches(entry("wordpdf"), now))
        // 默认（关闭）排除仍会把 mypdf.txt 一起排掉
        assertFalse(ScanConfig(excludeExts = setOf("pdf")).matches(entry("mypdf.txt"), now))
        // NFKC + 严格模式：全角点/全角字母先归一，报告．ＰＤＦ 能按 pdf 命中；关闭 NFKC 则认不出全角点
        val nfkcStrict = ScanConfig(types = emptySet(), customExts = setOf("pdf"), strictExtMatch = true, nfkc = true)
        assertTrue(nfkcStrict.matches(entry("报告．ＰＤＦ"), now))
        assertFalse(strict.matches(entry("报告．ＰＤＦ"), now))
    }

    @Test
    fun v173_keywordCaseSensitive_keywordExcludeWildcardAndModes() {
        // 关键词：开启大小写敏感后只命中大小写完全一致的词
        val cs = ScanConfig(keyword = "Lab", keywordCaseSensitive = true)
        assertTrue(cs.matches(entry("Lab_report.pdf"), now))
        assertFalse(cs.matches(entry("lab_report.pdf"), now))
        assertFalse(cs.matches(entry("LAB_REPORT.pdf"), now))
        // 默认（关闭）忽略大小写
        assertTrue(ScanConfig(keyword = "Lab").matches(entry("lab_report.pdf"), now))
        // 通配符也区分大小写
        val wild = ScanConfig(keyword = "*.PDF", wildcard = true, keywordCaseSensitive = true)
        assertTrue(wild.matches(entry("a.PDF"), now))
        assertFalse(wild.matches(entry("a.pdf"), now))
        assertTrue(ScanConfig(keyword = "*.PDF", wildcard = true).matches(entry("a.pdf"), now))
        // 排除词同样受这个开关影响
        val exCs = ScanConfig(excludeKeyword = "Tmp", keywordCaseSensitive = true)
        assertFalse(exCs.matches(entry("Tmp_x.pdf"), now))
        assertTrue(exCs.matches(entry("tmp_x.pdf"), now))
        assertFalse(ScanConfig(excludeKeyword = "Tmp").matches(entry("tmp_x.pdf"), now))
        // 开头 / 结尾 / 完全相等 三种模式在大小写敏感下都按原大小写判断
        val prefix = ScanConfig(keyword = "Lab", keywordMode = "prefix", keywordCaseSensitive = true)
        assertTrue(prefix.matches(entry("Lab1.pdf"), now))
        assertFalse(prefix.matches(entry("lab1.pdf"), now))
        val suffix = ScanConfig(keyword = "Report", keywordMode = "suffix", keywordCaseSensitive = true)
        assertTrue(suffix.matches(entry("xReport.pdf"), now))
        assertFalse(suffix.matches(entry("xreport.pdf"), now))
        val exact = ScanConfig(keyword = "Lab", keywordMode = "exact", keywordCaseSensitive = true)
        assertTrue(exact.matches(entry("Lab"), now))
        assertFalse(exact.matches(entry("lab"), now))
        assertTrue(ScanConfig(keyword = "Lab", keywordMode = "exact").matches(entry("lab"), now))
        // NFKC + 大小写敏感：全角 Ａ 归一成 A，和半角 a 仍因大小写不同不命中
        val fw = ScanConfig(keyword = "Ａ", keywordCaseSensitive = true, nfkc = true)
        assertTrue(fw.matches(entry("Ａ.pdf"), now))
        assertTrue(fw.matches(entry("A.pdf"), now))
        assertFalse(fw.matches(entry("a.pdf"), now))
        // 分词保留大小写、去重区分大小写；普通分词接口仍保持小写
        assertEquals(listOf("Lab", "lab", "A"), ScanConfig.splitTokensRaw(" Lab, lab  A "))
        assertEquals(listOf("lab", "a"), ScanConfig.splitTokens(" Lab, lab  A "))
    }

    @Test
    fun v173_excludeKeywordAll_requiresAllTokens_andCombines() {
        // 开启全部命中：只含「旧版」或只含「备份」都不排除，同时含两个才排除
        val all = ScanConfig(excludeKeyword = "旧版 备份", excludeKeywordAll = true)
        assertTrue(all.matches(entry("旧版讲义.pdf"), now))
        assertTrue(all.matches(entry("备份资料.pdf"), now))
        assertFalse(all.matches(entry("旧版备份.pdf"), now))
        assertFalse(all.matches(entry("旧版和备份.zip"), now))
        // 默认（关闭）任意一个排除词命中就排除
        val any = ScanConfig(excludeKeyword = "旧版 备份")
        assertFalse(any.matches(entry("旧版讲义.pdf"), now))
        assertFalse(any.matches(entry("备份资料.pdf"), now))
        // 只有一个排除词时两种模式结果一致
        assertFalse(ScanConfig(excludeKeyword = "旧版", excludeKeywordAll = true).matches(entry("旧版.pdf"), now))
        assertTrue(ScanConfig(excludeKeyword = "旧版", excludeKeywordAll = true).matches(entry("新版.pdf"), now))
        // 和大小写敏感叠加：两个词大小写都对上才排除
        val csAll = ScanConfig(excludeKeyword = "Tmp Bak", excludeKeywordAll = true, keywordCaseSensitive = true)
        assertTrue(csAll.matches(entry("Tmp_bak.pdf"), now))
        assertFalse(csAll.matches(entry("Tmp_Bak.pdf"), now))
        // 和 keywordAll 叠加：关键词全命中才进，排除词全命中才出
        val combo = ScanConfig(keyword = "报告 期末", keywordAll = true, excludeKeyword = "旧 备份", excludeKeywordAll = true)
        assertTrue(combo.matches(entry("期末报告.pdf"), now))
        assertTrue(combo.matches(entry("期末报告_旧.pdf"), now))
        assertFalse(combo.matches(entry("期末报告_旧备份.pdf"), now))
        assertFalse(combo.matches(entry("期末报告.pdf").copy(name = "期末总结.pdf"), now))
    }

// ---------- v1.7.5：只抓空文件 / 排除隐藏文件 / 主体数字开头 / 路径上传者全部命中 ----------

    @Test
    fun v175_onlyEmpty_andSkipHidden() {
        val only = ScanConfig(onlyEmpty = true)
        assertTrue(only.matches(entry("empty.txt", size = 0), now))
        assertFalse(only.matches(entry("tiny.txt", size = 1), now))
        assertFalse(only.matches(entry("big.txt", size = 100), now))
        // 和「跳过空文件」同时开（老草稿/手改）没有任何文件能命中；只勾 skipEmpty 正常跳过空文件
        assertFalse(ScanConfig(onlyEmpty = true, skipEmpty = true).matches(entry("empty.txt", size = 0), now))
        assertFalse(ScanConfig(skipEmpty = true).matches(entry("empty.txt", size = 0), now))
        assertTrue(ScanConfig(skipEmpty = true).matches(entry("a.pdf", size = 1), now))

        val hidden = ScanConfig(skipHidden = true)
        assertFalse(hidden.matches(entry(".gitignore"), now))
        assertFalse(hidden.matches(entry(".nomedia"), now))
        assertFalse(hidden.matches(entry(" .hidden.pdf"), now))
        assertTrue(hidden.matches(entry("a.pdf"), now))
        assertTrue(hidden.matches(entry("资料/.隐藏/a.pdf"), now)) // 只看文件名，文件夹名不影响
        assertTrue(ScanConfig(skipHidden = false).matches(entry(".gitignore"), now))
    }

    @Test
    fun v175_nameStartsWithDigit_usesBaseBody_andNFKC() {
        val start = ScanConfig(nameStartsWithDigit = true)
        assertTrue(start.matches(entry("01_讲义.pdf"), now))
        assertTrue(start.matches(entry("2027 期末.docx"), now))
        assertTrue(start.matches(entry("１_笔记.pdf"), now)) // 全角数字也算数字
        assertTrue(start.matches(entry("  2 课.pdf"), now)) // 主体开头空白忽略
        assertTrue(start.matches(entry("3.mp3"), now)) // 数字在主体，不是扩展名
        assertFalse(start.matches(entry("第1课.pdf"), now)) // 数字在中间不算
        assertFalse(start.matches(entry("讲义2027.pdf"), now))
        assertFalse(start.matches(entry("mp3"), now)) // 没有数字
        assertFalse(start.matches(entry("第3课.mp3"), now)) // 扩展名 mp3 里的数字不算
        // 和排除文件名含数字同时开（老草稿）会被排除；单独排除含数字照旧
        assertFalse(ScanConfig(nameStartsWithDigit = true, excludeNameDigit = true).matches(entry("01.pdf"), now))
        assertFalse(ScanConfig(excludeNameDigit = true).matches(entry("01.pdf"), now))
        assertTrue(ScanConfig(excludeNameDigit = true).matches(entry("课程.pdf"), now))
    }

    @Test
    fun v175_pathUploaderAll_requiresAllTokens_forPathAndUploaderOnly() {
        val pathAll = ScanConfig(pathKeyword = "资料 2024", pathUploaderAll = true)
        assertTrue(pathAll.matches(entry("a.pdf"), now, folderPath = "/资料/2024"))
        assertFalse(pathAll.matches(entry("a.pdf"), now, folderPath = "/资料"))
        assertFalse(pathAll.matches(entry("a.pdf"), now, folderPath = "/2024"))
        assertFalse(pathAll.matches(entry("a.pdf"), now, folderPath = ""))
        // 默认（关）还是任意一个词命中即可
        val pathAny = ScanConfig(pathKeyword = "资料 2024")
        assertTrue(pathAny.matches(entry("a.pdf"), now, folderPath = "/资料"))
        assertTrue(pathAny.matches(entry("a.pdf"), now, folderPath = "/2024"))
        assertFalse(pathAny.matches(entry("a.pdf"), now, folderPath = "/其他"))

        val upAll = ScanConfig(uploaderKeyword = "张三 老师", pathUploaderAll = true)
        assertTrue(upAll.matches(entry("a.pdf", uploader = "张三老师"), now))
        assertTrue(upAll.matches(entry("a.pdf", uploader = "老师 张三"), now))
        assertFalse(upAll.matches(entry("a.pdf", uploader = "张三"), now))
        assertFalse(upAll.matches(entry("a.pdf", uploader = "老师"), now))
        assertTrue(ScanConfig(uploaderKeyword = "张三 老师").matches(entry("a.pdf", uploader = "张三"), now))

        // 路径和上传者同时设关键词时两边都要全部命中
        val both = ScanConfig(pathKeyword = "资料 2024", uploaderKeyword = "张三 老师", pathUploaderAll = true)
        assertTrue(both.matches(entry("a.pdf", uploader = "张三老师"), now, folderPath = "/资料/2024"))
        assertFalse(both.matches(entry("a.pdf", uploader = "张三"), now, folderPath = "/资料/2024"))
        assertFalse(both.matches(entry("a.pdf", uploader = "张三老师"), now, folderPath = "/资料/2025"))
        // 只影响路径/上传者关键词，不改变自定义名称关键词的「任意命中」语义
        val kwOnly = ScanConfig(keyword = "数学 英语", pathUploaderAll = true)
        assertTrue(kwOnly.matches(entry("数学.pdf"), now))
        assertTrue(kwOnly.matches(entry("英语.pdf"), now))
        assertFalse(kwOnly.matches(entry("语文.pdf"), now))
    }

    // ---------- v1.7.7：含空格 / 排除空格 / 主体数字结尾 / 排除大小区间 ----------

    @Test
    fun v177_nameHasSpace_andExcludeNameSpace() {
        val has = ScanConfig(nameHasSpace = true)
        assertTrue(has.matches(entry("期末 复习.pdf"), now))
        assertTrue(has.matches(entry("期末\u3000复习.pdf"), now))
        assertTrue(has.matches(entry("a\tb.pdf"), now))
        assertTrue(has.matches(entry("a b.txt"), now))
        assertFalse(has.matches(entry("期末复习.pdf"), now))
        // 只有首尾空白不算「含空格」（按 trim 后判断）
        assertFalse(has.matches(entry("  期末复习.pdf  "), now))

        val ex = ScanConfig(excludeNameSpace = true)
        assertFalse(ex.matches(entry("期末 复习.pdf"), now))
        assertFalse(ex.matches(entry("期末\u3000复习.pdf"), now))
        assertFalse(ex.matches(entry("a\tb.pdf"), now))
        assertTrue(ex.matches(entry("期末复习.pdf"), now))
        assertTrue(ex.matches(entry("  期末复习.pdf  "), now))
        // 老配置同时开两个：排除优先，含空格的一律不命中；不含空格的也被「只抓含空格」卡掉
        val both = ScanConfig(nameHasSpace = true, excludeNameSpace = true)
        assertFalse(both.matches(entry("a b.pdf"), now))
        assertFalse(both.matches(entry("ab.pdf"), now))
    }

    @Test
    fun v177_nameEndsWithDigit_usesBaseBody_andMutualExclusion() {
        val ends = ScanConfig(nameEndsWithDigit = true)
        assertTrue(ends.matches(entry("第12课2.pdf"), now))
        assertTrue(ends.matches(entry("IMG_001.jpg"), now))
        assertTrue(ends.matches(entry("3.mp3"), now))
        assertTrue(ends.matches(entry("笔记１.pdf"), now)) // 全角数字也算
        assertTrue(ends.matches(entry("12 .pdf"), now)) // 主体尾部空白忽略
        assertTrue(ends.matches(entry("2027"), now)) // 无扩展名整个主体判断
        assertFalse(ends.matches(entry("第12课.pdf"), now)) // 结尾是「课」不是数字
        assertFalse(ends.matches(entry("第1课12a.pdf"), now))
        assertFalse(ends.matches(entry("讲义.pdf"), now))
        assertFalse(ends.matches(entry("第3课.mp3"), now)) // 扩展名 mp3 的 3 不算
        assertFalse(ends.matches(entry("abc.mp3"), now))
        // 和排除文件名含数字同时开（老草稿）会被排除；单独排除含数字照旧
        assertFalse(ScanConfig(nameEndsWithDigit = true, excludeNameDigit = true).matches(entry("第12课2.pdf"), now))
        assertFalse(ScanConfig(excludeNameDigit = true).matches(entry("第12课2.pdf"), now))
        assertTrue(ScanConfig(excludeNameDigit = true).matches(entry("第十二课.pdf"), now))
        // 和「只抓主体数字开头」可以同时成立（如 12.pdf），也可各自单独成立
        val both = ScanConfig(nameStartsWithDigit = true, nameEndsWithDigit = true)
        assertTrue(both.matches(entry("12.pdf"), now))
        assertFalse(both.matches(entry("12课.pdf"), now))
        assertFalse(both.matches(entry("第12课2.pdf"), now))
    }

    @Test
    fun v177_excludeSizeRange_inclusiveAndOneSided() {
        val range = ScanConfig(excludeMinSizeBytes = 100L, excludeMaxSizeBytes = 1000L)
        assertFalse(range.matches(entry("min.pdf", size = 100L), now))
        assertFalse(range.matches(entry("mid.pdf", size = 500L), now))
        assertFalse(range.matches(entry("max.pdf", size = 1000L), now))
        assertTrue(range.matches(entry("below.pdf", size = 99L), now))
        assertTrue(range.matches(entry("above.pdf", size = 1001L), now))
        // 只填下限 = 排除 >= 下限
        val minOnly = ScanConfig(excludeMinSizeBytes = 100L)
        assertFalse(minOnly.matches(entry("a.pdf", size = 100L), now))
        assertFalse(minOnly.matches(entry("b.pdf", size = 500L), now))
        assertTrue(minOnly.matches(entry("c.pdf", size = 99L), now))
        // 只填上限 = 排除 <= 上限
        val maxOnly = ScanConfig(excludeMaxSizeBytes = 100L)
        assertFalse(maxOnly.matches(entry("a.pdf", size = 1L), now))
        assertFalse(maxOnly.matches(entry("b.pdf", size = 100L), now))
        assertTrue(maxOnly.matches(entry("c.pdf", size = 101L), now))
        // 反向区间（最小 > 最大）不排除任何文件
        val inverted = ScanConfig(excludeMinSizeBytes = 1000L, excludeMaxSizeBytes = 100L)
        assertTrue(inverted.matches(entry("a.pdf", size = 100L), now))
        assertTrue(inverted.matches(entry("b.pdf", size = 500L), now))
        assertTrue(inverted.matches(entry("c.pdf", size = 1500L), now))
        // 和原有包含大小范围叠加：先过包含范围，再过排除区间
        val combo = ScanConfig(maxSizeBytes = 2000L, excludeMinSizeBytes = 0L, excludeMaxSizeBytes = 100L)
        assertFalse(combo.matches(entry("small.pdf", size = 100L), now))
        assertTrue(combo.matches(entry("ok.pdf", size = 101L), now))
        assertFalse(combo.matches(entry("tooBig.pdf", size = 2001L), now))
    }

    // ---------- v1.7.8：主体字母结尾 / 排除数字开头 / 主体中文结尾 ----------

    @Test
    fun v178_nameEndsWithLetter_andExclude() {
        val ends = ScanConfig(nameEndsWithLetter = true)
        assertTrue(ends.matches(entry("report.pdf"), now))
        assertTrue(ends.matches(entry("第3课a.pptx"), now))
        assertTrue(ends.matches(entry("report .pdf"), now)) // 主体尾部空白忽略
        assertTrue(ends.matches(entry("报告Ａ.pdf"), now)) // 全角字母也算
        assertTrue(ends.matches(entry("Report"), now)) // 无扩展名整个主体判断
        assertFalse(ends.matches(entry("第3课2.pdf"), now))
        assertFalse(ends.matches(entry("第3课.pdf"), now))
        assertFalse(ends.matches(entry("讲义.pdf"), now))
        assertFalse(ends.matches(entry("report1.pdf"), now))
        assertFalse(ends.matches(entry("123.mp3"), now)) // 扩展名 mp3 的 p 不算，主体 123 以数字结尾
        val ex = ScanConfig(excludeNameEndsWithLetter = true)
        assertFalse(ex.matches(entry("report.pdf"), now))
        assertFalse(ex.matches(entry("第3课a.pptx"), now))
        assertTrue(ex.matches(entry("第3课2.pdf"), now))
        assertTrue(ex.matches(entry("讲义.pdf"), now))
        // 和排除含字母同时开：以字母结尾的被排除，其他保留
        val both = ScanConfig(excludeNameLetter = true, excludeNameEndsWithLetter = true)
        assertFalse(both.matches(entry("report.pdf"), now))
        assertTrue(both.matches(entry("讲义.pdf"), now))
    }

    @Test
    fun v178_excludeNameStartsWithDigit() {
        val ex = ScanConfig(excludeNameStartsWithDigit = true)
        assertFalse(ex.matches(entry("01_讲义.pdf"), now))
        assertFalse(ex.matches(entry(" 2027 期末.docx"), now))
        assertFalse(ex.matches(entry("１.pdf"), now)) // 全角数字也算
        assertTrue(ex.matches(entry("第1课.pdf"), now)) // 数字在中间不算
        assertTrue(ex.matches(entry("a1.pdf"), now))
        assertTrue(ex.matches(entry("讲义.pdf"), now))
        // 和只抓数字开头互斥（老草稿双开时两边叠加无命中）
        val both = ScanConfig(nameStartsWithDigit = true, excludeNameStartsWithDigit = true)
        assertFalse(both.matches(entry("01_讲义.pdf"), now))
        assertFalse(both.matches(entry("讲义.pdf"), now))
        // 和排除含数字含义不同：只排除数字开头的，不排除中间/结尾带数字的
        val onlyStart = ScanConfig(excludeNameStartsWithDigit = true, excludeNameDigit = false)
        assertTrue(onlyStart.matches(entry("第1课.pdf"), now))
        assertFalse(ScanConfig(excludeNameDigit = true).matches(entry("第1课.pdf"), now))
    }

    @Test
    fun v178_nameEndsWithCjk() {
        val ends = ScanConfig(nameEndsWithCjk = true)
        assertTrue(ends.matches(entry("数学第12课.pdf"), now))
        assertTrue(ends.matches(entry("语文期末复习.pdf"), now))
        assertTrue(ends.matches(entry("中文 .pdf"), now)) // 主体尾部空白忽略
        assertTrue(ends.matches(entry("报告"), now)) // 无扩展名
        assertTrue(ends.matches(entry("𠮷.pdf"), now)) // 扩展 B 生僻字
        assertFalse(ends.matches(entry("数学第12课2.pdf"), now))
        assertFalse(ends.matches(entry("报告a.pdf"), now))
        assertFalse(ends.matches(entry("abc.pdf"), now))
        assertFalse(ends.matches(entry("𠮷a.pdf"), now))
        // 和排除含中文叠加：含中文的都被排除、无命中的；不含中文的也被「以中文结尾」卡掉
        val both = ScanConfig(nameEndsWithCjk = true, excludeNameCjk = true)
        assertFalse(both.matches(entry("数学第12课.pdf"), now))
        assertFalse(both.matches(entry("abc.pdf"), now))
    }

    // ---------- v1.7.10：补齐主体首尾字符筛选的反向 4 个开关 ----------

    @Test
    fun v1710_startsWithLetter_andExcludes() {
        val start = ScanConfig(nameStartsWithLetter = true)
        assertTrue(start.matches(entry("report.pdf"), now))
        assertTrue(start.matches(entry("Unit2 讲义.docx"), now))
        assertTrue(start.matches(entry("  ＡＢＣ.pdf"), now)) // 全角字母 + 主体开头空白
        assertTrue(start.matches(entry("abc"), now)) // 无扩展名
        assertFalse(start.matches(entry("1.pdf"), now))
        assertFalse(start.matches(entry("第3课a.pdf"), now))
        assertFalse(start.matches(entry("讲义.pdf"), now))
        assertFalse(start.matches(entry(".pdf"), now)) // 主体为空不算
        val exStart = ScanConfig(excludeNameStartsWithLetter = true)
        assertFalse(exStart.matches(entry("Report.pdf"), now))
        assertFalse(exStart.matches(entry(" ａ.pdf"), now)) // 全角 + 开头空白
        assertTrue(exStart.matches(entry("1report.pdf"), now))
        assertTrue(exStart.matches(entry("讲义.pdf"), now))
        assertTrue(exStart.matches(entry(".pdf"), now)) // 空主体不排除
    }

    @Test
    fun v1710_excludeEndsWithCjk_andExcludeEndsWithDigit() {
        val exCjk = ScanConfig(excludeNameEndsWithCjk = true)
        assertFalse(exCjk.matches(entry("数学第12课.pdf"), now))
        assertFalse(exCjk.matches(entry("中文 .pdf"), now)) // 主体尾部空白忽略
        assertFalse(exCjk.matches(entry("报告"), now)) // 无扩展名
        assertFalse(exCjk.matches(entry("𠮷.pdf"), now)) // 扩展 B 生僻字
        assertTrue(exCjk.matches(entry("数学第12课2.pdf"), now))
        assertTrue(exCjk.matches(entry("report.pdf"), now))
        assertTrue(exCjk.matches(entry("abc.pdf"), now))
        val exDigit = ScanConfig(excludeNameEndsWithDigit = true)
        assertFalse(exDigit.matches(entry("第12课2.pdf"), now))
        assertFalse(exDigit.matches(entry("IMG_001 .jpg"), now)) // 主体尾部空白忽略
        assertFalse(exDigit.matches(entry("１.pdf"), now)) // 全角数字
        assertFalse(exDigit.matches(entry("123"), now)) // 无扩展名
        assertTrue(exDigit.matches(entry("第2课.pdf"), now)) // 数字在中间不算
        assertTrue(exDigit.matches(entry("report.pdf"), now))
        assertTrue(exDigit.matches(entry("report1a.pdf"), now))
    }

    // ---------- v1.7.12：关键词/排除词至少命中 N 个、后缀全部命中、排除文件夹深度 ----------

    @Test
    fun v1712_keywordMinHits_countsDistinctTokens() {
        val cfg = ScanConfig(types = emptySet(), keyword = "数学 讲义 期末", keywordMinHits = 2)
        assertTrue(cfg.matches(entry("数学讲义.pdf"), now))
        assertTrue(cfg.matches(entry("期末复习 数学.pdf"), now))
        assertFalse(cfg.matches(entry("数学课.pdf"), now)) // 只命中 1 个
        assertFalse(cfg.matches(entry("英语.pdf"), now)) // 0 个
        // 重复词条按去重后计数，不能靠重复同一词凑数
        val dup = ScanConfig(types = emptySet(), keyword = "数学 数学 数学", keywordMinHits = 2)
        assertFalse(dup.matches(entry("数学.pdf"), now))
        // 至少命中 N 个优先于 keywordAll
        val priority = ScanConfig(types = emptySet(), keyword = "数学 讲义 期末", keywordAll = true, keywordMinHits = 2)
        assertTrue(priority.matches(entry("数学讲义.pdf"), now))
        assertFalse(priority.matches(entry("数学课.pdf"), now))
        // N 大于去重词条数：一个都抓不到
        assertFalse(ScanConfig(types = emptySet(), keyword = "数学 讲义", keywordMinHits = 3).matches(entry("数学讲义.pdf"), now))
        // 留空/0 保持原规则
        assertTrue(ScanConfig(types = emptySet(), keyword = "数学 讲义", keywordMinHits = 0).matches(entry("数学课.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), keyword = "数学 讲义", keywordAll = true, keywordMinHits = 0).matches(entry("数学课.pdf"), now))
        // 空关键词时不限制（N 不起作用）
        assertTrue(ScanConfig(types = emptySet(), keyword = "", keywordMinHits = 2).matches(entry("任意.pdf"), now))
    }

    @Test
    fun v1712_excludeKeywordMinHits_thresholdAndPriority() {
        val cfg = ScanConfig(types = emptySet(), excludeKeyword = "旧版 备份", excludeKeywordMinHits = 2)
        assertFalse(cfg.matches(entry("旧版备份.pdf"), now)) // 命中 2 个 → 排除
        assertTrue(cfg.matches(entry("旧版讲义.pdf"), now)) // 只命中 1 个 → 不排除
        assertTrue(cfg.matches(entry("备份.pdf"), now))
        assertTrue(cfg.matches(entry("新版本.pdf"), now))
        // 优先于 excludeKeywordAll
        val priority = ScanConfig(types = emptySet(), excludeKeyword = "旧版 备份", excludeKeywordAll = true, excludeKeywordMinHits = 2)
        assertTrue(priority.matches(entry("旧版讲义.pdf"), now))
        assertFalse(priority.matches(entry("旧版备份.pdf"), now))
        // 至少 1 个 = 任意命中就排除
        val min1 = ScanConfig(types = emptySet(), excludeKeyword = "旧版 备份", excludeKeywordMinHits = 1)
        assertFalse(min1.matches(entry("备份.pdf"), now))
        assertTrue(min1.matches(entry("新版本.pdf"), now))
        // N 大于词条数：永远不够，等于不排除
        assertTrue(ScanConfig(types = emptySet(), excludeKeyword = "旧版 备份", excludeKeywordMinHits = 3).matches(entry("旧版备份.pdf"), now))
        // 空排除词/0 保持原规则
        assertTrue(ScanConfig(types = emptySet(), excludeKeyword = "", excludeKeywordMinHits = 2).matches(entry("任意.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), excludeKeyword = "旧版 备份", excludeKeywordMinHits = 0).matches(entry("旧版.pdf"), now))
        assertTrue(ScanConfig(types = emptySet(), excludeKeyword = "旧版 备份", excludeKeywordAll = true, excludeKeywordMinHits = 0).matches(entry("旧版.pdf"), now))
    }

    @Test
    fun v1712_extAll_requiresEveryCustomSuffix_andUnionsNoExt() {
        val any = ScanConfig(types = emptySet(), customExts = setOf("pdf", "zip"))
        assertTrue(any.matches(entry("a.pdf"), now))
        assertTrue(any.matches(entry("b.zip"), now))
        assertFalse(any.matches(entry("c.txt"), now))
        val all = ScanConfig(types = emptySet(), customExts = setOf("pdf", "zip"), extAll = true)
        assertFalse(all.matches(entry("a.pdf"), now))
        assertFalse(all.matches(entry("b.zip"), now))
        assertFalse(all.matches(entry("c.txt"), now))
        // 同一个文件能分别命中两个后缀词才算全部命中：pdf 命中扩展名，v2 命中基名结尾
        val combo = ScanConfig(types = emptySet(), customExts = setOf("pdf", "v2"), extAll = true)
        assertTrue(combo.matches(entry("a_v2.pdf"), now))
        assertFalse(combo.matches(entry("a_v3.pdf"), now))
        // 严格模式 + 多个不同后缀：扩展名不可能同时等于两个不同值 → 一个都抓不到
        val strict = ScanConfig(types = emptySet(), customExts = setOf("pdf", "v2"), extAll = true, strictExtMatch = true)
        assertFalse(strict.matches(entry("a_v2.pdf"), now))
        // 空自定义后缀列表 + extAll：不限制
        assertTrue(ScanConfig(types = emptySet(), extAll = true).matches(entry("a.pdf"), now))
        // 空白后缀 noExt 仍按并集生效
        val withNoExt = ScanConfig(types = emptySet(), customExts = setOf("pdf", "v2"), extAll = true, noExt = true)
        assertTrue(withNoExt.matches(entry("README"), now))
        assertFalse(withNoExt.matches(entry("other.txt"), now))
        // 默认关 = 任意一个命中
        assertTrue(ScanConfig(types = emptySet(), customExts = setOf("pdf", "v2")).matches(entry("a_v2.pdf"), now))
    }

    @Test
    fun v1712_excludeFolderDepth_inclusiveRange_andOneSided() {
        val cfg = ScanConfig(types = emptySet(), excludeMinFolderDepth = 1, excludeMaxFolderDepth = 2)
        assertTrue(cfg.matches(entry("a.pdf"), now, "")) // 根目录 0 层，不在 1~2
        assertFalse(cfg.matches(entry("a.pdf"), now, "/资料")) // 1 层
        assertFalse(cfg.matches(entry("a.pdf"), now, "/资料/子目录")) // 2 层
        assertTrue(cfg.matches(entry("a.pdf"), now, "/资料/子目录/深层")) // 3 层
        assertTrue(cfg.matches(entry("a.pdf"), now, "/a/b/c/d")) // 4 层
        // 只填下限
        val onlyMin = ScanConfig(types = emptySet(), excludeMinFolderDepth = 2)
        assertTrue(onlyMin.matches(entry("a.pdf"), now, "/资料"))
        assertFalse(onlyMin.matches(entry("a.pdf"), now, "/资料/子目录"))
        assertFalse(onlyMin.matches(entry("a.pdf"), now, "/资料/子目录/深层"))
        // 只填上限
        val onlyMax = ScanConfig(types = emptySet(), excludeMaxFolderDepth = 1)
        assertFalse(onlyMax.matches(entry("a.pdf"), now, ""))
        assertFalse(onlyMax.matches(entry("a.pdf"), now, "/资料"))
        assertTrue(onlyMax.matches(entry("a.pdf"), now, "/资料/子目录"))
        // 0/0 不排除
        assertTrue(ScanConfig(types = emptySet(), excludeMinFolderDepth = 0, excludeMaxFolderDepth = 0).matches(entry("a.pdf"), now, "/资料"))
        // 和「所在文件夹最少/最多层数」包含条件独立叠加
        val combo = ScanConfig(types = emptySet(), minFolderDepth = 1, excludeMinFolderDepth = 2)
        assertFalse(combo.matches(entry("a.pdf"), now, "")) // 包含条件最少 1 层不满足
        assertTrue(combo.matches(entry("a.pdf"), now, "/资料")) // 1 层：包含通过、排除不命中
        assertFalse(combo.matches(entry("a.pdf"), now, "/资料/子目录")) // 2 层被排除
    }

    // ---------- v1.7.14：主体以中文开头（只抓 / 排除） / 只抓根目录文件 ----------

    @Test
    fun v1714_nameStartsWithCjk_onlyAndExclude() {
        // 只抓主体以中文开头：扩展名、数字、字母开头都不算；开头空白忽略；含扩展 B 生僻字也算中文
        val only = ScanConfig(types = emptySet(), nameStartsWithCjk = true)
        assertTrue(only.matches(entry("数学第12课.pdf"), now))
        assertTrue(only.matches(entry("通知.pdf"), now))
        assertTrue(only.matches(entry("  报告.docx"), now))
        assertTrue(only.matches(entry("𠮷野家.pdf"), now))
        assertFalse(only.matches(entry("01_讲义.pdf"), now))
        assertFalse(only.matches(entry("report.pdf"), now))
        assertFalse(only.matches(entry("　abc.pdf"), now))
        assertFalse(only.matches(entry("abc.pdf"), now, "/资料")) // 文件夹名里有中文不算，只看文件名主体
        // 排除主体以中文开头：只排除首字是汉字的，中文在中间 / 字母开头都保留
        val exclude = ScanConfig(types = emptySet(), excludeNameStartsWithCjk = true)
        assertFalse(exclude.matches(entry("数学第12课.pdf"), now))
        assertFalse(exclude.matches(entry("𠮷野家.pdf"), now))
        assertTrue(exclude.matches(entry("report.pdf"), now))
        assertTrue(exclude.matches(entry("01_讲义.pdf"), now))
        assertTrue(exclude.matches(entry("abc通知.pdf"), now))
        assertTrue(exclude.matches(entry("123.pdf"), now))
        // 老配置 / 默认值不误伤
        assertTrue(ScanConfig(types = emptySet()).matches(entry("任意.pdf"), now))
        // 和关键词独立叠加：只抓中文开头 且 关键词命中才保留
        val combo = ScanConfig(types = emptySet(), nameStartsWithCjk = true, keyword = "数学")
        assertTrue(combo.matches(entry("数学第12课.pdf"), now))
        assertFalse(combo.matches(entry("语文第12课.pdf"), now))
    }

    @Test
    fun v1714_onlyRootFiles_andSkipRootFiles() {
        val onlyRoot = ScanConfig(types = emptySet(), onlyRootFiles = true)
        assertTrue(onlyRoot.matches(entry("根目录.pdf"), now, ""))
        assertTrue(onlyRoot.matches(entry("根目录.pdf"), now, "   "))
        assertFalse(onlyRoot.matches(entry("子目录.pdf"), now, "/资料"))
        assertFalse(onlyRoot.matches(entry("深层.pdf"), now, "/资料/子目录"))
        // 只抓根目录 + 文件夹深度上下限：根目录 0 层，最少 1 层会被包含条件拦掉
        assertFalse(ScanConfig(types = emptySet(), onlyRootFiles = true, minFolderDepth = 1).matches(entry("a.pdf"), now, ""))
        // 排除根目录文件 与 只抓根目录文件 同时开：没有任何文件能命中
        val both = ScanConfig(types = emptySet(), skipRootFiles = true, onlyRootFiles = true)
        assertFalse(both.matches(entry("a.pdf"), now, ""))
        assertFalse(both.matches(entry("a.pdf"), now, "/资料"))
        // 只抓根目录 + 只抓上传时间未知 + 关键词 独立叠加
        val combo = ScanConfig(types = emptySet(), onlyRootFiles = true, onlyUnknownTime = true, keyword = "通知")
        assertTrue(combo.matches(entry("通知.pdf", uploadTimeSec = 0L), now, ""))
        assertFalse(combo.matches(entry("通知.pdf", uploadTimeSec = 0L), now, "/资料"))
        assertFalse(combo.matches(entry("其他.pdf", uploadTimeSec = 0L), now, ""))
        // 默认 false 不影响原逻辑
        assertTrue(ScanConfig(types = emptySet()).matches(entry("a.pdf"), now, "/资料"))
    }

    @Test
    fun v1714_newFields_defaults_areOff() {
        val d = ScanConfig()
        assertFalse(d.nameStartsWithCjk)
        assertFalse(d.excludeNameStartsWithCjk)
        assertFalse(d.onlyRootFiles)
        assertEquals(d, d.copy())
    }

// ---------- v1.7.16：关键词 / 排除词支持引号短语 ----------

    @Test
    fun v1716_quotedPhrases_preserveSpacesAndMatchAsOneTerm() {
        // 英文双引号、中文双引号、全角空格/逗号：引号内整段算一个词，外层引号不参与匹配
        assertEquals(listOf("期末 试卷", "数学"), ScanConfig.splitTokens("\"期末 试卷\" 数学"))
        assertEquals(listOf("期末 试卷", "数学"), ScanConfig.splitTokens("“期末 试卷”，数学"))
        assertEquals(listOf("Final Exam", "Math"), ScanConfig.splitTokensRaw("\"Final Exam\" Math"))
        assertEquals(listOf("a\u3000b"), ScanConfig.splitTokens("\"a\u3000b\""))
        assertEquals(listOf("a,b"), ScanConfig.splitTokens("\"a,b\""))
        // 未闭合引号：后面整段当一个词；空引号不产生词
        assertEquals(listOf("期末 试卷"), ScanConfig.splitTokens("\"期末 试卷"))
        assertEquals(listOf("数学"), ScanConfig.splitTokens("\"\" 数学"))
        // 自定义名称：短语必须连着出现（空格也算），不能把词拆开单独命中
        val c = ScanConfig(types = emptySet(), keyword = "\"期末 试卷\"")
        assertTrue(c.matches(entry("2026 期末 试卷.pdf"), now))
        assertFalse(c.matches(entry("期末复习.pdf"), now))
        assertFalse(c.matches(entry("试卷.pdf"), now))
        assertFalse(c.matches(entry("期末 复习 试卷.pdf"), now))
        // 全部命中：引号短语算一个词，和普通词一起要都命中
        val all = ScanConfig(types = emptySet(), keyword = "\"期末 试卷\" 数学", keywordAll = true)
        assertTrue(all.matches(entry("数学 期末 试卷.pdf"), now))
        assertFalse(all.matches(entry("语文 期末 试卷.pdf"), now))
        // 排除词也支持引号短语
        val ex = ScanConfig(types = emptySet(), excludeKeyword = "“期末 试卷”")
        assertFalse(ex.matches(entry("数学 期末 试卷.pdf"), now))
        assertTrue(ex.matches(entry("数学 期末复习.pdf"), now))
        // 最少命中词数：引号短语只算一个词
        val min2 = ScanConfig(types = emptySet(), keyword = "\"期末 试卷\" 答案", keywordMinHits = 2)
        assertTrue(min2.matches(entry("期末 试卷 答案.pdf"), now))
        assertFalse(min2.matches(entry("期末 试卷.pdf"), now))
    }

    // ---------- v1.7.18：自定义/排除后缀至少命中 N 个、文件名包含上传者名字 ----------

    @Test
    fun v1718_extMinHits_andExcludeExtMinHits_thresholdsAndPriority() {
        val cfg = ScanConfig(types = emptySet(), customExts = setOf("pdf", "zip", "rar"), extMinHits = 2)
        assertFalse(cfg.matches(entry("a.pdf", uploader = "u"), now)) // 只命中 1 个
        assertTrue(cfg.matches(entry("a.pdf.zip", uploader = "u"), now)) // pdf 命中基名结尾 + zip 命中扩展名
        assertTrue(cfg.matches(entry("b.zip.rar", uploader = "u"), now))
        assertFalse(cfg.matches(entry("c.txt", uploader = "u"), now))
        // 至少命中 1 个 = 等于任意命中
        val one = ScanConfig(types = emptySet(), customExts = setOf("pdf", "zip"), extMinHits = 1)
        assertTrue(one.matches(entry("a.pdf", uploader = "u"), now))
        assertFalse(one.matches(entry("a.txt", uploader = "u"), now))
        // 优先于 extAll
        val priority = ScanConfig(types = emptySet(), customExts = setOf("pdf", "zip"), extAll = true, extMinHits = 1)
        assertTrue(priority.matches(entry("a.pdf", uploader = "u"), now))
        // N 大于词条数：一个都抓不到；空白后缀仍按并集生效
        assertFalse(ScanConfig(types = emptySet(), customExts = setOf("pdf", "zip"), extMinHits = 3).matches(entry("a.pdf.zip", uploader = "u"), now))
        assertTrue(ScanConfig(types = emptySet(), customExts = setOf("pdf", "zip"), extMinHits = 3, noExt = true).matches(entry("README", uploader = "u"), now))
        // 空后缀列表 + extMinHits：不限制（和 extAll 一致）
        assertTrue(ScanConfig(types = emptySet(), extMinHits = 2).matches(entry("a.pdf", uploader = "u"), now))
        // 严格模式 + 多个不同后缀：一个文件扩展名只能等于一个，阈值 2 永远不够
        assertFalse(ScanConfig(types = emptySet(), customExts = setOf("pdf", "zip"), extMinHits = 2, strictExtMatch = true).matches(entry("a.pdf.zip", uploader = "u"), now))

        // 排除后缀至少命中 N 个才排除
        val ex = ScanConfig(types = emptySet(), excludeExts = setOf("png", "jpg", "zip"), excludeExtMinHits = 2)
        assertTrue(ex.matches(entry("a.png", uploader = "u"), now)) // 只命中 1 个 → 不排除
        assertFalse(ex.matches(entry("a.png.jpg", uploader = "u"), now)) // 命中 png + jpg → 排除
        assertTrue(ex.matches(entry("c.pdf", uploader = "u"), now))
        // 0 = 老规则任意一个命中就排除
        assertFalse(ScanConfig(types = emptySet(), excludeExts = setOf("png", "jpg"), excludeExtMinHits = 0).matches(entry("a.png", uploader = "u"), now))
        // 阈值大于词条数：永远不够，等于不排除
        assertTrue(ScanConfig(types = emptySet(), excludeExts = setOf("png", "jpg"), excludeExtMinHits = 3).matches(entry("a.png.jpg", uploader = "u"), now))
        // 宽松后缀按「基名结尾」也能计一份：notes.bak.tmp 命中 bak（基名结尾）+ tmp（扩展名）
        assertFalse(ScanConfig(types = emptySet(), excludeExts = setOf("bak", "tmp"), excludeExtMinHits = 2).matches(entry("notes.bak.tmp", uploader = "u"), now))
    }

    @Test
    fun v1718_nameContainsUploader_andExclude_caseTrimNfkcAndBlankUploader() {
        val inc = ScanConfig(types = emptySet(), nameContainsUploader = true)
        assertTrue(inc.matches(entry("张三_作业.pdf", uploader = "张三"), now))
        assertTrue(inc.matches(entry("2026_张三_作业.pdf", uploader = " 张三 "), now)) // 上传者 trim
        assertFalse(inc.matches(entry("作业.pdf", uploader = "张三"), now))
        assertFalse(inc.matches(entry("任意.pdf", uploader = ""), now)) // 空上传者不命中
        // 忽略大小写；NFKC 开关控制全角字母归一
        assertTrue(inc.matches(entry("alice_report.PDF", uploader = "Alice"), now))
        assertTrue(ScanConfig(types = emptySet(), nameContainsUploader = true, nfkc = true).matches(entry("alice_report.pdf", uploader = "Ａｌｉｃｅ"), now))
        assertFalse(inc.matches(entry("alice_report.pdf", uploader = "Ａｌｉｃｅ"), now))

        val exc = ScanConfig(types = emptySet(), excludeNameContainsUploader = true)
        assertFalse(exc.matches(entry("张三_作业.pdf", uploader = "张三"), now))
        assertTrue(exc.matches(entry("作业.pdf", uploader = "张三"), now))
        assertTrue(exc.matches(entry("任意.pdf", uploader = ""), now)) // 空上传者不排除
        // 两侧同时开：含上传者名的被排除，不含的又过不了只抓 → 全部不命中
        val both = ScanConfig(types = emptySet(), nameContainsUploader = true, excludeNameContainsUploader = true)
        assertFalse(both.matches(entry("张三_作业.pdf", uploader = "张三"), now))
        assertFalse(both.matches(entry("作业.pdf", uploader = "张三"), now))
        // 默认都关
        assertFalse(ScanConfig().nameContainsUploader)
        assertFalse(ScanConfig().excludeNameContainsUploader)
    }

    // ---------- v1.7.19：文件名包含群名 / 只抓带上传者 / 文件名主体长度 ----------

    @Test
    fun v1719_nameContainsGroup_caseTrimNfkcAndBlankGroup() {
        val inc = ScanConfig(types = emptySet(), groupName = "学习群", nameContainsGroup = true)
        assertTrue(inc.matches(entry("学习群_资料.pdf"), now))
        assertTrue(ScanConfig(types = emptySet(), groupName = " 学习群 ", nameContainsGroup = true).matches(entry("2026_学习群_资料.pdf"), now))
        assertFalse(inc.matches(entry("普通资料.pdf"), now))
        // 空群名：只抓不命中、排除不排除
        assertFalse(ScanConfig(types = emptySet(), groupName = "", nameContainsGroup = true).matches(entry("学习群.pdf"), now))
        assertTrue(ScanConfig(types = emptySet(), groupName = "   ", excludeNameContainsGroup = true).matches(entry("学习群.pdf"), now))
        // 忽略大小写；NFKC 开关控制全角字母归一
        assertTrue(ScanConfig(types = emptySet(), groupName = "Study Group", nameContainsGroup = true).matches(entry("study group_notes.PDF"), now))
        assertTrue(ScanConfig(types = emptySet(), groupName = "ＡＢＣ群", nameContainsGroup = true, nfkc = true).matches(entry("abc群_资料.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), groupName = "ＡＢＣ群", nameContainsGroup = true, nfkc = false).matches(entry("abc群_资料.pdf"), now))

        val exc = ScanConfig(types = emptySet(), groupName = "学习群", excludeNameContainsGroup = true)
        assertFalse(exc.matches(entry("学习群_资料.pdf"), now))
        assertTrue(exc.matches(entry("普通资料.pdf"), now))
        // 两侧同时开：含群名的被排除，不含的又过不了只抓 → 全部不命中
        val both = ScanConfig(types = emptySet(), groupName = "学习群", nameContainsGroup = true, excludeNameContainsGroup = true)
        assertFalse(both.matches(entry("学习群_资料.pdf"), now))
        assertFalse(both.matches(entry("普通资料.pdf"), now))
        // 默认都关
        assertFalse(ScanConfig().nameContainsGroup)
        assertFalse(ScanConfig().excludeNameContainsGroup)
    }

    @Test
    fun v1719_requireUploader_skipsBlankAndWhitespaceUploader() {
        val cfg = ScanConfig(types = emptySet(), requireUploader = true)
        assertTrue(cfg.matches(entry("a.pdf", uploader = "张三"), now))
        assertFalse(cfg.matches(entry("b.pdf", uploader = ""), now))
        assertFalse(cfg.matches(entry("c.pdf", uploader = "   "), now))
        // 和上传者关键词叠加：空上传者同样过不了
        assertFalse(ScanConfig(types = emptySet(), uploaderKeyword = "张三", requireUploader = true).matches(entry("a.pdf", uploader = ""), now))
        // 默认关：空上传者仍可命中
        assertTrue(ScanConfig(types = emptySet()).matches(entry("a.pdf", uploader = ""), now))
        assertFalse(ScanConfig().requireUploader)
    }

    @Test
    fun v1719_baseNameLen_ignoresExtension_trimAndCodePoints() {
        val five = ScanConfig(types = emptySet(), minBaseNameLen = 5, maxBaseNameLen = 5)
        assertTrue(five.matches(entry("12345.pdf"), now)) // 主体 12345 = 5，完整文件名 9
        assertFalse(five.matches(entry("1234.pdf"), now))
        assertFalse(five.matches(entry("123456.pdf"), now))
        assertTrue(five.matches(entry("😀😀😀😀😀.txt"), now)) // emoji 每个算 1 个字
        assertTrue(five.matches(entry(" abcde .pdf"), now)) // 主体首尾空白先去掉 = abcde
        // 和完整文件名长度是两个独立条件：12345.pdf 完整 9、主体 5
        assertTrue(ScanConfig(types = emptySet(), minNameLen = 9, maxNameLen = 9).matches(entry("12345.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), minNameLen = 5, maxNameLen = 5).matches(entry("12345.pdf"), now))
        // NFKC 开启时全角点先归一，扩展名不纳入主体长度
        val nfkcCfg = ScanConfig(types = emptySet(), minBaseNameLen = 2, maxBaseNameLen = 2, nfkc = true)
        assertTrue(nfkcCfg.matches(entry("讲义．ＰＤＦ"), now))
        assertFalse(ScanConfig(types = emptySet(), minBaseNameLen = 2, maxBaseNameLen = 2).matches(entry("讲义．ＰＤＦ"), now))
        // 无扩展名：主体就是整个文件名
        assertTrue(ScanConfig(types = emptySet(), minBaseNameLen = 6, maxBaseNameLen = 6).matches(entry("README"), now))
        // 只填下限 / 只填上限
        assertTrue(ScanConfig(types = emptySet(), minBaseNameLen = 6).matches(entry("1234567.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), minBaseNameLen = 6).matches(entry("12345.pdf"), now))
        assertTrue(ScanConfig(types = emptySet(), maxBaseNameLen = 1).matches(entry("a.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), maxBaseNameLen = 1).matches(entry("ab.pdf"), now))
        // 默认不限
        assertEquals(0, ScanConfig().minBaseNameLen)
        assertEquals(0, ScanConfig().maxBaseNameLen)
    }

    @Test
    fun v1720_hasUsableCustomExtInput_rejectsDelimiterOrIllegalOnly_andAcceptsNoExtAlias() {
        // 只有分隔符：界面会提示并拦下（之前被静默当没填）
        assertFalse(ScanConfig.hasUsableCustomExtInput(" ,，、;；\t\n"))
        assertFalse(ScanConfig.hasUsableCustomExtInput("　 ，"))
        // 只有非法字符（被 parseCustomExts 过滤后为空）也不算有效后缀
        assertFalse(ScanConfig.hasUsableCustomExtInput("*, |, /"))
        // 正常后缀、「无后缀」别名算有效输入
        assertTrue(ScanConfig.hasUsableCustomExtInput("pdf"))
        assertTrue(ScanConfig.hasUsableCustomExtInput("sai, blend"))
        assertTrue(ScanConfig.hasUsableCustomExtInput("无后缀"))
        assertTrue(ScanConfig.hasUsableCustomExtInput("sai, 无后缀"))
        assertFalse(ScanConfig.hasUsableCustomExtInput(""))
        assertFalse(ScanConfig.hasUsableCustomExtInput(null))
    }

    @Test
    fun v1721_nameContainsGroupCode_onlyExcludeAndBlankGroupCode() {
        val inc = ScanConfig(types = emptySet(), groupCode = 123456789L, nameContainsGroupCode = true)
        assertTrue(inc.matches(entry("123456789_资料.pdf"), now))
        assertTrue(ScanConfig(types = emptySet(), groupCode = 1001L, nameContainsGroupCode = true).matches(entry("2026_1001_名单.xlsx"), now))
        assertFalse(inc.matches(entry("学习群_资料.pdf"), now))
        // 群号 <= 0：只抓不命中、排除不排除
        assertFalse(ScanConfig(types = emptySet(), groupCode = 0L, nameContainsGroupCode = true).matches(entry("1001.pdf"), now))
        assertTrue(ScanConfig(types = emptySet(), groupCode = -1L, excludeNameContainsGroupCode = true).matches(entry("1001.pdf"), now))
        // 排除模式
        val exc = ScanConfig(types = emptySet(), groupCode = 1001L, excludeNameContainsGroupCode = true)
        assertFalse(exc.matches(entry("1001_名单.pdf"), now))
        assertTrue(exc.matches(entry("名单.pdf"), now))
        // 两侧同时开：含群号的被排除，不含的过不了只抓 → 全部不命中
        val both = ScanConfig(types = emptySet(), groupCode = 1001L, nameContainsGroupCode = true, excludeNameContainsGroupCode = true)
        assertFalse(both.matches(entry("1001_名单.pdf"), now))
        assertFalse(both.matches(entry("名单.pdf"), now))
        // 完整文件名（含扩展名）里群号在扩展名部分也能命中，按纯数字子串匹配
        assertTrue(inc.matches(entry("report.123456789"), now))
        assertFalse(ScanConfig().nameContainsGroupCode)
        assertFalse(ScanConfig().excludeNameContainsGroupCode)
    }

    @Test
    fun v1721_parseWeekdayMask_workdayWeekendAliases() {
        // 工作日 = 周一~周五（bit0..bit4）；周末 = 周六、周日（bit5、bit6）
        assertEquals(0b0011111, ScanConfig.parseWeekdayMask("工作日"))
        assertEquals(0b0011111, ScanConfig.parseWeekdayMask("上班日"))
        assertEquals(0b1100000, ScanConfig.parseWeekdayMask("周末"))
        assertEquals(0b1100000, ScanConfig.parseWeekdayMask("双休日"))
        assertEquals(0b0111111, ScanConfig.parseWeekdayMask("工作日,周六"))
        assertEquals(0b1111111, ScanConfig.parseWeekdayMask("工作日 周末"))
        // 原有写法保持不变
        assertEquals(0b0011111, ScanConfig.parseWeekdayMask("1-5"))
        assertEquals(0, ScanConfig.parseWeekdayMask("不存在的星期"))
    }

    @Test
    fun v1723_nameBaseAllDigits_onlyExcludeEmptyAndNfkc() {
        val only = ScanConfig(types = emptySet(), nameBaseAllDigits = true)
        assertTrue(only.matches(entry("20260101.pdf"), now))
        assertTrue(only.matches(entry(" 123 "), now)) // 去掉首尾空白后纯数字
        assertTrue(only.matches(entry("１２３.pdf"), now)) // 全角数字 isDigit 也算数字
        assertFalse(only.matches(entry("20260101_v2.pdf"), now)) // 主体混了字母/下划线
        assertFalse(only.matches(entry("讲义.pdf"), now))
        assertFalse(only.matches(entry("第1课.pdf"), now))
        assertFalse(only.matches(entry(".pdf"), now)) // 空主体不算命中
        // 全角点：NFKC 开启时先归一成全角点，去掉扩展名后才是纯数字；关闭时整段含字母不算
        assertTrue(ScanConfig(types = emptySet(), nameBaseAllDigits = true, nfkc = true).matches(entry("20260101．ＰＤＦ"), now))
        assertFalse(ScanConfig(types = emptySet(), nameBaseAllDigits = true).matches(entry("20260101．ＰＤＦ"), now))
        // 无后缀文件整个名字都是主体
        assertTrue(only.matches(entry("123456"), now))
        // 排除模式：纯数字的不要，其他照常保留（空主体也不排除）
        val exc = ScanConfig(types = emptySet(), excludeNameBaseAllDigits = true)
        assertFalse(exc.matches(entry("20260101.pdf"), now))
        assertTrue(exc.matches(entry("20260101_v2.pdf"), now))
        assertTrue(exc.matches(entry("讲义.pdf"), now))
        assertTrue(exc.matches(entry(".pdf"), now))
        // 两侧同时开：纯数字被排除、非纯数字过不了只抓 → 全部不命中
        val both = ScanConfig(types = emptySet(), nameBaseAllDigits = true, excludeNameBaseAllDigits = true)
        assertFalse(both.matches(entry("20260101.pdf"), now))
        assertFalse(both.matches(entry("讲义.pdf"), now))
        // 默认都不开
        assertFalse(ScanConfig().nameBaseAllDigits)
        assertFalse(ScanConfig().excludeNameBaseAllDigits)
    }

    @Test
    fun v1723_fix_nameBaseAllDigits_trailingDotIsNotExtension() {
        // 结尾只有点（没有扩展名）时整个名字都是主体，包含点，不能当纯数字
        val only = ScanConfig(types = emptySet(), nameBaseAllDigits = true)
        assertFalse(only.matches(entry("123."), now))
        assertFalse(only.matches(entry("123. "), now))
        val exc = ScanConfig(types = emptySet(), excludeNameBaseAllDigits = true)
        assertTrue(exc.matches(entry("123."), now))
        // 正常的带扩展名 / 无后缀纯数字仍然命中
        assertTrue(only.matches(entry("123.pdf"), now))
        assertTrue(only.matches(entry("123"), now))
    }

    @Test
    fun v1724_nameBaseAllCjk_onlyExcludeEmptyAndPunct() {
        val only = ScanConfig(types = emptySet(), nameBaseAllCjk = true)
        assertTrue(only.matches(entry("会议纪要.pdf"), now))
        assertTrue(only.matches(entry(" 学习 "), now)) // 无后缀、首尾空白去掉后纯中文
        assertTrue(only.matches(entry("𠮷野家.pdf"), now)) // 扩展 B 生僻字也是中文汉字
        assertFalse(only.matches(entry("会议纪要2.pdf"), now)) // 含数字
        assertFalse(only.matches(entry("会议纪要（终稿）.pdf"), now)) // 含括号标点
        assertFalse(only.matches(entry("report.pdf"), now))
        assertFalse(only.matches(entry(".pdf"), now)) // 空主体不算命中
        // 全角点/全角字母：NFKC 开启时归一去掉扩展名后是纯中文；关闭时整段含全角字母不算
        assertTrue(ScanConfig(types = emptySet(), nameBaseAllCjk = true, nfkc = true).matches(entry("会议纪要．ＰＤＦ"), now))
        assertFalse(ScanConfig(types = emptySet(), nameBaseAllCjk = true).matches(entry("会议纪要．ＰＤＦ"), now))
        // 结尾孤点按无后缀口径：整个名字是主体，含点不算纯中文
        assertFalse(only.matches(entry("纪要."), now))
        // 排除模式：纯中文的不要，其他照常保留（空主体不排除）
        val exc = ScanConfig(types = emptySet(), excludeNameBaseAllCjk = true)
        assertFalse(exc.matches(entry("会议纪要.pdf"), now))
        assertTrue(exc.matches(entry("会议纪要2.pdf"), now))
        assertTrue(exc.matches(entry("report.pdf"), now))
        assertTrue(exc.matches(entry(".pdf"), now))
        assertTrue(exc.matches(entry("纪要."), now))
        // 两侧同时开：纯中文被排除、非纯中文过不了只抓 → 全部不命中
        val both = ScanConfig(types = emptySet(), nameBaseAllCjk = true, excludeNameBaseAllCjk = true)
        assertFalse(both.matches(entry("会议纪要.pdf"), now))
        assertFalse(both.matches(entry("report.pdf"), now))
        assertFalse(ScanConfig().nameBaseAllCjk)
        assertFalse(ScanConfig().excludeNameBaseAllCjk)
    }

    @Test
    fun v1724_nameBaseAllLetter_onlyExcludeEmptyAndDigit() {
        val only = ScanConfig(types = emptySet(), nameBaseAllLetter = true)
        assertTrue(only.matches(entry("Notes.pdf"), now))
        assertTrue(only.matches(entry("ABC"), now)) // 无后缀
        assertTrue(only.matches(entry("ＡＢＣ.pdf"), now)) // 全角字母也算英文字母
        assertFalse(only.matches(entry("Notes2.pdf"), now)) // 含数字
        assertFalse(only.matches(entry("My Notes.pdf"), now)) // 含空格
        assertFalse(only.matches(entry("Notes_2.pdf"), now)) // 含下划线
        assertFalse(only.matches(entry("报告.pdf"), now))
        assertFalse(only.matches(entry(".pdf"), now)) // 空主体不算命中
        // 全角点/全角字母：NFKC 开启时归一后是纯英文字母；关闭时整段含全角点不算
        assertTrue(ScanConfig(types = emptySet(), nameBaseAllLetter = true, nfkc = true).matches(entry("Notes．ＰＤＦ"), now))
        assertFalse(ScanConfig(types = emptySet(), nameBaseAllLetter = true).matches(entry("Notes．ＰＤＦ"), now))
        // 结尾孤点按无后缀口径：整个名字是主体，含点不算纯英文字母
        assertFalse(only.matches(entry("Notes."), now))
        // 排除模式：纯英文字母的不要，其他照常保留（空主体不排除）
        val exc = ScanConfig(types = emptySet(), excludeNameBaseAllLetter = true)
        assertFalse(exc.matches(entry("Notes.pdf"), now))
        assertTrue(exc.matches(entry("Notes2.pdf"), now))
        assertTrue(exc.matches(entry("报告.pdf"), now))
        assertTrue(exc.matches(entry(".pdf"), now))
        assertTrue(exc.matches(entry("Notes."), now))
        // 两侧同时开：纯英文字母被排除、非纯英文字母过不了只抓 → 全部不命中
        val both = ScanConfig(types = emptySet(), nameBaseAllLetter = true, excludeNameBaseAllLetter = true)
        assertFalse(both.matches(entry("Notes.pdf"), now))
        assertFalse(both.matches(entry("Notes2.pdf"), now))
        assertFalse(ScanConfig().nameBaseAllLetter)
        assertFalse(ScanConfig().excludeNameBaseAllLetter)
    }

    @Test
    fun v1723_beijingDayAndQuarter() {
        fun ts(y: Int, mo: Int, d: Int, h: Int = 12): Long =
            java.time.LocalDateTime.of(y, mo, d, h, 0).toEpochSecond(java.time.ZoneOffset.ofHours(8))
        assertEquals(5, ScanConfig.beijingDay(ts(2024, 1, 5)))
        assertEquals(31, ScanConfig.beijingDay(ts(2024, 12, 31, 23)))
        assertEquals(0, ScanConfig.beijingDay(0L))
        assertEquals(1, ScanConfig.beijingQuarter(ts(2024, 1, 5)))
        assertEquals(1, ScanConfig.beijingQuarter(ts(2024, 3, 31, 23)))
        assertEquals(2, ScanConfig.beijingQuarter(ts(2024, 4, 1, 0)))
        assertEquals(3, ScanConfig.beijingQuarter(ts(2024, 9, 15)))
        assertEquals(4, ScanConfig.beijingQuarter(ts(2024, 12, 31)))
        assertEquals(0, ScanConfig.beijingQuarter(0L))
    }

    @Test
    fun v1725_nameBaseAllAlnumAndCjkLetter() {
        val now = 1_700_000_000L
        // 文件名主体纯英文字母数字：字母/数字可混合；含空格、下划线、中文、标点都不算；空主体不算
        val alnum = ScanConfig(types = emptySet(), nameBaseAllAlnum = true)
        assertTrue(alnum.matches(entry("Report2026.pdf"), now))
        assertTrue(alnum.matches(entry("2026Report.PDF"), now))
        assertTrue(alnum.matches(entry("abc123"), now)) // 无后缀整个名字是主体
        assertTrue(alnum.matches(entry("Notes.pdf"), now)) // 纯字母也算字母数字
        assertFalse(alnum.matches(entry("Report 2026.pdf"), now)) // 空格
        assertFalse(alnum.matches(entry("Report_2026.pdf"), now)) // 下划线
        assertFalse(alnum.matches(entry("报告2026.pdf"), now)) // 中文
        assertFalse(alnum.matches(entry(".pdf"), now)) // 空主体
        assertFalse(alnum.matches(entry("Notes."), now)) // 结尾孤点按无后缀口径，整个名字是主体（含点）
        // 全角字母/全角数字本身就是字母数字，开不开 NFKC 都命中；全角点不是字母数字，两种模式都不命中
        assertTrue(ScanConfig(types = emptySet(), nameBaseAllAlnum = true, nfkc = true).matches(entry("Ｒｅｐｏｒｔ２０２６.pdf"), now))
        assertTrue(ScanConfig(types = emptySet(), nameBaseAllAlnum = true).matches(entry("Ｒｅｐｏｒｔ２０２６.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), nameBaseAllAlnum = true, nfkc = true).matches(entry("Report．2026.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), nameBaseAllAlnum = true).matches(entry("Report．2026.pdf"), now))
        // 排除模式：纯字母数字的不要，其他照常保留（空主体不排除）
        val excAlnum = ScanConfig(types = emptySet(), excludeNameBaseAllAlnum = true)
        assertFalse(excAlnum.matches(entry("Report2026.pdf"), now))
        assertTrue(excAlnum.matches(entry("Report 2026.pdf"), now))
        assertTrue(excAlnum.matches(entry("报告2026.pdf"), now))
        assertTrue(excAlnum.matches(entry(".pdf"), now))
        assertTrue(excAlnum.matches(entry("Notes."), now))

        // 文件名主体纯中文汉字或英文字母：可混合；含数字、标点、空格、emoji 都不算
        val cjkLetter = ScanConfig(types = emptySet(), nameBaseAllCjkLetter = true)
        assertTrue(cjkLetter.matches(entry("会议Report.pdf"), now))
        assertTrue(cjkLetter.matches(entry("讲义PDF.pdf"), now))
        assertTrue(cjkLetter.matches(entry("报告.pdf"), now))
        assertTrue(cjkLetter.matches(entry("Notes.pdf"), now))
        assertFalse(cjkLetter.matches(entry("报告2026.pdf"), now)) // 数字
        assertFalse(cjkLetter.matches(entry("会议 Report.pdf"), now)) // 空格
        assertFalse(cjkLetter.matches(entry("报告_终稿.pdf"), now)) // 下划线
        assertFalse(cjkLetter.matches(entry("报告😀.pdf"), now)) // emoji
        assertFalse(cjkLetter.matches(entry(".pdf"), now)) // 空主体
        assertFalse(cjkLetter.matches(entry("报告."), now)) // 结尾孤点
        // 排除模式
        val excCjkLetter = ScanConfig(types = emptySet(), excludeNameBaseAllCjkLetter = true)
        assertFalse(excCjkLetter.matches(entry("会议Report.pdf"), now))
        assertTrue(excCjkLetter.matches(entry("报告2026.pdf"), now))
        assertTrue(excCjkLetter.matches(entry("会议 Report.pdf"), now))
        assertTrue(excCjkLetter.matches(entry(".pdf"), now))
        // 两侧同开：只抓 ∩ 不排除 → 全部不命中
        val both = ScanConfig(types = emptySet(), nameBaseAllAlnum = true, excludeNameBaseAllAlnum = true)
        assertFalse(both.matches(entry("Report2026.pdf"), now))
        assertFalse(ScanConfig().nameBaseAllAlnum)
        assertFalse(ScanConfig().excludeNameBaseAllAlnum)
        assertFalse(ScanConfig().nameBaseAllCjkLetter)
        assertFalse(ScanConfig().excludeNameBaseAllCjkLetter)
        // 辅助函数
        assertTrue(ScanConfig.isAllAlnum("Ａｂ１２"))
        assertFalse(ScanConfig.isAllAlnum("Ａ＿１２"))
        assertFalse(ScanConfig.isAllAlnum(""))
        assertTrue(ScanConfig.isAllCjkOrLatin("会议Report"))
        assertFalse(ScanConfig.isAllCjkOrLatin("会议Report2"))
        assertFalse(ScanConfig.isAllCjkOrLatin(""))
    }

@Test
    fun v1726_cjkExtensionH_I_andCompatSupplement() {
        for (cp in listOf(0x31350, 0x323AF, 0x2EBF0, 0x2EE5F, 0x2F800, 0x2FA1F)) {
            assertTrue("U+%04X".format(cp), ScanConfig.isCjkCodePoint(cp))
        }
        for (cp in listOf(0x323B0, 0x2EE60, 0x2F7FF, 0x2FA20)) {
            assertFalse("U+%04X".format(cp), ScanConfig.isCjkCodePoint(cp))
        }
        val extH = String(Character.toChars(0x31350))
        val extI = String(Character.toChars(0x2EBF0))
        val compat = String(Character.toChars(0x2F800))
        assertTrue(ScanConfig.containsCjk("a${extH}b"))
        assertTrue(ScanConfig.isAllCjk("$extH$extI$compat"))
        assertTrue(ScanConfig(types = emptySet(), nameBaseAllCjk = true).matches(entry("$extH$extI.pdf"), now))
        assertTrue(ScanConfig(types = emptySet(), nameBaseAllCjkLetter = true).matches(entry("${extH}Report.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), nameBaseAllCjk = true).matches(entry("${extH}Report.pdf"), now))
    }

    @Test
    fun v1726_baseNameWithoutExt_trailingDot_isConsistentWithExtensionOf() {
        assertEquals("123.", ScanConfig.baseNameWithoutExt(" 123. "))
        assertEquals("纪要.", ScanConfig.baseNameWithoutExt("纪要."))
        assertEquals("a.b.", ScanConfig.baseNameWithoutExt("a.b."))
        assertEquals(".hidden", ScanConfig.baseNameWithoutExt(".hidden"))
        assertEquals("a", ScanConfig.baseNameWithoutExt("a.PDF"))
        assertEquals("a.b", ScanConfig.baseNameWithoutExt("a.b.c"))
        // 结尾孤点文件按无后缀处理：整个名字都是主体，数字/中文等结尾筛选不再把孤点忽略掉
        assertFalse(ScanConfig(types = emptySet(), nameEndsWithDigit = true).matches(entry("123."), now))
        assertTrue(ScanConfig(types = emptySet(), nameEndsWithDigit = true).matches(entry("123.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), nameEndsWithCjk = true).matches(entry("纪要."), now))
        assertTrue(ScanConfig(types = emptySet(), nameEndsWithCjk = true).matches(entry("纪要.pdf"), now))
        assertTrue(ScanConfig(types = emptySet(), minBaseNameLen = 3, maxBaseNameLen = 3).matches(entry("纪要."), now))
        assertFalse(ScanConfig(types = emptySet(), minBaseNameLen = 3, maxBaseNameLen = 3).matches(entry("纪要.pdf"), now))
        val kwDot = ScanConfig(keyword = ".", keywordBaseNameOnly = true)
        assertTrue(kwDot.matches(entry("纪要."), now))
        assertFalse(kwDot.matches(entry("纪要.pdf"), now))
        val kwFull = ScanConfig(keyword = "纪要.", keywordBaseNameOnly = true)
        assertTrue(kwFull.matches(entry("纪要."), now))
        assertFalse(kwFull.matches(entry("纪要.pdf"), now))
        // 后缀模式 / 自定义后缀也同口径：「纪要.」不再被剥掉结尾孤点后误命中「纪要」结尾
        val suffix = ScanConfig(types = emptySet(), keyword = "纪要", keywordMode = NameMatchMode.SUFFIX.key)
        assertFalse(suffix.matches(entry("纪要."), now))
        assertTrue(suffix.matches(entry("纪要.pdf"), now))
        val customSuffix = ScanConfig(types = emptySet(), customExts = setOf("纪要"))
        assertFalse(customSuffix.matches(entry("纪要."), now))
        assertTrue(customSuffix.matches(entry("纪要.pdf"), now))
    }

    @Test
    fun v1727_extLengthRange_countsCodePointsAndZeroForNoExt() {
        val now = 1_700_000_000L
        assertEquals(0, ScanConfig().minExtLen)
        assertEquals(0, ScanConfig().maxExtLen)
        // 最短 1：带后缀才留下；无后缀 / 结尾孤点（长度 0）不命中
        val min1 = ScanConfig(types = emptySet(), minExtLen = 1)
        assertTrue(min1.matches(entry("a.pdf"), now))
        assertTrue(min1.matches(entry("a.7z"), now))
        assertFalse(min1.matches(entry("README"), now))
        assertFalse(min1.matches(entry("纪要."), now))
        // 最长 3：长后缀不命中；无后缀长度 0 仍满足（0 <= 3）
        val max3 = ScanConfig(types = emptySet(), maxExtLen = 3)
        assertTrue(max3.matches(entry("a.pdf"), now))
        assertTrue(max3.matches(entry("README"), now))
        assertFalse(max3.matches(entry("a.torrent"), now))
        assertFalse(max3.matches(entry("a.docx"), now))
        // 区间 4~4
        val exactly4 = ScanConfig(types = emptySet(), minExtLen = 4, maxExtLen = 4)
        assertTrue(exactly4.matches(entry("a.docx"), now))
        assertFalse(exactly4.matches(entry("a.pdf"), now))
        assertFalse(exactly4.matches(entry("a.torrent"), now))
        assertFalse(exactly4.matches(entry("README"), now))
        // 按码点算：😀x 是 2 个字（UTF-16 长度 3）
        assertTrue(ScanConfig(types = emptySet(), minExtLen = 2, maxExtLen = 2).matches(entry("a.😀x"), now))
        // NFKC：全角点/全角字母开启后归一成 pdf（长度 3），关闭时全角点不算扩展名分隔符（无后缀 0）
        assertTrue(ScanConfig(types = emptySet(), minExtLen = 3, maxExtLen = 3, nfkc = true).matches(entry("讲义．ＰＤＦ"), now))
        assertFalse(ScanConfig(types = emptySet(), minExtLen = 3, maxExtLen = 3).matches(entry("讲义．ＰＤＦ"), now))
    }

    @Test
    fun v1727_fullwidthNameFilter_withMutexAndNfkc() {
        val now = 1_700_000_000L
        assertFalse(ScanConfig().nameHasFullwidth)
        assertFalse(ScanConfig().excludeNameHasFullwidth)
        val only = ScanConfig(types = emptySet(), nameHasFullwidth = true)
        assertTrue(only.matches(entry("讲义（终稿）.pdf"), now)) // 全角括号
        assertTrue(only.matches(entry("１２３.txt"), now)) // 全角数字
        assertTrue(only.matches(entry("ＡＢＣ.pdf"), now)) // 全角字母
        assertTrue(only.matches(entry("讲义　终稿.pdf"), now)) // 中间全角空格
        assertTrue(only.matches(entry("报告！.pdf"), now)) // 全角标点
        assertFalse(only.matches(entry("中文讲义.pdf"), now)) // 中文汉字不算全角
        assertFalse(only.matches(entry("normal.pdf"), now))
        assertFalse(only.matches(entry("　讲义.pdf"), now)) // 首尾全角空格被 trim 掉
        // NFKC 开启时全角先归一成半角，只抓全角就筛不到
        assertFalse(ScanConfig(types = emptySet(), nameHasFullwidth = true, nfkc = true).matches(entry("讲义（终稿）.pdf"), now))
        assertFalse(ScanConfig(types = emptySet(), nameHasFullwidth = true, nfkc = true).matches(entry("１２３.txt"), now))
        // 排除模式
        val exc = ScanConfig(types = emptySet(), excludeNameHasFullwidth = true)
        assertFalse(exc.matches(entry("讲义（终稿）.pdf"), now))
        assertFalse(exc.matches(entry("ＡＢＣ.pdf"), now))
        assertTrue(exc.matches(entry("中文讲义.pdf"), now))
        assertTrue(exc.matches(entry("normal.pdf"), now))
        // 排除 + NFKC：全角已归一，不会误排除
        assertTrue(ScanConfig(types = emptySet(), excludeNameHasFullwidth = true, nfkc = true).matches(entry("讲义（终稿）.pdf"), now))
        // 两侧同开：只抓 ∩ 不排除 → 全部不命中
        assertFalse(ScanConfig(types = emptySet(), nameHasFullwidth = true, excludeNameHasFullwidth = true).matches(entry("ＡＢＣ.pdf"), now))
        // 辅助函数边界
        assertTrue(ScanConfig.isFullwidthCodePoint(0x3000))
        assertTrue(ScanConfig.isFullwidthCodePoint(0xFF01))
        assertTrue(ScanConfig.isFullwidthCodePoint(0xFF5E))
        assertTrue(ScanConfig.isFullwidthCodePoint(0xFFE0))
        assertTrue(ScanConfig.isFullwidthCodePoint(0xFFE6))
        assertFalse(ScanConfig.isFullwidthCodePoint(0xFF00))
        assertFalse(ScanConfig.isFullwidthCodePoint(0xFF60))
        assertFalse(ScanConfig.isFullwidthCodePoint(0xFFDF))
        assertFalse(ScanConfig.isFullwidthCodePoint(0xFFE7))
        assertTrue(ScanConfig.containsFullwidth("（"))
        assertFalse(ScanConfig.containsFullwidth("中文abc"))
    }
}
