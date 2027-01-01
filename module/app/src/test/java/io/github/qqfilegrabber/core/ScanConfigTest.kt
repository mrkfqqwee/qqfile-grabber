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
    ) = FileEntry(
        fileId = "fid-" + name,
        name = name,
        folderId = "/",
        size = size,
        busId = 102,
        uploader = uploader,
        uploadTimeSec = uploadTimeSec,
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
}
