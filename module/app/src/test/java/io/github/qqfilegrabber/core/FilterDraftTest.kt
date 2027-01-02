package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterDraftTest {

    private val sample = FilterDraft(
        types = setOf(FileCategory.DOC, FileCategory.IMAGE),
        customExts = "sai, blend",
        noExt = true,
        excludeExts = "png, zip",
        keyword = "数学 答案=1",
        excludeKeyword = "草稿",
        pathKeyword = "资料 2024",
        uploaderKeyword = "张三",
        minMb = "0.5",
        maxMb = "200",
        days = "30",
        recursive = false,
    )

    @Test
    fun encodeDecode_roundTrip() {
        assertEquals(sample, FilterDraft.decode(sample.encode()))
    }

    @Test
    fun default_roundTrip_and_emptyInputs() {
        assertEquals(FilterDraft(), FilterDraft.decode(FilterDraft().encode()))
        assertEquals(FilterDraft(), FilterDraft.decode(null))
        assertEquals(FilterDraft(), FilterDraft.decode(""))
        assertEquals(FilterDraft(), FilterDraft.decode("   \n  \n"))
        // 默认草稿 = 全类型勾选、递归开、其它全空
        assertEquals(FileCategory.values().toSet(), FilterDraft().types)
        assertTrue(FilterDraft().recursive)
        assertFalse(FilterDraft().noExt)
    }

    @Test
    fun decode_ignoresGarbageLines_andUnknownKeys() {
        val raw = "garbage-no-equals\n=onlyvalue\nunknownKey=1\n\n  \nkeyword=讲义\nnotAKey\n"
        val d = FilterDraft.decode(raw)
        assertEquals("讲义", d.keyword)
        assertEquals(FilterDraft().types, d.types)
        assertEquals(FilterDraft().recursive, d.recursive)
    }

    @Test
    fun decode_types_handlesKeysInvalidAndEmpty() {
        assertEquals(setOf(FileCategory.DOC, FileCategory.IMAGE), FilterDraft.decode("types=doc,image,bogus, ,").types)
        assertEquals(emptySet<FileCategory>(), FilterDraft.decode("types=").types)   // 全不选
        assertEquals(FileCategory.values().toSet(), FilterDraft.decode("types=" + FileCategory.values().joinToString(",") { it.key }).types)
    }

    @Test
    fun decode_booleans() {
        val d = FilterDraft.decode("noExt=true\nrecursive=false")
        assertTrue(d.noExt)
        assertFalse(d.recursive)
        val d2 = FilterDraft.decode("noExt=yes\nrecursive=1")
        assertFalse(d2.noExt)
        assertFalse(d2.recursive)
    }

    @Test
    fun encode_replacesNewlinesInValues() {
        val d = FilterDraft(keyword = "a\nb", excludeKeyword = "c\r\nd")
        val back = FilterDraft.decode(d.encode())
        assertEquals("a b", back.keyword)
        assertEquals("c  d", back.excludeKeyword)
        // 换行清洗后还是单行，不会把一条记录拆坏
        assertEquals(FilterDraft().types, back.types)
        assertTrue(back.recursive)
    }

    @Test
    fun valuesWithEqualsSigns_surviveRoundTrip() {
        val d = FilterDraft(keyword = "k=v=x", pathKeyword = "a=b", uploaderKeyword = "===")
        val back = FilterDraft.decode(d.encode())
        assertEquals("k=v=x", back.keyword)
        assertEquals("a=b", back.pathKeyword)
        assertEquals("===", back.uploaderKeyword)
    }

    // ---------- v1.0.8：新增字段 + 老草稿兼容 ----------

    @Test
    fun v108Fields_roundTrip_andOldDraftDefaults() {
        val d = FilterDraft(
            excludeUploaderKeyword = "广告 李四",
            excludePathKeyword = "旧版",
            maxResults = "50",
            maxTotalMb = "512",
            sortMode = "size_desc",
            dedupe = true,
            concurrency = "4",
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals("广告 李四", back.excludeUploaderKeyword)
        assertEquals("旧版", back.excludePathKeyword)
        assertEquals("50", back.maxResults)
        assertEquals("512", back.maxTotalMb)
        assertEquals("size_desc", back.sortMode)
        assertTrue(back.dedupe)
        assertEquals("4", back.concurrency)
        assertEquals(FilterDraft().types, back.types)

        // 老版本草稿（没有新 key）：新字段回退默认值
        val old = "types=doc,image\nkeyword=讲义\nrecursive=true\n"
        val od = FilterDraft.decode(old)
        assertEquals("讲义", od.keyword)
        assertEquals("", od.excludeUploaderKeyword)
        assertEquals("", od.excludePathKeyword)
        assertEquals("", od.maxResults)
        assertEquals("", od.maxTotalMb)
        assertEquals("", od.sortMode)
        assertFalse(od.dedupe)
        assertEquals("2", od.concurrency)
    }

    // ---------- v1.1.0：新增字段 + 老草稿兼容 ----------

    @Test
    fun v110Fields_roundTrip_andOldDraftDefaults() {
        val d = FilterDraft(
            wildcard = true,
            keywordAll = true,
            olderDays = "30",
            dirLayout = "uploader",
            forceRedownload = true,
        )
        val back = FilterDraft.decode(d.encode())
        assertTrue(back.wildcard)
        assertTrue(back.keywordAll)
        assertEquals("30", back.olderDays)
        assertEquals("uploader", back.dirLayout)
        assertTrue(back.forceRedownload)
        assertEquals(FilterDraft().types, back.types)

        // 老草稿（v1.0.9 及之前，没有新 key）：新字段回退默认值
        val old = "types=doc,image\nkeyword=讲义\nrecursive=true\n"
        val od = FilterDraft.decode(old)
        assertFalse(od.wildcard)
        assertFalse(od.keywordAll)
        assertEquals("", od.olderDays)
        assertEquals("category", od.dirLayout)
        assertFalse(od.forceRedownload)

        // 不认识的目录结构 / 非布尔值：安全回退
        val bad = FilterDraft.decode("dirLayout=bogus\nwildcard=yes\nforceRedownload=1\n")
        assertEquals("category", bad.dirLayout)
        assertFalse(bad.wildcard)
        assertFalse(bad.forceRedownload)
    }

    // ---------- v1.2.0 新增 5 个字段 ----------

    @Test
    fun v120Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            pruneKeywords = "备份 旧版",
            skipEmpty = true,
            onlyNew = true,
            autoRetry = "2",
            speedLimitKbps = "500",
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals("备份 旧版", back.pruneKeywords)
        assertTrue(back.skipEmpty)
        assertTrue(back.onlyNew)
        assertEquals("2", back.autoRetry)
        assertEquals("500", back.speedLimitKbps)

        // 默认草稿
        assertEquals("", FilterDraft().pruneKeywords)
        assertFalse(FilterDraft().skipEmpty)
        assertFalse(FilterDraft().onlyNew)
        assertEquals("0", FilterDraft().autoRetry)
        assertEquals("", FilterDraft().speedLimitKbps)

        // 老草稿（没有 v1.2.0 的 key）：走默认值
        val old = FilterDraft.decode("types=doc\nkeyword=讲义\nrecursive=true\n")
        assertEquals("", old.pruneKeywords)
        assertFalse(old.skipEmpty)
        assertFalse(old.onlyNew)
        assertEquals("0", old.autoRetry)
        assertEquals("", old.speedLimitKbps)
    }

    // ---------- v1.3.0 新增 2 个字段 ----------

    @Test
    fun v130Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(maxDepth = "3", maxScanSeconds = "120")
        val back = FilterDraft.decode(d.encode())
        assertEquals("3", back.maxDepth)
        assertEquals("120", back.maxScanSeconds)

        // 默认草稿
        assertEquals("", FilterDraft().maxDepth)
        assertEquals("", FilterDraft().maxScanSeconds)

        // 老草稿（没有 v1.3.0 的 key）：走默认值
        val old = FilterDraft.decode("types=doc\npruneKeywords=备份\nspeedLimitKbps=500\n")
        assertEquals("", old.maxDepth)
        assertEquals("", old.maxScanSeconds)
        assertEquals("备份", old.pruneKeywords)
    }

    // ---------- v1.3.2 新增 2 个字段 ----------

    @Test
    fun v132Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(autoExportFailures = true, filePrefix = "{群名}_")
        val back = FilterDraft.decode(d.encode())
        assertTrue(back.autoExportFailures)
        assertEquals("{群名}_", back.filePrefix)

        // 默认草稿
        assertFalse(FilterDraft().autoExportFailures)
        assertEquals("", FilterDraft().filePrefix)

        // 老草稿（没有 v1.3.2 的 key）：走默认值
        val old = FilterDraft.decode("types=doc\nmaxDepth=3\n")
        assertFalse(old.autoExportFailures)
        assertEquals("", old.filePrefix)
        assertEquals("3", old.maxDepth)
        // 非法布尔值按 false
        val badBool = FilterDraft.decode("autoExportFailures=bogus\nfilePrefix=p_\n")
        assertFalse(badBool.autoExportFailures)
        assertEquals("p_", badBool.filePrefix)
    }

    // ---------- v1.3.4 新增 7 个字段 ----------

    @Test
    fun v134Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            dirTemplate = "{分类}/{年月}",
            perGroupLimit = "5",
            verifyMd5 = true,
            keywordMode = NameMatchMode.SUFFIX.key,
            dedupeKeep = DedupeKeep.NEWEST.key,
            afterDate = "2026-09-01",
            beforeDate = "2026-12-31",
        )
        assertEquals(d, FilterDraft.decode(d.encode()))
        // 默认值与老草稿（没有 v1.3.4 的 key）走同一套默认
        val old = FilterDraft.decode("types=doc\nfilePrefix=p_\n")
        assertEquals("", old.dirTemplate)
        assertEquals("", old.perGroupLimit)
        assertFalse(old.verifyMd5)
        assertEquals("contains", old.keywordMode)
        assertEquals("first", old.dedupeKeep)
        assertEquals("", old.afterDate)
        assertEquals("", old.beforeDate)
        // 非法枚举值归一化为默认
        val bad = FilterDraft.decode("keywordMode=bogus\ndedupeKeep=bogus\nverifyMd5=maybe\n")
        assertEquals("contains", bad.keywordMode)
        assertEquals("first", bad.dedupeKeep)
        assertFalse(bad.verifyMd5)
    }

    // ---------- v1.4.0 新增 7 个字段 ----------

    @Test
    fun v140Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            fileNameTemplate = "{日期}_{上传者}_{原名}",
            minDownloadTimes = "10",
            skipDead = true,
            nfkc = true,
            perGroupMaxMb = "2048",
            wifiOnly = true,
            chargeOnly = true,
        )
        assertEquals(d, FilterDraft.decode(d.encode()))
        // 默认值
        val def = FilterDraft()
        assertEquals("", def.fileNameTemplate)
        assertEquals("", def.minDownloadTimes)
        assertFalse(def.skipDead)
        assertFalse(def.nfkc)
        assertEquals("", def.perGroupMaxMb)
        assertFalse(def.wifiOnly)
        assertFalse(def.chargeOnly)
        // 老草稿（没有 v1.4.0 的 key）：走默认值
        val old = FilterDraft.decode("types=doc\nfileNameTemplateIgnored=1\nkeyword=讲义\n")
        assertEquals("", old.fileNameTemplate)
        assertEquals("", old.minDownloadTimes)
        assertFalse(old.skipDead)
        assertFalse(old.nfkc)
        assertEquals("", old.perGroupMaxMb)
        assertFalse(old.wifiOnly)
        assertFalse(old.chargeOnly)
        assertEquals("讲义", old.keyword)
        // 非法布尔值按 false
        val bad = FilterDraft.decode("skipDead=yes\nnfkc=1\nwifiOnly=bogus\nchargeOnly=bogus\n")
        assertFalse(bad.skipDead)
        assertFalse(bad.nfkc)
        assertFalse(bad.wifiOnly)
        assertFalse(bad.chargeOnly)
    }

    // ---------- v1.4.2 新增 8 个字段 ----------

    @Test
    fun v142Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            maxDownloadTimes = "99",
            recentHours = "12",
            minNameLen = "3",
            maxNameLen = "80",
            excludeNoExt = true,
            dedupeByName = true,
            autoCleanParts = true,
            onlyAdded = true,
        )
        assertEquals(d, FilterDraft.decode(d.encode()))
        // 默认值
        val def = FilterDraft()
        assertEquals("", def.maxDownloadTimes)
        assertEquals("", def.recentHours)
        assertEquals("", def.minNameLen)
        assertEquals("", def.maxNameLen)
        assertFalse(def.excludeNoExt)
        assertFalse(def.dedupeByName)
        assertFalse(def.autoCleanParts)
        assertFalse(def.onlyAdded)
        // 老草稿（没有 v1.4.2 的 key）：走默认值
        val old = FilterDraft.decode("types=doc\nminDownloadTimes=10\nperGroupMaxMb=1024\nkeyword=讲义\n")
        assertEquals("", old.maxDownloadTimes)
        assertEquals("", old.recentHours)
        assertEquals("", old.minNameLen)
        assertEquals("", old.maxNameLen)
        assertFalse(old.excludeNoExt)
        assertFalse(old.dedupeByName)
        assertFalse(old.autoCleanParts)
        assertFalse(old.onlyAdded)
        assertEquals("讲义", old.keyword)
        // 非法布尔值按 false
        val bad = FilterDraft.decode("excludeNoExt=yes\ndedupeByName=1\nautoCleanParts=bogus\nonlyAdded=bogus\n")
        assertFalse(bad.excludeNoExt)
        assertFalse(bad.dedupeByName)
        assertFalse(bad.autoCleanParts)
        assertFalse(bad.onlyAdded)
    }

    // ---------- v1.4.4 新增 7 个字段 ----------

    @Test
    fun v144Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            duplicatesOnly = true,
            duplicatesByMd5 = true,
            requireMd5 = true,
            nameHasDigit = true,
            nameHasCjk = true,
            skipRootFiles = true,
            skipUnknownTime = true,
        )
        assertEquals(d, FilterDraft.decode(d.encode()))
        // 默认值
        val def = FilterDraft()
        assertFalse(def.duplicatesOnly)
        assertFalse(def.duplicatesByMd5)
        assertFalse(def.requireMd5)
        assertFalse(def.nameHasDigit)
        assertFalse(def.nameHasCjk)
        assertFalse(def.skipRootFiles)
        assertFalse(def.skipUnknownTime)
        // 老草稿（没有 v1.4.4 的 key）：走默认值
        val old = FilterDraft.decode("types=doc\nonlyAdded=true\nexcludeNoExt=true\nkeyword=讲义\n")
        assertEquals("讲义", old.keyword)
        assertFalse(old.duplicatesOnly)
        assertFalse(old.duplicatesByMd5)
        assertFalse(old.requireMd5)
        assertFalse(old.nameHasDigit)
        assertFalse(old.nameHasCjk)
        assertFalse(old.skipRootFiles)
        assertFalse(old.skipUnknownTime)
        // 非法布尔值按 false
        val bad = FilterDraft.decode("duplicatesOnly=yes\nduplicatesByMd5=1\nrequireMd5=bogus\nnameHasDigit=bogus\nnameHasCjk=yes\nskipRootFiles=1\nskipUnknownTime=bogus\n")
        assertFalse(bad.duplicatesOnly)
        assertFalse(bad.duplicatesByMd5)
        assertFalse(bad.requireMd5)
        assertFalse(bad.nameHasDigit)
        assertFalse(bad.nameHasCjk)
        assertFalse(bad.skipRootFiles)
        assertFalse(bad.skipUnknownTime)
    }

    // ---------- v1.4.6 新增 3 个字段 ----------

    @Test
    fun v146Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(nameHasLetter = true, excludeNameCjk = true, excludeNameDigit = true)
        assertEquals(d, FilterDraft.decode(d.encode()))
        val def = FilterDraft()
        assertFalse(def.nameHasLetter)
        assertFalse(def.excludeNameCjk)
        assertFalse(def.excludeNameDigit)
        val old = FilterDraft.decode("types=doc\nskipUnknownTime=true\nkeyword=讲义\n")
        assertEquals("讲义", old.keyword)
        assertFalse(old.nameHasLetter)
        assertFalse(old.excludeNameCjk)
        assertFalse(old.excludeNameDigit)
        val bad = FilterDraft.decode("nameHasLetter=yes\nexcludeNameCjk=1\nexcludeNameDigit=bogus\n")
        assertFalse(bad.nameHasLetter)
        assertFalse(bad.excludeNameCjk)
        assertFalse(bad.excludeNameDigit)
    }

    // ---------- v1.4.8 新增 ----------

    @Test
    fun v148Fields_roundTrip_andOldDraftDefaults() {
        val d = FilterDraft(
            nameRegex = "^第[0-9]+课.*\\.pdf$",
            keywordBaseNameOnly = true,
            uploadHourStart = "22",
            uploadHourEnd = "6",
            minFolderDepth = "1",
            maxFolderDepth = "3",
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertEquals("^第[0-9]+课.*\\.pdf$", back.nameRegex)
        assertTrue(back.keywordBaseNameOnly)
        assertEquals("22", back.uploadHourStart)
        assertEquals("6", back.uploadHourEnd)
        assertEquals("1", back.minFolderDepth)
        assertEquals("3", back.maxFolderDepth)
        // 老草稿（没有 v1.4.8 行）解码后新字段回默认值
        val old = FilterDraft.decode("types=doc\nkeyword=数学\nrecursive=false\n")
        assertEquals("", old.nameRegex)
        assertFalse(old.keywordBaseNameOnly)
        assertEquals("", old.uploadHourStart)
        assertEquals("", old.uploadHourEnd)
        assertEquals("", old.minFolderDepth)
        assertEquals("", old.maxFolderDepth)
        // 正则里的等号和逗号能原样保留
        val eq = FilterDraft(nameRegex = "a=b,c", keywordBaseNameOnly = true)
        val eqBack = FilterDraft.decode(eq.encode())
        assertEquals("a=b,c", eqBack.nameRegex)
        assertTrue(eqBack.keywordBaseNameOnly)
    }

    @Test
    fun v149_excludeNameRegexAndUploadWeekdays_roundTrip_andOldDraftDefaults() {
        val d = FilterDraft(excludeNameRegex = "^临时|备份$", uploadWeekdays = "1,3,5")
        val back = FilterDraft.decode(d.encode())
        assertEquals("^临时|备份$", back.excludeNameRegex)
        assertEquals("1,3,5", back.uploadWeekdays)
        // 老草稿没有新 key 时回默认值（空 = 不限）
        val old = FilterDraft.decode("types=doc\nnameRegex=^第[0-9]+课\n")
        assertEquals("", old.excludeNameRegex)
        assertEquals("", old.uploadWeekdays)
    }

    @Test
    fun v150_pathRegexExcludeUploaderRegexUploadYears_roundTrip_andOldDraftDefaults() {
        val d = FilterDraft(
            pathRegex = "资料|2024",
            excludeUploaderRegex = "bot|测试",
            uploadYears = "2024-2026,2028",
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertEquals("资料|2024", back.pathRegex)
        assertEquals("bot|测试", back.excludeUploaderRegex)
        assertEquals("2024-2026,2028", back.uploadYears)
        // 老草稿没有 v1.5.0 的 key 时回默认值（空 = 不限）
        val old = FilterDraft.decode("types=doc\nexcludeNameRegex=^临时\n")
        assertEquals("", old.pathRegex)
        assertEquals("", old.excludeUploaderRegex)
        assertEquals("", old.uploadYears)
    }

// ---------- v1.6.0 新增 5 个字段 ----------

    @Test
    fun v160Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            excludePathRegex = "旧版|备份",
            uploaderRegex = "张三|老师",
            uploadMonths = "1-3,12",
            onlyUnknownTime = true,
            autoExportSummary = true,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertEquals("旧版|备份", back.excludePathRegex)
        assertEquals("张三|老师", back.uploaderRegex)
        assertEquals("1-3,12", back.uploadMonths)
        assertTrue(back.onlyUnknownTime)
        assertTrue(back.autoExportSummary)
        // 老草稿没有 v1.6.0 的 key 时回默认值
        val old = FilterDraft.decode("types=doc\nuploadYears=2024-2026\nkeyword=讲义\n")
        assertEquals("", old.excludePathRegex)
        assertEquals("", old.uploaderRegex)
        assertEquals("", old.uploadMonths)
        assertFalse(old.onlyUnknownTime)
        assertFalse(old.autoExportSummary)
        // 非法布尔值按 false
        val bad = FilterDraft.decode("onlyUnknownTime=yes\nautoExportSummary=1\nexcludePathRegex=旧版\n")
        assertFalse(bad.onlyUnknownTime)
        assertFalse(bad.autoExportSummary)
        assertEquals("旧版", bad.excludePathRegex)
    }


    // ---------- v1.7.0 新增 5 个字段 ----------

    @Test
    fun v170Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            excludeYears = "2023,2024",
            excludeMonths = "7-8",
            excludeWeekdays = "周六~周日",
            excludeNameLetter = true,
            autoExportHtmlReport = true,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertEquals("2023,2024", back.excludeYears)
        assertEquals("7-8", back.excludeMonths)
        assertEquals("周六~周日", back.excludeWeekdays)
        assertTrue(back.excludeNameLetter)
        assertTrue(back.autoExportHtmlReport)
        // 老草稿没有 v1.7.0 的 key 时回默认值（空串 / false）
        val old = FilterDraft.decode("types=doc\nautoExportSummary=true\n")
        assertEquals("", old.excludeYears)
        assertEquals("", old.excludeMonths)
        assertEquals("", old.excludeWeekdays)
        assertFalse(old.excludeNameLetter)
        assertFalse(old.autoExportHtmlReport)
        // 非法布尔值按 false；文本值原样保留
        val bad = FilterDraft.decode("excludeNameLetter=yes\nautoExportHtmlReport=1\nexcludeYears=2024\n")
        assertFalse(bad.excludeNameLetter)
        assertFalse(bad.autoExportHtmlReport)
        assertEquals("2024", bad.excludeYears)
    }

    // ---------- v1.7.1 新增 6 个字段 ----------

    @Test
    fun v171Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            excludeHourStart = "22",
            excludeHourEnd = "6",
            excludeAfterDate = "2026-12-01",
            excludeBeforeDate = "2026-12-31",
            excludeMinNameLen = "3",
            excludeMaxNameLen = "20",
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertEquals("22", back.excludeHourStart)
        assertEquals("6", back.excludeHourEnd)
        assertEquals("2026-12-01", back.excludeAfterDate)
        assertEquals("2026-12-31", back.excludeBeforeDate)
        assertEquals("3", back.excludeMinNameLen)
        assertEquals("20", back.excludeMaxNameLen)
        val old = FilterDraft.decode("types=doc\nautoExportHtmlReport=true\n")
        assertEquals("", old.excludeHourStart)
        assertEquals("", old.excludeHourEnd)
        assertEquals("", old.excludeAfterDate)
        assertEquals("", old.excludeBeforeDate)
        assertEquals("", old.excludeMinNameLen)
        assertEquals("", old.excludeMaxNameLen)
        val bad = FilterDraft.decode("excludeHourStart=abc\nexcludeMinNameLen=-1\n")
        assertEquals("abc", bad.excludeHourStart)
        assertEquals("-1", bad.excludeMinNameLen)
    }

    // ---------- v1.7.3 新增 3 个字段 ----------

    @Test
    fun v173Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            strictExtMatch = true,
            keywordCaseSensitive = true,
            excludeKeywordAll = true,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.strictExtMatch)
        assertTrue(back.keywordCaseSensitive)
        assertTrue(back.excludeKeywordAll)
        // 老草稿没有 v1.7.3 的 key 时三个开关都回 false
        val old = FilterDraft.decode("types=doc\nexcludeMaxNameLen=20\n")
        assertFalse(old.strictExtMatch)
        assertFalse(old.keywordCaseSensitive)
        assertFalse(old.excludeKeywordAll)
        // 非 true 的布尔值一律按 false
        val bad = FilterDraft.decode("strictExtMatch=1\nkeywordCaseSensitive=yes\nexcludeKeywordAll=true\n")
        assertFalse(bad.strictExtMatch)
        assertFalse(bad.keywordCaseSensitive)
        assertTrue(bad.excludeKeywordAll)
    }

// ---------- v1.7.5 新增 4 个字段 ----------

    @Test
    fun v175Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            onlyEmpty = true,
            skipHidden = true,
            nameStartsWithDigit = true,
            pathUploaderAll = true,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.onlyEmpty)
        assertTrue(back.skipHidden)
        assertTrue(back.nameStartsWithDigit)
        assertTrue(back.pathUploaderAll)
        // 老草稿没有 v1.7.5 的 key 时四个开关都回 false
        val old = FilterDraft.decode("types=doc\nexcludeKeywordAll=true\n")
        assertFalse(old.onlyEmpty)
        assertFalse(old.skipHidden)
        assertFalse(old.nameStartsWithDigit)
        assertFalse(old.pathUploaderAll)
        // 非 true 的布尔值按 false
        val bad = FilterDraft.decode("onlyEmpty=1\nskipHidden=yes\nnameStartsWithDigit=true\npathUploaderAll=yes\n")
        assertFalse(bad.onlyEmpty)
        assertFalse(bad.skipHidden)
        assertTrue(bad.nameStartsWithDigit)
        assertFalse(bad.pathUploaderAll)
    }

// ---------- v1.7.7 新增 5 个字段 ----------

    @Test
    fun v177Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            nameHasSpace = true,
            excludeNameSpace = true,
            nameEndsWithDigit = true,
            excludeMinMb = "1.5",
            excludeMaxMb = "200",
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.nameHasSpace)
        assertTrue(back.excludeNameSpace)
        assertTrue(back.nameEndsWithDigit)
        assertEquals("1.5", back.excludeMinMb)
        assertEquals("200", back.excludeMaxMb)
        // 老草稿没有 v1.7.7 的 key 时三个开关回 false、两个输入框回空串
        val old = FilterDraft.decode("types=doc\npathUploaderAll=true\n")
        assertFalse(old.nameHasSpace)
        assertFalse(old.excludeNameSpace)
        assertFalse(old.nameEndsWithDigit)
        assertEquals("", old.excludeMinMb)
        assertEquals("", old.excludeMaxMb)
        // 非 true 的布尔值按 false
        val bad = FilterDraft.decode("nameHasSpace=1\nexcludeNameSpace=yes\nnameEndsWithDigit=true\n")
        assertFalse(bad.nameHasSpace)
        assertFalse(bad.excludeNameSpace)
        assertTrue(bad.nameEndsWithDigit)
    }

    // ---------- v1.7.8 新增 4 个开关 ----------

    @Test
    fun v178Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            nameEndsWithLetter = true,
            excludeNameEndsWithLetter = false,
            excludeNameStartsWithDigit = true,
            nameEndsWithCjk = true,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.nameEndsWithLetter)
        assertFalse(back.excludeNameEndsWithLetter)
        assertTrue(back.excludeNameStartsWithDigit)
        assertTrue(back.nameEndsWithCjk)
        val old = FilterDraft.decode("types=doc\nnameHasSpace=true\n")
        assertFalse(old.nameEndsWithLetter)
        assertFalse(old.excludeNameEndsWithLetter)
        assertFalse(old.excludeNameStartsWithDigit)
        assertFalse(old.nameEndsWithCjk)
        assertTrue(old.nameHasSpace)
        val bad = FilterDraft.decode("nameEndsWithLetter=1\nexcludeNameEndsWithLetter=yes\nnameEndsWithCjk=true\n")
        assertFalse(bad.nameEndsWithLetter)
        assertFalse(bad.excludeNameEndsWithLetter)
        assertTrue(bad.nameEndsWithCjk)
    }

    // ---------- v1.7.10 新增 4 个开关 ----------

    @Test
    fun v1710Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            nameStartsWithLetter = true,
            excludeNameStartsWithLetter = false,
            excludeNameEndsWithCjk = true,
            excludeNameEndsWithDigit = false,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.nameStartsWithLetter)
        assertFalse(back.excludeNameStartsWithLetter)
        assertTrue(back.excludeNameEndsWithCjk)
        assertFalse(back.excludeNameEndsWithDigit)
        val old = FilterDraft.decode("types=doc\nnameEndsWithCjk=true\n")
        assertFalse(old.nameStartsWithLetter)
        assertFalse(old.excludeNameStartsWithLetter)
        assertFalse(old.excludeNameEndsWithCjk)
        assertFalse(old.excludeNameEndsWithDigit)
        assertTrue(old.nameEndsWithCjk)
        val bad = FilterDraft.decode("nameStartsWithLetter=1\nexcludeNameStartsWithLetter=yes\nexcludeNameEndsWithDigit=true\n")
        assertFalse(bad.nameStartsWithLetter)
        assertFalse(bad.excludeNameStartsWithLetter)
        assertTrue(bad.excludeNameEndsWithDigit)
    }

    // ---------- v1.7.12 新增 5 个字段 ----------

    @Test
    fun v1712Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            keywordMinHits = "2",
            excludeKeywordMinHits = "3",
            extAll = true,
            excludeMinFolderDepth = "1",
            excludeMaxFolderDepth = "2",
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertEquals("2", back.keywordMinHits)
        assertEquals("3", back.excludeKeywordMinHits)
        assertTrue(back.extAll)
        assertEquals("1", back.excludeMinFolderDepth)
        assertEquals("2", back.excludeMaxFolderDepth)
        // 老草稿没有这些 key → 默认值（不新增任何限制）
        val old = FilterDraft.decode("types=doc\nkeyword=讲义\n")
        assertEquals("", old.keywordMinHits)
        assertEquals("", old.excludeKeywordMinHits)
        assertFalse(old.extAll)
        assertEquals("", old.excludeMinFolderDepth)
        assertEquals("", old.excludeMaxFolderDepth)
        assertEquals("讲义", old.keyword)
        // 旧草稿里本来就有同名字段（keywordAll）不会被误当成新字段
        val oldAll = FilterDraft.decode("keywordAll=true\n")
        assertTrue(oldAll.keywordAll)
        assertEquals("", oldAll.keywordMinHits)
        // 非法布尔按 false
        val bad = FilterDraft.decode("extAll=yes\n")
        assertFalse(bad.extAll)
    }

    // ---------- v1.7.14 新增 3 个字段 ----------

    @Test
    fun v1714Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(nameStartsWithCjk = true, excludeNameStartsWithCjk = true, onlyRootFiles = true)
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.nameStartsWithCjk)
        assertTrue(back.excludeNameStartsWithCjk)
        assertTrue(back.onlyRootFiles)
        // 老草稿没有这些 key → 默认 false（不新增任何限制），其余字段照常恢复
        val old = FilterDraft.decode("types=doc\nkeyword=讲义\nskipRootFiles=true\n")
        assertFalse(old.nameStartsWithCjk)
        assertFalse(old.excludeNameStartsWithCjk)
        assertFalse(old.onlyRootFiles)
        assertTrue(old.skipRootFiles)
        assertEquals("讲义", old.keyword)
        // 非法布尔按 false
        val bad = FilterDraft.decode("nameStartsWithCjk=yes\nexcludeNameStartsWithCjk=1\nonlyRootFiles=true\n")
        assertFalse(bad.nameStartsWithCjk)
        assertFalse(bad.excludeNameStartsWithCjk)
        assertTrue(bad.onlyRootFiles)
    }


    // ---------- v1.7.18 新增 4 个字段 ----------

    @Test
    fun v1718Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            extMinHits = "2",
            excludeExtMinHits = "1",
            nameContainsUploader = true,
            excludeNameContainsUploader = false,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertEquals("2", back.extMinHits)
        assertEquals("1", back.excludeExtMinHits)
        assertTrue(back.nameContainsUploader)
        assertFalse(back.excludeNameContainsUploader)
        // 老草稿没有这些 key → 默认不新增限制
        val old = FilterDraft.decode("types=doc\ncustomExts=pdf\n")
        assertEquals("", old.extMinHits)
        assertEquals("", old.excludeExtMinHits)
        assertFalse(old.nameContainsUploader)
        assertFalse(old.excludeNameContainsUploader)
        assertEquals("pdf", old.customExts)
        // 非法布尔按 false
        val bad = FilterDraft.decode("nameContainsUploader=yes\nexcludeNameContainsUploader=1\n")
        assertFalse(bad.nameContainsUploader)
        assertFalse(bad.excludeNameContainsUploader)
    }

    // ---------- v1.7.19 新增 5 个字段 ----------

    @Test
    fun v1719Fields_roundTrip_and_oldDraftDefaults() {
        val d = FilterDraft(
            nameContainsGroup = true,
            excludeNameContainsGroup = false,
            requireUploader = true,
            minBaseNameLen = "3",
            maxBaseNameLen = "12",
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.nameContainsGroup)
        assertFalse(back.excludeNameContainsGroup)
        assertTrue(back.requireUploader)
        assertEquals("3", back.minBaseNameLen)
        assertEquals("12", back.maxBaseNameLen)
        // 老草稿没有这些 key → 默认不新增限制，其余字段照常恢复
        val old = FilterDraft.decode("types=doc\nkeyword=讲义\n")
        assertFalse(old.nameContainsGroup)
        assertFalse(old.excludeNameContainsGroup)
        assertFalse(old.requireUploader)
        assertEquals("", old.minBaseNameLen)
        assertEquals("", old.maxBaseNameLen)
        assertEquals("讲义", old.keyword)
        // 非法布尔按 false；数字文本原样保存由界面校验拦截
        val bad = FilterDraft.decode("nameContainsGroup=yes\nexcludeNameContainsGroup=1\nrequireUploader=0\nminBaseNameLen=abc\n")
        assertFalse(bad.nameContainsGroup)
        assertFalse(bad.excludeNameContainsGroup)
        assertFalse(bad.requireUploader)
        assertEquals("abc", bad.minBaseNameLen)
    }

    @Test
    fun v1721GroupCodeFields_roundTrip_andOldDraftDefaults() {
        val d = FilterDraft(
            nameContainsGroupCode = true,
            excludeNameContainsGroupCode = false,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.nameContainsGroupCode)
        assertFalse(back.excludeNameContainsGroupCode)
        // 老草稿没有这些 key → 默认关闭
        val old = FilterDraft.decode("types=doc\nkeyword=讲义\n")
        assertFalse(old.nameContainsGroupCode)
        assertFalse(old.excludeNameContainsGroupCode)
        assertEquals("讲义", old.keyword)
        // 非法布尔按 false
        val bad = FilterDraft.decode("nameContainsGroupCode=yes\nexcludeNameContainsGroupCode=1\n")
        assertFalse(bad.nameContainsGroupCode)
        assertFalse(bad.excludeNameContainsGroupCode)
    }

    @Test
    fun v1723BaseDigitFields_roundTrip_andOldDraftDefaults() {
        val d = FilterDraft(nameBaseAllDigits = true, excludeNameBaseAllDigits = false)
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.nameBaseAllDigits)
        assertFalse(back.excludeNameBaseAllDigits)
        val d2 = FilterDraft(nameBaseAllDigits = false, excludeNameBaseAllDigits = true)
        val back2 = FilterDraft.decode(d2.encode())
        assertEquals(d2, back2)
        assertFalse(back2.nameBaseAllDigits)
        assertTrue(back2.excludeNameBaseAllDigits)
        // 老草稿没有这些 key → 默认关闭，其余照常恢复
        val old = FilterDraft.decode("types=doc\nkeyword=讲义\n")
        assertFalse(old.nameBaseAllDigits)
        assertFalse(old.excludeNameBaseAllDigits)
        assertEquals("讲义", old.keyword)
        // 非法布尔按 false
        val bad = FilterDraft.decode("nameBaseAllDigits=yes\nexcludeNameBaseAllDigits=1\n")
        assertFalse(bad.nameBaseAllDigits)
        assertFalse(bad.excludeNameBaseAllDigits)
    }

    @Test
    fun v1724BaseCjkAndLetterFields_roundTrip_andOldDraftDefaults() {
        val d = FilterDraft(
            nameBaseAllCjk = true, excludeNameBaseAllCjk = false,
            nameBaseAllLetter = false, excludeNameBaseAllLetter = true,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.nameBaseAllCjk)
        assertFalse(back.excludeNameBaseAllCjk)
        assertFalse(back.nameBaseAllLetter)
        assertTrue(back.excludeNameBaseAllLetter)
        // 老草稿没有这些 key → 默认关闭，其余照常恢复
        val old = FilterDraft.decode("types=doc\nkeyword=讲义\n")
        assertFalse(old.nameBaseAllCjk)
        assertFalse(old.excludeNameBaseAllCjk)
        assertFalse(old.nameBaseAllLetter)
        assertFalse(old.excludeNameBaseAllLetter)
        assertEquals("讲义", old.keyword)
        // 非法布尔按 false
        val bad = FilterDraft.decode(
            "nameBaseAllCjk=yes\nexcludeNameBaseAllCjk=1\nnameBaseAllLetter=2\nexcludeNameBaseAllLetter=true\n",
        )
        assertFalse(bad.nameBaseAllCjk)
        assertFalse(bad.excludeNameBaseAllCjk)
        assertFalse(bad.nameBaseAllLetter)
        assertTrue(bad.excludeNameBaseAllLetter)
    }

    @Test
    fun v1725_baseAlnumAndCjkLetterFields_roundTrip_andOldDraftDefaults() {
        val d = FilterDraft(
            nameBaseAllAlnum = true, excludeNameBaseAllAlnum = false,
            nameBaseAllCjkLetter = false, excludeNameBaseAllCjkLetter = true,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertTrue(back.nameBaseAllAlnum)
        assertFalse(back.excludeNameBaseAllAlnum)
        assertFalse(back.nameBaseAllCjkLetter)
        assertTrue(back.excludeNameBaseAllCjkLetter)
        val old = FilterDraft.decode("types=doc\nkeyword=讲义\n")
        assertFalse(old.nameBaseAllAlnum)
        assertFalse(old.excludeNameBaseAllAlnum)
        assertFalse(old.nameBaseAllCjkLetter)
        assertFalse(old.excludeNameBaseAllCjkLetter)
        assertEquals("讲义", old.keyword)
        val bad = FilterDraft.decode(
            "nameBaseAllAlnum=yes\nexcludeNameBaseAllAlnum=1\nnameBaseAllCjkLetter=2\nexcludeNameBaseAllCjkLetter=true\n",
        )
        assertFalse(bad.nameBaseAllAlnum)
        assertFalse(bad.excludeNameBaseAllAlnum)
        assertFalse(bad.nameBaseAllCjkLetter)
        assertTrue(bad.excludeNameBaseAllCjkLetter)
    }


    @Test
    fun v1727_extLenAndFullwidthFields_roundTrip_andOldDraftDefaults() {
        val d = FilterDraft(
            minExtLen = "2", maxExtLen = "8",
            nameHasFullwidth = true, excludeNameHasFullwidth = false,
        )
        val back = FilterDraft.decode(d.encode())
        assertEquals(d, back)
        assertEquals("2", back.minExtLen)
        assertEquals("8", back.maxExtLen)
        assertTrue(back.nameHasFullwidth)
        assertFalse(back.excludeNameHasFullwidth)
        val d2 = FilterDraft(nameHasFullwidth = false, excludeNameHasFullwidth = true)
        val back2 = FilterDraft.decode(d2.encode())
        assertEquals(d2, back2)
        assertFalse(back2.nameHasFullwidth)
        assertTrue(back2.excludeNameHasFullwidth)
        // 老草稿没有这些 key → 默认值，其余照常恢复
        val old = FilterDraft.decode("types=doc\nkeyword=讲义\n")
        assertEquals("", old.minExtLen)
        assertEquals("", old.maxExtLen)
        assertFalse(old.nameHasFullwidth)
        assertFalse(old.excludeNameHasFullwidth)
        assertEquals("讲义", old.keyword)
        // 非法布尔按 false
        val bad = FilterDraft.decode("nameHasFullwidth=yes\nexcludeNameHasFullwidth=1\n")
        assertFalse(bad.nameHasFullwidth)
        assertFalse(bad.excludeNameHasFullwidth)
    }

}
