package io.github.qqfilegrabber.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterReportTest {

    @Test
    fun defaultConfig_saysNoExtraFilters_andListsScope() {
        val txt = FilterReport.build(ScanConfig(groupCode = 1057540028L, groupName = "学习群"))
        assertTrue(txt.contains("QQ群文件抓取器 · 筛选条件报告"))
        assertTrue(txt.contains("目标：群号 1057540028（学习群）"))
        assertTrue(txt.contains("递归子文件夹：是"))
        assertTrue(txt.contains("文件类型：全部类型"))
        assertTrue(txt.contains("没有附加筛选条件"))
        // v1.7.6：版本号由调用方传入，不再写死在报告源码里
        assertTrue(txt.contains("qqfile-grabber"))
        assertFalse(txt.contains("v1.7.5"))
        // 默认设置里不该误报条件
        assertFalse(txt.contains("已启用筛选条件"))
        assertFalse(txt.contains("下载与保存设置"))
        assertFalse(txt.contains("同时下载数"))
    }

    @Test
    fun activeFilters_areListedWithModeAndValues() {
        val cfg = ScanConfig(
            groupCode = 123456L,
            types = setOf(FileCategory.DOC, FileCategory.IMAGE),
            customExts = setOf("pdf", "_v2"),
            noExt = true,
            excludeExts = setOf("png"),
            keyword = "讲义 笔记",
            keywordAll = true,
            wildcard = true,
            keywordCaseSensitive = true,
            keywordBaseNameOnly = true,
            excludeKeyword = "草稿 备份",
            excludeKeywordAll = true,
            pathKeyword = "资料 2024",
            uploaderKeyword = "张三 老师",
            pathUploaderAll = true,
            excludePathKeyword = "旧版",
            excludeUploaderKeyword = "机器人",
            skipHidden = true,
            onlyEmpty = true,
            nameStartsWithDigit = true,
            nameHasDigit = true,
            minSizeBytes = 1024L,
            maxDownloadTimes = 5,
            minDownloadTimes = 1,
            excludeMinNameLen = 3,
            excludeMaxNameLen = 20,
            uploadHourStart = 8,
            uploadHourEnd = 22,
            uploadWeekdays = "1-5",
            excludeAfterDate = "2026-01-01",
            excludeBeforeDate = "2026-12-31",
            pruneKeywords = "广告 临时",
            duplicatesOnly = true,
            duplicatesByMd5 = true,
            maxResults = 100,
            perGroupLimit = 20,
            sortMode = "size_desc",
            dedupe = true,
            dedupeKeep = DedupeKeep.LARGEST.key,
            nfkc = true,
            dirLayout = DirLayout.TYPE_EXT.key,
            fileNameTemplate = "{季度}_{原名}",
            concurrency = 3,
            wifiOnly = true,
            autoRetry = 2,
        )
        val txt = FilterReport.build(cfg)
        assertTrue(txt.contains("文件类型：文档、图片（并额外包含自定义后缀 / 空白后缀）"))
        assertTrue(txt.contains("同时下载数：3（默认 2）"))
        assertTrue(txt.contains("自定义后缀：pdf, _v2"))
        assertTrue(txt.contains("空白后缀（无扩展名）：是"))
        assertTrue(txt.contains("排除后缀：png"))
        assertTrue(txt.contains("自定义名称关键词：讲义 笔记（匹配方式：包含；全部词都命中；通配符 * / ?：开；区分大小写；只匹配去掉扩展名的名字主体）"))
        assertTrue(txt.contains("排除词：草稿 备份（全部排除词都命中才排除"))
        assertTrue(txt.contains("路径关键词：资料 2024（全部词都命中）"))
        assertTrue(txt.contains("上传者关键词：张三 老师（全部词都命中）"))
        assertTrue(txt.contains("排除路径关键词：旧版"))
        assertTrue(txt.contains("排除上传者关键词：机器人"))
        assertTrue(txt.contains("排除隐藏文件：是"))
        assertTrue(txt.contains("只抓 0 字节空文件：是"))
        assertTrue(txt.contains("只抓文件名主体以数字开头：是"))
        assertTrue(txt.contains("最小体积：1024 字节"))
        assertTrue(txt.contains("最少下载次数：1"))
        assertTrue(txt.contains("最多下载次数：5"))
        assertTrue(txt.contains("排除文件名长度：>= 3 且 <= 20 字的文件"))
        assertTrue(txt.contains("上传时段（北京时间）：08:00 ~ 22:00"))
        assertTrue(txt.contains("上传星期：1-5"))
        assertTrue(txt.contains("排除上传日期起：2026-01-01"))
        assertTrue(txt.contains("只抓重复文件：是（按 MD5 归组）"))
        assertTrue(txt.contains("最多抓取文件数：100"))
        assertTrue(txt.contains("每群最多抓取：20"))
        assertTrue(txt.contains("下载顺序：大到小"))
        assertTrue(txt.contains("去重：开（保留策略：留最大的）"))
        assertTrue(txt.contains("全半角归一化（NFKC）：开"))
        assertTrue(txt.contains("保存目录结构：按类型+扩展名"))
        assertTrue(txt.contains("保存文件名模板：{季度}_{原名}"))
        assertTrue(txt.contains("仅 Wi-Fi 时下载：是"))
        assertTrue(txt.contains("失败自动重试轮数：2"))
        // 没开的开关不列入
        assertFalse(txt.contains("只抓文件名含中文"))
        assertFalse(txt.contains("强制重新下载"))
    }

    @Test
    fun singleTokenKeyword_ignoresAllAndSingleTokenPathAny() {
        val txt = FilterReport.build(
            ScanConfig(
                groupCode = 987654L,
                types = emptySet(),
                keyword = "讲义",
                pathKeyword = "资料",
                uploaderKeyword = "张三",
                pathUploaderAll = false,
            ),
        )
        assertTrue(txt.contains("文件类型：不限（不按文件类型过滤）"))
        assertTrue(txt.contains("任意一个词命中"))
        assertTrue(txt.contains("路径关键词：资料（任意一个词命中）"))
        assertTrue(txt.contains("上传者关键词：张三（任意一个词命中）"))
        // 没有关键词时单独勾「全部命中」不应被算成一条筛选条件
        val noKw = FilterReport.build(ScanConfig(pathUploaderAll = true, types = emptySet()))
        assertTrue(noKw.contains("没有附加筛选条件"))
    }

    @Test
    fun v176_onlyCustomSuffixOrNoExt_doesNotClaimTypeIsUnlimited() {
        val suffixOnly = FilterReport.build(ScanConfig(types = emptySet(), customExts = setOf("pdf")))
        assertTrue(suffixOnly.contains("文件类型：未勾选大类，仅按自定义后缀 / 空白后缀筛选"))
        assertFalse(suffixOnly.contains("文件类型：不限"))
        val noExtOnly = FilterReport.build(ScanConfig(types = emptySet(), noExt = true))
        assertTrue(noExtOnly.contains("文件类型：未勾选大类，仅按自定义后缀 / 空白后缀筛选"))
        assertFalse(noExtOnly.contains("文件类型：不限"))
        // 完全没设类型相关条件时仍应写「不限」
        val noTypeFilter = FilterReport.build(ScanConfig(types = emptySet(), keyword = "讲义"))
        assertTrue(noTypeFilter.contains("文件类型：不限（不按文件类型过滤）"))
    }

    @Test
    fun v176_multiTargets_allListed_andVersionComesFromCaller() {
        val targets = listOf(
            GroupTarget(111111L, "资料群"),
            GroupTarget(222222L, ""),
            GroupTarget(0L, ""),
        )
        val txt = FilterReport.build(ScanConfig(), targets, "1.7.6")
        assertTrue(txt.contains("目标：2 个群聊"))
        assertTrue(txt.contains("  · 群号 111111（资料群）"))
        assertTrue(txt.contains("  · 群号 222222"))
        assertFalse(txt.contains("未指定（由任务按所选群聊执行）"))
        assertTrue(txt.contains("v1.7.6"))
        // 单群目标保持和旧版一样的一行格式
        val single = FilterReport.build(ScanConfig(), listOf(GroupTarget(1057540028L, "学习群")), "1.7.6")
        assertTrue(single.contains("目标：群号 1057540028（学习群）"))
    }

    @Test
    fun v177_newSpaceDigitAndExcludeSizeConditionsListed() {
        val cfg = ScanConfig(
            nameHasSpace = true,
            excludeNameSpace = false,
            nameEndsWithDigit = true,
            excludeMinSizeBytes = 1024L,
            excludeMaxSizeBytes = 10L * 1024L * 1024L,
        )
        val txt = FilterReport.build(cfg, version = "1.7.7")
        assertTrue(txt.contains("只抓文件名含空格：是"))
        assertTrue(txt.contains("只抓文件名主体以数字结尾：是"))
        assertTrue(txt.contains("排除体积区间：>= 1024 且 <= 10485760 字节的文件"))
        assertTrue(txt.contains("v1.7.7"))
        assertFalse(txt.contains("排除文件名含空格"))
        // 只填一边也正确列出
        val maxOnly = FilterReport.build(ScanConfig(excludeMaxSizeBytes = 2048L))
        assertTrue(maxOnly.contains("排除体积区间：<= 2048 字节的文件"))
        val minOnly = FilterReport.build(ScanConfig(excludeMinSizeBytes = 2048L))
        assertTrue(minOnly.contains("排除体积区间：>= 2048 字节的文件"))
        // 含空格排除 / 年份目录结构也列出
        val ex = FilterReport.build(ScanConfig(excludeNameSpace = true, dirLayout = DirLayout.YEAR.key))
        assertTrue(ex.contains("排除文件名含空格：是"))
        assertTrue(ex.contains("保存目录结构：按年份"))
    }

    @Test
    fun v178_newEndingAndStartConditionsListed() {
        val txt = FilterReport.build(
            ScanConfig(
                nameEndsWithLetter = true,
                excludeNameEndsWithLetter = false,
                excludeNameStartsWithDigit = true,
                nameEndsWithCjk = true,
                dirLayout = DirLayout.YEAR_TYPE.key,
            ),
            version = "1.7.8",
        )
        assertTrue(txt.contains("只抓文件名主体以英文字母结尾：是"))
        assertTrue(txt.contains("排除文件名主体以数字开头：是"))
        assertTrue(txt.contains("只抓文件名主体以中文结尾：是"))
        assertTrue(txt.contains("保存目录结构：按年份+类型"))
        assertTrue(txt.contains("v1.7.8"))
        assertFalse(txt.contains("排除文件名主体以英文字母结尾"))
        val ex = FilterReport.build(ScanConfig(excludeNameEndsWithLetter = true))
        assertTrue(ex.contains("排除文件名主体以英文字母结尾：是"))
    }

    @Test
    fun v1710_newConditionsListed() {
        val txt = FilterReport.build(
            ScanConfig(
                nameStartsWithLetter = true,
                excludeNameStartsWithLetter = true,
                excludeNameEndsWithCjk = true,
                excludeNameEndsWithDigit = true,
            ),
            version = "1.7.10",
        )
        assertTrue(txt.contains("只抓文件名主体以英文字母开头：是"))
        assertTrue(txt.contains("排除文件名主体以英文字母开头：是"))
        assertTrue(txt.contains("排除文件名主体以中文结尾：是"))
        assertTrue(txt.contains("排除文件名主体以数字结尾：是"))
        assertTrue(txt.contains("v1.7.10"))
        // 默认配置不误报
        val plain = FilterReport.build(ScanConfig())
        assertFalse(plain.contains("只抓文件名主体以英文字母开头"))
        assertFalse(plain.contains("排除文件名主体以数字结尾"))
    }

    @Test
    fun v1712_newConditionLinesListed() {
        val txt = FilterReport.build(
            ScanConfig(
                customExts = setOf("pdf", "v2"),
                extAll = true,
                keyword = "数学 讲义 期末",
                keywordAll = true,
                keywordMinHits = 2,
                excludeKeyword = "旧版 备份",
                excludeKeywordAll = true,
                excludeKeywordMinHits = 1,
                excludeMinFolderDepth = 1,
                excludeMaxFolderDepth = 2,
            ),
            version = "1.7.12",
        )
        assertTrue(txt.contains("自定义后缀：pdf, v2"))
        assertTrue(txt.contains("自定义后缀全部命中：是"))
        assertTrue(txt.contains("至少命中 2 个词（优先于「全部命中 / 任意一个」）"))
        assertTrue(txt.contains("至少命中 1 个排除词才排除（优先于「全部命中 / 任意一个」）"))
        assertTrue(txt.contains("排除所在文件夹深度：>= 1 且 <= 2 层的文件"))
        assertTrue(txt.contains("v1.7.12"))
        // 只填一边的排除深度 / 只填下限关键词
        val one = FilterReport.build(
            ScanConfig(keyword = "数学 讲义", keywordMinHits = 2, excludeMaxFolderDepth = 2),
            version = "1.7.12",
        )
        assertTrue(one.contains("至少命中 2 个词"))
        assertTrue(one.contains("排除所在文件夹深度：<= 2 层的文件"))
        val minOnly = FilterReport.build(ScanConfig(excludeMinFolderDepth = 3), version = "1.7.12")
        assertTrue(minOnly.contains("排除所在文件夹深度：>= 3 层的文件"))
        // 默认配置不误报
        val plain = FilterReport.build(ScanConfig())
        assertFalse(plain.contains("自定义后缀全部命中"))
        assertFalse(plain.contains("排除所在文件夹深度"))
        assertFalse(plain.contains("至少命中"))
        // 只勾 extAll 但没填自定义后缀：不列入条件
        val noExtList = FilterReport.build(ScanConfig(extAll = true))
        assertFalse(noExtList.contains("自定义后缀全部命中"))
    }

    // ---------- v1.7.14：中文开头（只抓 / 排除）与只抓根目录文件 ----------

    @Test
    fun v1714_newConditionLinesListed() {
        val txt = FilterReport.build(
            ScanConfig(
                nameStartsWithCjk = true,
                excludeNameStartsWithCjk = true,
                onlyRootFiles = true,
            ),
            version = "1.7.14",
        )
        assertTrue(txt.contains("只抓文件名主体以中文开头：是"))
        assertTrue(txt.contains("排除文件名主体以中文开头：是"))
        assertTrue(txt.contains("只抓群根目录文件：是"))
        assertTrue(txt.contains("v1.7.14"))
        val only = FilterReport.build(ScanConfig(excludeNameStartsWithCjk = true), version = "1.7.14")
        assertTrue(only.contains("排除文件名主体以中文开头：是"))
        assertFalse(only.contains("只抓文件名主体以中文开头"))
        assertFalse(only.contains("只抓群根目录文件"))
        // 默认配置不误报
        val plain = FilterReport.build(ScanConfig())
        assertFalse(plain.contains("只抓文件名主体以中文开头"))
        assertFalse(plain.contains("排除文件名主体以中文开头"))
        assertFalse(plain.contains("只抓群根目录文件"))
    }


    // ---------- v1.7.18：后缀至少命中 / 文件名包含上传者名字 ----------

    @Test
    fun v1718_newConditionLinesListed() {
        val txt = FilterReport.build(
            ScanConfig(
                customExts = setOf("pdf", "zip"),
                extMinHits = 2,
                excludeExts = setOf("bak", "tmp"),
                excludeExtMinHits = 2,
                nameContainsUploader = true,
                excludeNameContainsUploader = true,
            ),
            version = "1.7.18",
        )
        assertTrue(txt.contains("自定义后缀至少命中 2 个：是"))
        assertTrue(txt.contains("排除后缀至少命中 2 个才排除：是"))
        assertTrue(txt.contains("只抓文件名包含上传者名字：是"))
        assertTrue(txt.contains("排除文件名包含上传者名字：是"))
        assertTrue(txt.contains("v1.7.18"))
        // 只填阈值但没填后缀：不列入条件；默认不误报
        val noExt = FilterReport.build(ScanConfig(extMinHits = 2, excludeExtMinHits = 2), version = "1.7.18")
        assertFalse(noExt.contains("自定义后缀至少命中"))
        assertFalse(noExt.contains("排除后缀至少命中"))
        assertFalse(noExt.contains("只抓文件名包含上传者名字"))
        val only = FilterReport.build(ScanConfig(nameContainsUploader = true), version = "1.7.18")
        assertTrue(only.contains("只抓文件名包含上传者名字：是"))
        assertFalse(only.contains("排除文件名包含上传者名字"))
    }

    // ---------- v1.7.19：文件名包含群名 / 只抓带上传者 / 文件名主体长度 ----------

    @Test
    fun v1719_newConditionLinesListed_and_extAllHiddenWhenMinHitsWins() {
        val txt = FilterReport.build(
            ScanConfig(
                groupName = "学习群",
                nameContainsGroup = true,
                excludeNameContainsGroup = true,
                requireUploader = true,
                minBaseNameLen = 2,
                maxBaseNameLen = 8,
            ),
            version = "1.7.19",
        )
        assertTrue(txt.contains("只抓带上传者名字的文件：是"))
        assertTrue(txt.contains("只抓文件名包含群名：是"))
        assertTrue(txt.contains("排除文件名包含群名：是"))
        assertTrue(txt.contains("文件名主体长度（不含扩展名）：>= 2 且 <= 8 字"))
        assertTrue(txt.contains("v1.7.19"))
        // 只填一边
        val oneSide = FilterReport.build(ScanConfig(minBaseNameLen = 3), version = "1.7.19")
        assertTrue(oneSide.contains("文件名主体长度（不含扩展名）：>= 3 字"))
        assertFalse(oneSide.contains("<= "))
        // 默认不误报
        val plain = FilterReport.build(ScanConfig(), version = "1.7.19")
        assertFalse(plain.contains("只抓带上传者名字"))
        assertFalse(plain.contains("文件名包含群名"))
        assertFalse(plain.contains("文件名主体长度"))
        // v1.7.19 修复：至少命中 N 个优先于 extAll 时，不再同时写「自定义后缀全部命中」
        val both = FilterReport.build(
            ScanConfig(customExts = setOf("pdf", "zip"), extAll = true, extMinHits = 1),
            version = "1.7.19",
        )
        assertTrue(both.contains("自定义后缀至少命中 1 个"))
        assertFalse(both.contains("自定义后缀全部命中"))
        // 没填阈值时仍照旧报告「全部命中」
        val all = FilterReport.build(
            ScanConfig(customExts = setOf("pdf", "zip"), extAll = true),
            version = "1.7.19",
        )
        assertTrue(all.contains("自定义后缀全部命中：是"))
    }

    @Test
    fun v1721_groupCodeConditionLinesListed_andDefaultNotShown() {
        val txt = FilterReport.build(
            ScanConfig(
                groupCode = 123456789L,
                groupName = "学习群",
                nameContainsGroupCode = true,
                excludeNameContainsGroupCode = true,
            ),
            version = "1.7.21",
        )
        assertTrue(txt.contains("只抓文件名包含群号：是（文件名含扩展名；群号 <= 0 时不命中）"))
        assertTrue(txt.contains("排除文件名包含群号：是（文件名含扩展名；群号 <= 0 时不排除）"))
        assertTrue(txt.contains("v1.7.21"))
        val plain = FilterReport.build(ScanConfig(), version = "1.7.21")
        assertFalse(plain.contains("文件名包含群号"))
    }

    @Test
    fun v1723_baseDigitConditionLinesListed_andDefaultNotShown() {
        val txt = FilterReport.build(
            ScanConfig(nameBaseAllDigits = true, excludeNameBaseAllDigits = true),
            version = "1.7.23",
        )
        assertTrue(txt.contains("只抓文件名主体为纯数字：是（去掉扩展名并忽略首尾空白后全部是数字；空主体不算命中）"))
        assertTrue(txt.contains("排除文件名主体为纯数字：是（去掉扩展名并忽略首尾空白后全部是数字；空主体不排除）"))
        assertTrue(txt.contains("v1.7.23"))
        val plain = FilterReport.build(ScanConfig(), version = "1.7.23")
        assertFalse(plain.contains("文件名主体为纯数字"))
    }

    @Test
    fun v1724_baseCjkAndLetterConditionLinesListed_andDefaultNotShown() {
        val txt = FilterReport.build(
            ScanConfig(
                nameBaseAllCjk = true, excludeNameBaseAllCjk = true,
                nameBaseAllLetter = true, excludeNameBaseAllLetter = true,
            ),
            version = "1.7.24",
        )
        assertTrue(txt.contains("只抓文件名主体为纯中文汉字：是（去掉扩展名并忽略首尾空白后每个字都是中文汉字；含标点/字母/数字或空主体不算命中）"))
        assertTrue(txt.contains("排除文件名主体为纯中文汉字：是（去掉扩展名并忽略首尾空白后每个字都是中文汉字；空主体不排除）"))
        assertTrue(txt.contains("只抓文件名主体为纯英文字母：是（去掉扩展名并忽略首尾空白后全部是 A-Z/a-z 或全角字母；空主体不算命中）"))
        assertTrue(txt.contains("排除文件名主体为纯英文字母：是（去掉扩展名并忽略首尾空白后全部是 A-Z/a-z 或全角字母；空主体不排除）"))
        assertTrue(txt.contains("v1.7.24"))
        val plain = FilterReport.build(ScanConfig(), version = "1.7.24")
        assertFalse(plain.contains("纯中文汉字"))
        assertFalse(plain.contains("纯英文字母"))
    }

    @Test
    fun v1725_baseAlnumAndCjkLetterConditionLinesListed_andDefaultNotShown() {
        val txt = FilterReport.build(
            ScanConfig(
                nameBaseAllAlnum = true, excludeNameBaseAllAlnum = true,
                nameBaseAllCjkLetter = true, excludeNameBaseAllCjkLetter = true,
            ),
            version = "1.7.25",
        )
        assertTrue(txt.contains("只抓文件名主体为纯英文字母数字：是"))
        assertTrue(txt.contains("排除文件名主体为纯英文字母数字：是"))
        assertTrue(txt.contains("只抓文件名主体为纯中文汉字或英文字母：是"))
        assertTrue(txt.contains("排除文件名主体为纯中文汉字或英文字母：是"))
        assertTrue(txt.contains("v1.7.25"))
        val plain = FilterReport.build(ScanConfig(), version = "1.7.25")
        assertFalse(plain.contains("纯英文字母数字"))
        assertFalse(plain.contains("纯中文汉字或英文字母"))
    }


    @Test
    fun v1727_extLenAndFullwidthConditionLinesListed_andDefaultNotShown() {
        val txt = FilterReport.build(
            ScanConfig(
                minExtLen = 2, maxExtLen = 8,
                nameHasFullwidth = true, excludeNameHasFullwidth = true,
            ),
            version = "1.7.27",
        )
        assertTrue(txt.contains("扩展名长度（无后缀算 0）：>= 2 且 <= 8 字"))
        assertTrue(txt.contains("只抓文件名含全角字符：是"))
        assertTrue(txt.contains("排除文件名含全角字符：是"))
        assertTrue(txt.contains("v1.7.27"))
        val oneSide = FilterReport.build(ScanConfig(maxExtLen = 4), version = "1.7.27")
        assertTrue(oneSide.contains("扩展名长度（无后缀算 0）：<= 4 字"))
        assertFalse(oneSide.contains(">= "))
        val plain = FilterReport.build(ScanConfig(), version = "1.7.27")
        assertFalse(plain.contains("扩展名长度"))
        assertFalse(plain.contains("只抓文件名含全角字符"))
        assertFalse(plain.contains("排除文件名含全角字符"))
    }

}
