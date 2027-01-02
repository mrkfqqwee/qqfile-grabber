package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterCodecTest {

    private fun fullDraft() = FilterDraft(
        types = setOf(FileCategory.DOC, FileCategory.APK),
        customExts = "7z, tar.gz",
        noExt = true,
        excludeExts = "tmp",
        keyword = "讲义 数学",
        excludeKeyword = "旧版",
        pathKeyword = "/讲义",
        uploaderKeyword = "老师",
        excludeUploaderKeyword = "机器人",
        excludePathKeyword = "/备份",
        minMb = "1",
        maxMb = "100",
        days = "30",
        recursive = false,
        maxResults = "50",
        maxTotalMb = "2048",
        sortMode = "ext",
        dedupe = true,
        concurrency = "3",
        wildcard = false,
        keywordAll = true,
        olderDays = "",
        dirLayout = "size",
        forceRedownload = true,
        pruneKeywords = "备份",
        skipEmpty = true,
        onlyNew = true,
        autoRetry = "2",
        speedLimitKbps = "500",
        maxDepth = "3",
        maxScanSeconds = "600",
        autoExportFailures = true,
        filePrefix = "{群名}_",
        // v1.3.4
        dirTemplate = "{分类}/{年月}",
        perGroupLimit = "5",
        verifyMd5 = true,
        keywordMode = "suffix",
        dedupeKeep = "newest",
        afterDate = "2026-09-01",
        beforeDate = "2026-12-31",
        // v1.4.0
        fileNameTemplate = "{日期}_{上传者}_{原名}",
        minDownloadTimes = "10",
        skipDead = true,
        nfkc = true,
        perGroupMaxMb = "2048",
        wifiOnly = true,
        chargeOnly = true,
        // v1.4.2
        maxDownloadTimes = "99",
        recentHours = "12",
        minNameLen = "3",
        maxNameLen = "80",
        excludeNoExt = true,
        dedupeByName = true,
        autoCleanParts = true,
        onlyAdded = true,
        // v1.4.4
        duplicatesOnly = true,
        duplicatesByMd5 = true,
        requireMd5 = true,
        nameHasDigit = true,
        nameHasCjk = true,
        skipRootFiles = true,
        skipUnknownTime = true,
        // v1.4.6
        nameHasLetter = true,
        excludeNameCjk = true,
        excludeNameDigit = true,
        // v1.4.8
        nameRegex = "^第[0-9]+课.*\\.pdf$",
        keywordBaseNameOnly = true,
        uploadHourStart = "22",
        uploadHourEnd = "6",
        minFolderDepth = "1",
        maxFolderDepth = "3",
        // v1.6.0
        excludePathRegex = "旧版|备份",
        uploaderRegex = "张三|老师",
        uploadMonths = "1-6,12",
        onlyUnknownTime = true,
        autoExportSummary = true,
        // v1.7.0
        excludeYears = "2023,2024",
        excludeMonths = "7,8",
        excludeWeekdays = "6,7",
        excludeNameLetter = true,
        autoExportHtmlReport = true,
        // v1.7.1
        excludeHourStart = "23",
        excludeHourEnd = "5",
        excludeAfterDate = "2026-02-01",
        excludeBeforeDate = "2026-05-01",
        excludeMinNameLen = "4",
        excludeMaxNameLen = "40",
        // v1.7.3
        strictExtMatch = true,
        keywordCaseSensitive = true,
        excludeKeywordAll = true,
        // v1.7.5
        onlyEmpty = true,
        skipHidden = true,
        nameStartsWithDigit = true,
        pathUploaderAll = true,
        // v1.7.7
        nameHasSpace = true,
        excludeNameSpace = false,
        nameEndsWithDigit = true,
        excludeMinMb = "0.5",
        excludeMaxMb = "50",
        // v1.7.8
        nameEndsWithLetter = true,
        excludeNameEndsWithLetter = false,
        excludeNameStartsWithDigit = true,
        nameEndsWithCjk = true,
        // v1.7.12
        keywordMinHits = "2",
        excludeKeywordMinHits = "1",
        extAll = true,
        excludeMinFolderDepth = "1",
        excludeMaxFolderDepth = "2",
        // v1.7.14
        nameStartsWithCjk = true,
        excludeNameStartsWithCjk = true,
        onlyRootFiles = true,
    )

    @Test
    fun encode_hasPrefixAndIsUrlSafeWithoutPadding() {
        val code = FilterCodec.encode(fullDraft())
        assertTrue(code.startsWith("QQFG1:"))
        val body = code.substring(FilterCodec.PREFIX.length)
        assertTrue(body.isNotEmpty())
        assertFalse(body.contains('='))
        assertFalse(body.contains('+'))
        assertFalse(body.contains('/'))
        assertFalse(body.contains('\n'))
    }

    @Test
    fun roundTrip_preservesEveryField() {
        val draft = fullDraft()
        val back = FilterCodec.decode(FilterCodec.encode(draft))
        assertNotNull(back)
        assertEquals(draft, back)
        // 逐项关键字段再确认一次
        assertEquals(setOf(FileCategory.DOC, FileCategory.APK), back!!.types)
        assertEquals("7z, tar.gz", back.customExts)
        assertTrue(back.noExt)
        assertEquals("tmp", back.excludeExts)
        assertEquals("讲义 数学", back.keyword)
        assertEquals("旧版", back.excludeKeyword)
        assertEquals("/讲义", back.pathKeyword)
        assertEquals("老师", back.uploaderKeyword)
        assertEquals("机器人", back.excludeUploaderKeyword)
        assertEquals("/备份", back.excludePathKeyword)
        assertEquals("1", back.minMb)
        assertEquals("100", back.maxMb)
        assertEquals("30", back.days)
        assertFalse(back.recursive)
        assertEquals("50", back.maxResults)
        assertEquals("2048", back.maxTotalMb)
        assertEquals("ext", back.sortMode)
        assertTrue(back.dedupe)
        assertEquals("3", back.concurrency)
        assertTrue(back.keywordAll)
        assertFalse(back.wildcard)
        assertEquals("", back.olderDays)
        assertEquals("size", back.dirLayout)
        assertTrue(back.forceRedownload)
        assertEquals("备份", back.pruneKeywords)
        assertTrue(back.skipEmpty)
        assertTrue(back.onlyNew)
        assertEquals("2", back.autoRetry)
        assertEquals("500", back.speedLimitKbps)
        assertEquals("3", back.maxDepth)
        assertEquals("600", back.maxScanSeconds)
        assertTrue(back.autoExportFailures)
        assertEquals("{群名}_", back.filePrefix)
        assertEquals("{分类}/{年月}", back.dirTemplate)
        assertEquals("5", back.perGroupLimit)
        assertTrue(back.verifyMd5)
        assertEquals("suffix", back.keywordMode)
        assertEquals("newest", back.dedupeKeep)
        assertEquals("2026-09-01", back.afterDate)
        assertEquals("2026-12-31", back.beforeDate)
        assertEquals("{日期}_{上传者}_{原名}", back.fileNameTemplate)
        assertEquals("10", back.minDownloadTimes)
        assertTrue(back.skipDead)
        assertTrue(back.nfkc)
        assertEquals("2048", back.perGroupMaxMb)
        assertTrue(back.wifiOnly)
        assertTrue(back.chargeOnly)
        assertEquals("99", back.maxDownloadTimes)
        assertEquals("12", back.recentHours)
        assertEquals("3", back.minNameLen)
        assertEquals("80", back.maxNameLen)
        assertTrue(back.excludeNoExt)
        assertTrue(back.dedupeByName)
        assertTrue(back.autoCleanParts)
        assertTrue(back.onlyAdded)
        assertTrue(back.duplicatesOnly)
        assertTrue(back.duplicatesByMd5)
        assertTrue(back.requireMd5)
        assertTrue(back.nameHasDigit)
        assertTrue(back.nameHasCjk)
        assertTrue(back.skipRootFiles)
        assertTrue(back.skipUnknownTime)
        assertTrue(back.nameHasLetter)
        assertTrue(back.excludeNameCjk)
        assertTrue(back.excludeNameDigit)
        assertEquals("^第[0-9]+课.*\\.pdf$", back.nameRegex)
        assertTrue(back.keywordBaseNameOnly)
        assertEquals("22", back.uploadHourStart)
        assertEquals("6", back.uploadHourEnd)
        assertEquals("1", back.minFolderDepth)
        assertEquals("3", back.maxFolderDepth)
        // v1.7.0
        assertEquals("2023,2024", back.excludeYears)
        assertEquals("7,8", back.excludeMonths)
        assertEquals("6,7", back.excludeWeekdays)
        assertTrue(back.excludeNameLetter)
        assertTrue(back.autoExportHtmlReport)
        // v1.7.1
        assertEquals("23", back.excludeHourStart)
        assertEquals("5", back.excludeHourEnd)
        assertEquals("2026-02-01", back.excludeAfterDate)
        assertEquals("2026-05-01", back.excludeBeforeDate)
        assertEquals("4", back.excludeMinNameLen)
        assertEquals("40", back.excludeMaxNameLen)
        // v1.7.12
        assertEquals("2", back.keywordMinHits)
        assertEquals("1", back.excludeKeywordMinHits)
        assertTrue(back.extAll)
        assertEquals("1", back.excludeMinFolderDepth)
        assertEquals("2", back.excludeMaxFolderDepth)
        // v1.7.3
        assertTrue(back.strictExtMatch)
        assertTrue(back.keywordCaseSensitive)
        assertTrue(back.excludeKeywordAll)
        // v1.7.5
        assertTrue(back.onlyEmpty)
        assertTrue(back.skipHidden)
        assertTrue(back.nameStartsWithDigit)
        assertTrue(back.pathUploaderAll)
        // v1.7.14
        assertTrue(back.nameStartsWithCjk)
        assertTrue(back.excludeNameStartsWithCjk)
        assertTrue(back.onlyRootFiles)
    }

    @Test
    fun defaultDraft_roundTrips() {
        val back = FilterCodec.decode(FilterCodec.encode(FilterDraft()))
        assertEquals(FilterDraft(), back)
    }

    @Test
    fun valuesWithEqualsSignsAndChinese_roundTrip() {
        val d = FilterDraft(keyword = "a=b c=d", filePrefix = "前缀_=", excludeKeyword = "x,y=z")
        val back = FilterCodec.decode(FilterCodec.encode(d))
        assertEquals("a=b c=d", back!!.keyword)
        assertEquals("前缀_=", back.filePrefix)
        assertEquals("x,y=z", back.excludeKeyword)
    }

    @Test
    fun decode_toleratesWhitespaceAroundAndInsideCode() {
        val code = FilterCodec.encode(fullDraft())
        val wrapped = "  \n" + code.substring(0, 12) + "\n " + code.substring(12) + "  \r\n"
        val back = FilterCodec.decode(wrapped)
        assertEquals(fullDraft(), back)
    }

    @Test
    fun decode_rejectsBadInputWithoutThrowing() {
        assertNull(FilterCodec.decode(""))
        assertNull(FilterCodec.decode("   "))
        assertNull(FilterCodec.decode("hello"))
        assertNull(FilterCodec.decode("QQFG2:" + "abc"))
        assertNull(FilterCodec.decode("QQFG1:"))
        assertNull(FilterCodec.decode("QQFG1:   "))
        // 坏 base64（长度 1 不合法）
        assertNull(FilterCodec.decode("QQFG1:A"))
        // 合法 base64 但内容不是筛选草稿
        val junk = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("hello=world".toByteArray(Charsets.UTF_8))
        assertNull(FilterCodec.decode("QQFG1:$junk"))
    }
}
