package io.github.qqfilegrabber.core

/**
 * 「上次的筛选条件」草稿：把界面上的筛选输入框内容打包成一段文本，存 App 自己的 SharedPreferences，
 * 下次打开 App 自动填回去（只存筛选条件，不存勾了哪些群）。
 * 编码格式：一行一个 `key=value`（值里可以出现 `=`，按第一个 `=` 切）；空行 / 坏行 / 不认识的 key 直接忽略。
 */
data class FilterDraft(
    val types: Set<FileCategory> = FileCategory.values().toSet(),
    val customExts: String = "",
    val noExt: Boolean = false,
    val excludeExts: String = "",
    val keyword: String = "",
    val excludeKeyword: String = "",
    val pathKeyword: String = "",
    val uploaderKeyword: String = "",
    val excludeUploaderKeyword: String = "",
    val excludePathKeyword: String = "",
    val minMb: String = "",
    val maxMb: String = "",
    val days: String = "",
    val recursive: Boolean = true,
    val maxResults: String = "",
    val maxTotalMb: String = "",
    val sortMode: String = "",
    val dedupe: Boolean = false,
    val concurrency: String = "2",
    // ---- v1.1.0 新增字段（老草稿里没有这些 key 时走默认值） ----
    val wildcard: Boolean = false,
    val keywordAll: Boolean = false,
    val olderDays: String = "",
    val dirLayout: String = "category",
    val forceRedownload: Boolean = false,
    // ---- v1.2.0 新增字段（老草稿里没有这些 key 时走默认值） ----
    val pruneKeywords: String = "",
    val skipEmpty: Boolean = false,
    val onlyNew: Boolean = false,
    val autoRetry: String = "0",
    val speedLimitKbps: String = "",
    // ---- v1.3.0 新增字段（老草稿里没有这些 key 时走默认值） ----
    val maxDepth: String = "",
    val maxScanSeconds: String = "",
    // ---- v1.3.2 新增字段（老草稿里没有这些 key 时走默认值） ----
    val autoExportFailures: Boolean = false,
    val filePrefix: String = "",
    // ---- v1.3.4 新增字段（老草稿里没有这些 key 时走默认值） ----
    val dirTemplate: String = "",
    val perGroupLimit: String = "",
    val verifyMd5: Boolean = false,
    val keywordMode: String = "contains",
    val dedupeKeep: String = "first",
    val afterDate: String = "",
    val beforeDate: String = "",
    // ---- v1.4.0 新增字段（老草稿里没有这些 key 时走默认值） ----
    val fileNameTemplate: String = "",
    val minDownloadTimes: String = "",
    val skipDead: Boolean = false,
    val nfkc: Boolean = false,
    val perGroupMaxMb: String = "",
    val wifiOnly: Boolean = false,
    val chargeOnly: Boolean = false,
    // ---- v1.4.2 新增字段（老草稿里没有这些 key 时走默认值） ----
    val maxDownloadTimes: String = "",
    val recentHours: String = "",
    val minNameLen: String = "",
    val maxNameLen: String = "",
    val excludeNoExt: Boolean = false,
    val dedupeByName: Boolean = false,
    val autoCleanParts: Boolean = false,
    val onlyAdded: Boolean = false,
    // ---- v1.4.4 新增字段（老草稿里没有这些 key 时走默认值） ----
    val duplicatesOnly: Boolean = false,
    val duplicatesByMd5: Boolean = false,
    val requireMd5: Boolean = false,
    val nameHasDigit: Boolean = false,
    val nameHasCjk: Boolean = false,
    val skipRootFiles: Boolean = false,
    val skipUnknownTime: Boolean = false,
    // ---- v1.4.6 新增字段（老草稿里没有这些 key 时走默认值） ----
    val nameHasLetter: Boolean = false,
    val excludeNameCjk: Boolean = false,
    val excludeNameDigit: Boolean = false,
    // ---- v1.4.8 新增 ----
    val nameRegex: String = "",
    val keywordBaseNameOnly: Boolean = false,
    val uploadHourStart: String = "",
    val uploadHourEnd: String = "",
    val minFolderDepth: String = "",
    val maxFolderDepth: String = "",
    // ---- v1.4.9 新增 ----
    val excludeNameRegex: String = "",
    val uploadWeekdays: String = "",
    // ---- v1.5.0 新增 ----
    val pathRegex: String = "",
    val excludeUploaderRegex: String = "",
    val uploadYears: String = "",
    // ---- v1.6.0 新增 ----
    val excludePathRegex: String = "",
    val uploaderRegex: String = "",
    val uploadMonths: String = "",
    val onlyUnknownTime: Boolean = false,
    val autoExportSummary: Boolean = false,
    // ---- v1.7.0 新增 ----
    val excludeYears: String = "",
    val excludeMonths: String = "",
    val excludeWeekdays: String = "",
    val excludeNameLetter: Boolean = false,
    val autoExportHtmlReport: Boolean = false,
    // ---- v1.7.1 新增 ----
    val excludeHourStart: String = "",
    val excludeHourEnd: String = "",
    val excludeAfterDate: String = "",
    val excludeBeforeDate: String = "",
    val excludeMinNameLen: String = "",
    val excludeMaxNameLen: String = "",
    // ---- v1.7.3 新增 ----
    val strictExtMatch: Boolean = false,
    val keywordCaseSensitive: Boolean = false,
    val excludeKeywordAll: Boolean = false,
    // ---- v1.7.5 新增 ----
    val onlyEmpty: Boolean = false,
    val skipHidden: Boolean = false,
    val nameStartsWithDigit: Boolean = false,
    val pathUploaderAll: Boolean = false,
    // ---- v1.7.7 新增 ----
    val nameHasSpace: Boolean = false,
    val excludeNameSpace: Boolean = false,
    val nameEndsWithDigit: Boolean = false,
    val excludeMinMb: String = "",
    val excludeMaxMb: String = "",
    // ---- v1.7.8 新增 ----
    val nameEndsWithLetter: Boolean = false,
    val excludeNameEndsWithLetter: Boolean = false,
    val excludeNameStartsWithDigit: Boolean = false,
    val nameEndsWithCjk: Boolean = false,
    // ---- v1.7.10 新增 ----
    val nameStartsWithLetter: Boolean = false,
    val excludeNameStartsWithLetter: Boolean = false,
    val excludeNameEndsWithCjk: Boolean = false,
    val excludeNameEndsWithDigit: Boolean = false,
    // ---- v1.7.12 新增 ----
    val keywordMinHits: String = "",
    val excludeKeywordMinHits: String = "",
    val extAll: Boolean = false,
    val excludeMinFolderDepth: String = "",
    val excludeMaxFolderDepth: String = "",
    // ---- v1.7.14 新增 ----
    val nameStartsWithCjk: Boolean = false,
    val excludeNameStartsWithCjk: Boolean = false,
    val onlyRootFiles: Boolean = false,
    // ---- v1.7.18 新增 ----
    val extMinHits: String = "",
    val excludeExtMinHits: String = "",
    val nameContainsUploader: Boolean = false,
    val excludeNameContainsUploader: Boolean = false,
    // ---- v1.7.19 新增 ----
    val nameContainsGroup: Boolean = false,
    val excludeNameContainsGroup: Boolean = false,
    val requireUploader: Boolean = false,
    val minBaseNameLen: String = "",
    val maxBaseNameLen: String = "",
    // ---- v1.7.21 新增 ----
    val nameContainsGroupCode: Boolean = false,
    val excludeNameContainsGroupCode: Boolean = false,
    // ---- v1.7.23 新增 ----
    val nameBaseAllDigits: Boolean = false,
    val excludeNameBaseAllDigits: Boolean = false,
    // ---- v1.7.24 新增 ----
    val nameBaseAllCjk: Boolean = false,
    val excludeNameBaseAllCjk: Boolean = false,
    val nameBaseAllLetter: Boolean = false,
    val excludeNameBaseAllLetter: Boolean = false,
    // ---- v1.7.25 新增 ----
    val nameBaseAllAlnum: Boolean = false,
    val excludeNameBaseAllAlnum: Boolean = false,
    val nameBaseAllCjkLetter: Boolean = false,
    val excludeNameBaseAllCjkLetter: Boolean = false,
    // ---- v1.7.27 新增 ----
    val minExtLen: String = "",
    val maxExtLen: String = "",
    val nameHasFullwidth: Boolean = false,
    val excludeNameHasFullwidth: Boolean = false,
) {
    fun encode(): String = buildString {
        append("types=").append(types.joinToString(",") { it.key }).append('\n')
        append("customExts=").append(sanitize(customExts)).append('\n')
        append("noExt=").append(noExt).append('\n')
        append("excludeExts=").append(sanitize(excludeExts)).append('\n')
        append("keyword=").append(sanitize(keyword)).append('\n')
        append("excludeKeyword=").append(sanitize(excludeKeyword)).append('\n')
        append("pathKeyword=").append(sanitize(pathKeyword)).append('\n')
        append("uploaderKeyword=").append(sanitize(uploaderKeyword)).append('\n')
        append("excludeUploaderKeyword=").append(sanitize(excludeUploaderKeyword)).append('\n')
        append("excludePathKeyword=").append(sanitize(excludePathKeyword)).append('\n')
        append("minMb=").append(sanitize(minMb)).append('\n')
        append("maxMb=").append(sanitize(maxMb)).append('\n')
        append("days=").append(sanitize(days)).append('\n')
        append("recursive=").append(recursive).append('\n')
        append("maxResults=").append(sanitize(maxResults)).append('\n')
        append("maxTotalMb=").append(sanitize(maxTotalMb)).append('\n')
        append("sortMode=").append(sanitize(sortMode)).append('\n')
        append("dedupe=").append(dedupe).append('\n')
        append("concurrency=").append(sanitize(concurrency)).append('\n')
        append("wildcard=").append(wildcard).append('\n')
        append("keywordAll=").append(keywordAll).append('\n')
        append("olderDays=").append(sanitize(olderDays)).append('\n')
        append("dirLayout=").append(sanitize(dirLayout)).append('\n')
        append("forceRedownload=").append(forceRedownload).append('\n')
        append("pruneKeywords=").append(sanitize(pruneKeywords)).append('\n')
        append("skipEmpty=").append(skipEmpty).append('\n')
        append("onlyNew=").append(onlyNew).append('\n')
        append("autoRetry=").append(sanitize(autoRetry)).append('\n')
        append("speedLimitKbps=").append(sanitize(speedLimitKbps)).append('\n')
        append("maxDepth=").append(sanitize(maxDepth)).append('\n')
        append("maxScanSeconds=").append(sanitize(maxScanSeconds)).append('\n')
        append("autoExportFailures=").append(autoExportFailures).append('\n')
        append("filePrefix=").append(sanitize(filePrefix)).append('\n')
        append("dirTemplate=").append(sanitize(dirTemplate)).append('\n')
        append("perGroupLimit=").append(sanitize(perGroupLimit)).append('\n')
        append("verifyMd5=").append(verifyMd5).append('\n')
        append("keywordMode=").append(sanitize(keywordMode)).append('\n')
        append("dedupeKeep=").append(sanitize(dedupeKeep)).append('\n')
        append("afterDate=").append(sanitize(afterDate)).append('\n')
        append("beforeDate=").append(sanitize(beforeDate)).append('\n')
        append("fileNameTemplate=").append(sanitize(fileNameTemplate)).append('\n')
        append("minDownloadTimes=").append(sanitize(minDownloadTimes)).append('\n')
        append("skipDead=").append(skipDead).append('\n')
        append("nfkc=").append(nfkc).append('\n')
        append("perGroupMaxMb=").append(sanitize(perGroupMaxMb)).append('\n')
        append("wifiOnly=").append(wifiOnly).append('\n')
        append("chargeOnly=").append(chargeOnly).append('\n')
        append("maxDownloadTimes=").append(sanitize(maxDownloadTimes)).append('\n')
        append("recentHours=").append(sanitize(recentHours)).append('\n')
        append("minNameLen=").append(sanitize(minNameLen)).append('\n')
        append("maxNameLen=").append(sanitize(maxNameLen)).append('\n')
        append("excludeNoExt=").append(excludeNoExt).append('\n')
        append("dedupeByName=").append(dedupeByName).append('\n')
        append("autoCleanParts=").append(autoCleanParts).append('\n')
        append("onlyAdded=").append(onlyAdded).append('\n')
        append("duplicatesOnly=").append(duplicatesOnly).append('\n')
        append("duplicatesByMd5=").append(duplicatesByMd5).append('\n')
        append("requireMd5=").append(requireMd5).append('\n')
        append("nameHasDigit=").append(nameHasDigit).append('\n')
        append("nameHasCjk=").append(nameHasCjk).append('\n')
        append("skipRootFiles=").append(skipRootFiles).append('\n')
        append("skipUnknownTime=").append(skipUnknownTime).append('\n')
        append("nameHasLetter=").append(nameHasLetter).append('\n')
        append("excludeNameCjk=").append(excludeNameCjk).append('\n')
        append("excludeNameDigit=").append(excludeNameDigit).append('\n')
        append("nameRegex=").append(sanitize(nameRegex)).append('\n')
        append("keywordBaseNameOnly=").append(keywordBaseNameOnly).append('\n')
        append("uploadHourStart=").append(sanitize(uploadHourStart)).append('\n')
        append("uploadHourEnd=").append(sanitize(uploadHourEnd)).append('\n')
        append("minFolderDepth=").append(sanitize(minFolderDepth)).append('\n')
        append("maxFolderDepth=").append(sanitize(maxFolderDepth)).append('\n')
        append("excludeNameRegex=").append(sanitize(excludeNameRegex)).append('\n')
        append("uploadWeekdays=").append(sanitize(uploadWeekdays)).append('\n')
        // v1.5.0
        append("pathRegex=").append(sanitize(pathRegex)).append('\n')
        append("excludeUploaderRegex=").append(sanitize(excludeUploaderRegex)).append('\n')
        append("uploadYears=").append(sanitize(uploadYears)).append('\n')
        // v1.6.0
        append("excludePathRegex=").append(sanitize(excludePathRegex)).append('\n')
        append("uploaderRegex=").append(sanitize(uploaderRegex)).append('\n')
        append("uploadMonths=").append(sanitize(uploadMonths)).append('\n')
        append("onlyUnknownTime=").append(onlyUnknownTime).append('\n')
        append("autoExportSummary=").append(autoExportSummary).append('\n')
        // v1.7.0
        append("excludeYears=").append(sanitize(excludeYears)).append('\n')
        append("excludeMonths=").append(sanitize(excludeMonths)).append('\n')
        append("excludeWeekdays=").append(sanitize(excludeWeekdays)).append('\n')
        append("excludeNameLetter=").append(excludeNameLetter).append('\n')
        append("autoExportHtmlReport=").append(autoExportHtmlReport).append('\n')
        // v1.7.1
        append("excludeHourStart=").append(sanitize(excludeHourStart)).append('\n')
        append("excludeHourEnd=").append(sanitize(excludeHourEnd)).append('\n')
        append("excludeAfterDate=").append(sanitize(excludeAfterDate)).append('\n')
        append("excludeBeforeDate=").append(sanitize(excludeBeforeDate)).append('\n')
        append("excludeMinNameLen=").append(sanitize(excludeMinNameLen)).append('\n')
        append("excludeMaxNameLen=").append(sanitize(excludeMaxNameLen)).append('\n')
        // v1.7.3
        append("strictExtMatch=").append(strictExtMatch).append('\n')
        append("keywordCaseSensitive=").append(keywordCaseSensitive).append('\n')
        append("excludeKeywordAll=").append(excludeKeywordAll).append('\n')
        // v1.7.5
        append("onlyEmpty=").append(onlyEmpty).append('\n')
        append("skipHidden=").append(skipHidden).append('\n')
        append("nameStartsWithDigit=").append(nameStartsWithDigit).append('\n')
        append("pathUploaderAll=").append(pathUploaderAll).append('\n')
        // v1.7.7
        append("nameHasSpace=").append(nameHasSpace).append('\n')
        append("excludeNameSpace=").append(excludeNameSpace).append('\n')
        append("nameEndsWithDigit=").append(nameEndsWithDigit).append('\n')
        append("excludeMinMb=").append(sanitize(excludeMinMb)).append('\n')
        append("excludeMaxMb=").append(sanitize(excludeMaxMb)).append('\n')
        // v1.7.8
        append("nameEndsWithLetter=").append(nameEndsWithLetter).append('\n')
        append("excludeNameEndsWithLetter=").append(excludeNameEndsWithLetter).append('\n')
        append("excludeNameStartsWithDigit=").append(excludeNameStartsWithDigit).append('\n')
        append("nameEndsWithCjk=").append(nameEndsWithCjk).append('\n')
        // v1.7.10
        append("nameStartsWithLetter=").append(nameStartsWithLetter).append('\n')
        append("excludeNameStartsWithLetter=").append(excludeNameStartsWithLetter).append('\n')
        append("excludeNameEndsWithCjk=").append(excludeNameEndsWithCjk).append('\n')
        append("excludeNameEndsWithDigit=").append(excludeNameEndsWithDigit).append('\n')
        // v1.7.12
        append("keywordMinHits=").append(sanitize(keywordMinHits)).append('\n')
        append("excludeKeywordMinHits=").append(sanitize(excludeKeywordMinHits)).append('\n')
        append("extAll=").append(extAll).append('\n')
        append("excludeMinFolderDepth=").append(sanitize(excludeMinFolderDepth)).append('\n')
        append("excludeMaxFolderDepth=").append(sanitize(excludeMaxFolderDepth)).append('\n')
        // v1.7.14
        append("nameStartsWithCjk=").append(nameStartsWithCjk).append('\n')
        append("excludeNameStartsWithCjk=").append(excludeNameStartsWithCjk).append('\n')
        append("onlyRootFiles=").append(onlyRootFiles).append('\n')
        // v1.7.18
        append("extMinHits=").append(sanitize(extMinHits)).append('\n')
        append("excludeExtMinHits=").append(sanitize(excludeExtMinHits)).append('\n')
        append("nameContainsUploader=").append(nameContainsUploader).append('\n')
        append("excludeNameContainsUploader=").append(excludeNameContainsUploader).append('\n')
        // v1.7.19
        append("nameContainsGroup=").append(nameContainsGroup).append('\n')
        append("excludeNameContainsGroup=").append(excludeNameContainsGroup).append('\n')
        append("requireUploader=").append(requireUploader).append('\n')
        append("minBaseNameLen=").append(sanitize(minBaseNameLen)).append('\n')
        append("maxBaseNameLen=").append(sanitize(maxBaseNameLen)).append('\n')
        // v1.7.21
        append("nameContainsGroupCode=").append(nameContainsGroupCode).append('\n')
        append("excludeNameContainsGroupCode=").append(excludeNameContainsGroupCode).append('\n')
        // v1.7.23
        append("nameBaseAllDigits=").append(nameBaseAllDigits).append('\n')
        append("excludeNameBaseAllDigits=").append(excludeNameBaseAllDigits).append('\n')
        // v1.7.24
        append("nameBaseAllCjk=").append(nameBaseAllCjk).append('\n')
        append("excludeNameBaseAllCjk=").append(excludeNameBaseAllCjk).append('\n')
        append("nameBaseAllLetter=").append(nameBaseAllLetter).append('\n')
        append("excludeNameBaseAllLetter=").append(excludeNameBaseAllLetter).append('\n')
        // v1.7.25
        append("nameBaseAllAlnum=").append(nameBaseAllAlnum).append('\n')
        append("excludeNameBaseAllAlnum=").append(excludeNameBaseAllAlnum).append('\n')
        append("nameBaseAllCjkLetter=").append(nameBaseAllCjkLetter).append('\n')
        append("excludeNameBaseAllCjkLetter=").append(excludeNameBaseAllCjkLetter).append('\n')
        // v1.7.27
        append("minExtLen=").append(sanitize(minExtLen)).append('\n')
        append("maxExtLen=").append(sanitize(maxExtLen)).append('\n')
        append("nameHasFullwidth=").append(nameHasFullwidth).append('\n')
        append("excludeNameHasFullwidth=").append(excludeNameHasFullwidth).append('\n')
    }

    companion object {
        const val PREFS_KEY = "filter_draft"

        private fun sanitize(v: String): String = v.replace('\n', ' ').replace('\r', ' ')

        /** 解码；空串 / null / 坏内容返回默认草稿（= 界面初始状态：全类型勾选、递归开启）。 */
        fun decode(raw: String?): FilterDraft {
            var d = FilterDraft()
            if (raw.isNullOrBlank()) return d
            for (ln in raw.split('\n')) {
                val line = ln.trimEnd('\r')
                val eq = line.indexOf('=')
                if (eq <= 0) continue
                val key = line.substring(0, eq).trim()
                val v = line.substring(eq + 1)
                d = when (key) {
                    "types" -> d.copy(types = v.split(',').mapNotNull { FileCategory.byKey(it.trim()) }.toSet())
                    "customExts" -> d.copy(customExts = v)
                    "noExt" -> d.copy(noExt = v.toBoolean())
                    "excludeExts" -> d.copy(excludeExts = v)
                    "keyword" -> d.copy(keyword = v)
                    "excludeKeyword" -> d.copy(excludeKeyword = v)
                    "pathKeyword" -> d.copy(pathKeyword = v)
                    "uploaderKeyword" -> d.copy(uploaderKeyword = v)
                    "excludeUploaderKeyword" -> d.copy(excludeUploaderKeyword = v)
                    "excludePathKeyword" -> d.copy(excludePathKeyword = v)
                    "minMb" -> d.copy(minMb = v)
                    "maxMb" -> d.copy(maxMb = v)
                    "days" -> d.copy(days = v)
                    "recursive" -> d.copy(recursive = v.toBoolean())
                    "maxResults" -> d.copy(maxResults = v)
                    "maxTotalMb" -> d.copy(maxTotalMb = v)
                    "sortMode" -> d.copy(sortMode = v)
                    "dedupe" -> d.copy(dedupe = v.toBoolean())
                    "concurrency" -> d.copy(concurrency = v)
                    "wildcard" -> d.copy(wildcard = v.toBoolean())
                    "keywordAll" -> d.copy(keywordAll = v.toBoolean())
                    "olderDays" -> d.copy(olderDays = v)
                    "dirLayout" -> d.copy(dirLayout = DirLayout.fromKey(v.trim()).key)
                    "forceRedownload" -> d.copy(forceRedownload = v.toBoolean())
                    "pruneKeywords" -> d.copy(pruneKeywords = v)
                    "skipEmpty" -> d.copy(skipEmpty = v.toBoolean())
                    "onlyNew" -> d.copy(onlyNew = v.toBoolean())
                    "autoRetry" -> d.copy(autoRetry = v)
                    "speedLimitKbps" -> d.copy(speedLimitKbps = v)
                    "maxDepth" -> d.copy(maxDepth = v)
                    "maxScanSeconds" -> d.copy(maxScanSeconds = v)
                    "autoExportFailures" -> d.copy(autoExportFailures = v.toBoolean())
                    "filePrefix" -> d.copy(filePrefix = v)
                    "dirTemplate" -> d.copy(dirTemplate = v)
                    "perGroupLimit" -> d.copy(perGroupLimit = v)
                    "verifyMd5" -> d.copy(verifyMd5 = v.toBoolean())
                    "keywordMode" -> d.copy(keywordMode = NameMatchMode.fromKey(v.trim()).key)
                    "dedupeKeep" -> d.copy(dedupeKeep = DedupeKeep.fromKey(v.trim()).key)
                    "afterDate" -> d.copy(afterDate = v)
                    "beforeDate" -> d.copy(beforeDate = v)
                    "fileNameTemplate" -> d.copy(fileNameTemplate = v)
                    "minDownloadTimes" -> d.copy(minDownloadTimes = v)
                    "skipDead" -> d.copy(skipDead = v.toBoolean())
                    "nfkc" -> d.copy(nfkc = v.toBoolean())
                    "perGroupMaxMb" -> d.copy(perGroupMaxMb = v)
                    "wifiOnly" -> d.copy(wifiOnly = v.toBoolean())
                    "chargeOnly" -> d.copy(chargeOnly = v.toBoolean())
                    "maxDownloadTimes" -> d.copy(maxDownloadTimes = v)
                    "recentHours" -> d.copy(recentHours = v)
                    "minNameLen" -> d.copy(minNameLen = v)
                    "maxNameLen" -> d.copy(maxNameLen = v)
                    "excludeNoExt" -> d.copy(excludeNoExt = v.toBoolean())
                    "dedupeByName" -> d.copy(dedupeByName = v.toBoolean())
                    "autoCleanParts" -> d.copy(autoCleanParts = v.toBoolean())
                    "onlyAdded" -> d.copy(onlyAdded = v.toBoolean())
                    "duplicatesOnly" -> d.copy(duplicatesOnly = v.toBoolean())
                    "duplicatesByMd5" -> d.copy(duplicatesByMd5 = v.toBoolean())
                    "requireMd5" -> d.copy(requireMd5 = v.toBoolean())
                    "nameHasDigit" -> d.copy(nameHasDigit = v.toBoolean())
                    "nameHasCjk" -> d.copy(nameHasCjk = v.toBoolean())
                    "skipRootFiles" -> d.copy(skipRootFiles = v.toBoolean())
                    "skipUnknownTime" -> d.copy(skipUnknownTime = v.toBoolean())
                    "nameHasLetter" -> d.copy(nameHasLetter = v.toBoolean())
                    "excludeNameCjk" -> d.copy(excludeNameCjk = v.toBoolean())
                    "excludeNameDigit" -> d.copy(excludeNameDigit = v.toBoolean())
                    "nameRegex" -> d.copy(nameRegex = v)
                    "keywordBaseNameOnly" -> d.copy(keywordBaseNameOnly = v.toBoolean())
                    "uploadHourStart" -> d.copy(uploadHourStart = v)
                    "uploadHourEnd" -> d.copy(uploadHourEnd = v)
                    "minFolderDepth" -> d.copy(minFolderDepth = v)
                    "maxFolderDepth" -> d.copy(maxFolderDepth = v)
                    "excludeNameRegex" -> d.copy(excludeNameRegex = v)
                    "uploadWeekdays" -> d.copy(uploadWeekdays = v)
                    "pathRegex" -> d.copy(pathRegex = v)
                    "excludeUploaderRegex" -> d.copy(excludeUploaderRegex = v)
                    "uploadYears" -> d.copy(uploadYears = v)
                    "excludePathRegex" -> d.copy(excludePathRegex = v)
                    "uploaderRegex" -> d.copy(uploaderRegex = v)
                    "uploadMonths" -> d.copy(uploadMonths = v)
                    "onlyUnknownTime" -> d.copy(onlyUnknownTime = v.toBoolean())
                    "autoExportSummary" -> d.copy(autoExportSummary = v.toBoolean())
                    "excludeYears" -> d.copy(excludeYears = v)
                    "excludeMonths" -> d.copy(excludeMonths = v)
                    "excludeWeekdays" -> d.copy(excludeWeekdays = v)
                    "excludeNameLetter" -> d.copy(excludeNameLetter = v.toBoolean())
                    "autoExportHtmlReport" -> d.copy(autoExportHtmlReport = v.toBoolean())
                    "excludeHourStart" -> d.copy(excludeHourStart = v)
                    "excludeHourEnd" -> d.copy(excludeHourEnd = v)
                    "excludeAfterDate" -> d.copy(excludeAfterDate = v)
                    "excludeBeforeDate" -> d.copy(excludeBeforeDate = v)
                    "excludeMinNameLen" -> d.copy(excludeMinNameLen = v)
                    "excludeMaxNameLen" -> d.copy(excludeMaxNameLen = v)
                    "strictExtMatch" -> d.copy(strictExtMatch = v.toBoolean())
                    "keywordCaseSensitive" -> d.copy(keywordCaseSensitive = v.toBoolean())
                    "excludeKeywordAll" -> d.copy(excludeKeywordAll = v.toBoolean())
                    "onlyEmpty" -> d.copy(onlyEmpty = v.toBoolean())
                    "skipHidden" -> d.copy(skipHidden = v.toBoolean())
                    "nameStartsWithDigit" -> d.copy(nameStartsWithDigit = v.toBoolean())
                    "pathUploaderAll" -> d.copy(pathUploaderAll = v.toBoolean())
                    "nameHasSpace" -> d.copy(nameHasSpace = v.toBoolean())
                    "excludeNameSpace" -> d.copy(excludeNameSpace = v.toBoolean())
                    "nameEndsWithDigit" -> d.copy(nameEndsWithDigit = v.toBoolean())
                    "excludeMinMb" -> d.copy(excludeMinMb = v)
                    "excludeMaxMb" -> d.copy(excludeMaxMb = v)
                    "nameEndsWithLetter" -> d.copy(nameEndsWithLetter = v.toBoolean())
                    "excludeNameEndsWithLetter" -> d.copy(excludeNameEndsWithLetter = v.toBoolean())
                    "excludeNameStartsWithDigit" -> d.copy(excludeNameStartsWithDigit = v.toBoolean())
                    "nameEndsWithCjk" -> d.copy(nameEndsWithCjk = v.toBoolean())
                    "nameStartsWithLetter" -> d.copy(nameStartsWithLetter = v.toBoolean())
                    "excludeNameStartsWithLetter" -> d.copy(excludeNameStartsWithLetter = v.toBoolean())
                    "excludeNameEndsWithCjk" -> d.copy(excludeNameEndsWithCjk = v.toBoolean())
                    "excludeNameEndsWithDigit" -> d.copy(excludeNameEndsWithDigit = v.toBoolean())
                    "keywordMinHits" -> d.copy(keywordMinHits = v)
                    "excludeKeywordMinHits" -> d.copy(excludeKeywordMinHits = v)
                    "extAll" -> d.copy(extAll = v.toBoolean())
                    "excludeMinFolderDepth" -> d.copy(excludeMinFolderDepth = v)
                    "excludeMaxFolderDepth" -> d.copy(excludeMaxFolderDepth = v)
                    "nameStartsWithCjk" -> d.copy(nameStartsWithCjk = v.toBoolean())
                    "excludeNameStartsWithCjk" -> d.copy(excludeNameStartsWithCjk = v.toBoolean())
                    "onlyRootFiles" -> d.copy(onlyRootFiles = v.toBoolean())
                    "extMinHits" -> d.copy(extMinHits = v)
                    "excludeExtMinHits" -> d.copy(excludeExtMinHits = v)
                    "nameContainsUploader" -> d.copy(nameContainsUploader = v.toBoolean())
                    "excludeNameContainsUploader" -> d.copy(excludeNameContainsUploader = v.toBoolean())
                    "nameContainsGroup" -> d.copy(nameContainsGroup = v.toBoolean())
                    "excludeNameContainsGroup" -> d.copy(excludeNameContainsGroup = v.toBoolean())
                    "requireUploader" -> d.copy(requireUploader = v.toBoolean())
                    "minBaseNameLen" -> d.copy(minBaseNameLen = v)
                    "maxBaseNameLen" -> d.copy(maxBaseNameLen = v)
                    "nameContainsGroupCode" -> d.copy(nameContainsGroupCode = v.toBoolean())
                    "excludeNameContainsGroupCode" -> d.copy(excludeNameContainsGroupCode = v.toBoolean())
                    "nameBaseAllDigits" -> d.copy(nameBaseAllDigits = v.toBoolean())
                    "excludeNameBaseAllDigits" -> d.copy(excludeNameBaseAllDigits = v.toBoolean())
                    "nameBaseAllCjk" -> d.copy(nameBaseAllCjk = v.toBoolean())
                    "excludeNameBaseAllCjk" -> d.copy(excludeNameBaseAllCjk = v.toBoolean())
                    "nameBaseAllLetter" -> d.copy(nameBaseAllLetter = v.toBoolean())
                    "excludeNameBaseAllLetter" -> d.copy(excludeNameBaseAllLetter = v.toBoolean())
                    "nameBaseAllAlnum" -> d.copy(nameBaseAllAlnum = v.toBoolean())
                    "excludeNameBaseAllAlnum" -> d.copy(excludeNameBaseAllAlnum = v.toBoolean())
                    "nameBaseAllCjkLetter" -> d.copy(nameBaseAllCjkLetter = v.toBoolean())
                    "excludeNameBaseAllCjkLetter" -> d.copy(excludeNameBaseAllCjkLetter = v.toBoolean())
                    "minExtLen" -> d.copy(minExtLen = v)
                    "maxExtLen" -> d.copy(maxExtLen = v)
                    "nameHasFullwidth" -> d.copy(nameHasFullwidth = v.toBoolean())
                    "excludeNameHasFullwidth" -> d.copy(excludeNameHasFullwidth = v.toBoolean())
                    else -> d
                }
            }
            return d
        }
    }
}
