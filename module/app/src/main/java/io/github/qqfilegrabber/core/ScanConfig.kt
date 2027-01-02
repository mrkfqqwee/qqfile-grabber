package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * v1.7.26：后缀匹配时取「去扩展名后的主体」的候选串。
 * 和 [FileClassifier.extensionOf] / [ScanConfig.baseNameWithoutExt] 同口径：结尾孤点（如「纪要.」）算无后缀，
 * 不能把末尾孤点当扩展名分隔符去掉，否则「纪要」的结尾匹配会误命中「纪要.」。
 */
private fun baseForSuffix(name: String): String =
    if (FileClassifier.extensionOf(name).isEmpty()) name else name.substringBeforeLast('.', name)

/**
 * 一次扫描/抓取的完整筛选配置。
 *
 * @param types 勾选的文件大类；与 [customExts]、[noExt] 同时为空/关闭时表示「不限类型」（方便只按名称关键词搜）
 * @param customExts 自定义后缀（小写、不含前导点），如 sai / blend / _v2：
 *   文件名的结尾（含扩展名部分，或去掉扩展名后的名字结尾）或扩展名命中任意一个就算通过
 * @param noExt 「空白后缀」：文件名没有扩展名（如 README、Makefile、报告）时也算通过
 * @param excludeExts 排除后缀：文件名后缀 / 去掉扩展名后的名字结尾 / 扩展名命中任意一个就直接排除（例：png, zip, _tmp）
 * @param keyword 自定义名称关键词：空格/逗号/顿号/分号分隔多个词，文件名包含任意一个就命中（忽略大小写，空 = 不限）；
 *   v1.7.16 起支持用英文双引号 `"..."` 或中文双引号 `“...”` 把带空格/逗号的整段词包成一个词（如 `"期末 试卷"`），引号不参与匹配；对排除词等同样生效
 * @param excludeKeyword 排除词：同样支持多个词，文件名包含任意一个就被排除（空 = 不限）
 * @param pathKeyword 路径关键词：只保留所在文件夹路径包含这些词的文件（多个词命中任意一个即可；空/根目录不命中；空 = 不限）
 * @param uploaderKeyword 上传者关键词：只保留上传人名字包含这些词的文件（多个词命中任意一个即可；空 = 不限）
 * @param excludeUploaderKeyword 排除上传者：上传人名字包含任意一个词就排除（空 = 不排除）
 * @param excludePathKeyword 排除路径：所在文件夹路径包含任意一个词就排除（空 = 不排除；根目录 "" 不会被排除）
 * @param maxResults 最多要前 N 个命中（0 = 不限；达到 N 个后扫描提前结束）
 * @param sortMode 下载顺序（见 [SortMode]；"" = 扫描顺序）
 * @param dedupe 重复文件只下一次（同 MD5，或同名同大小）
 * @param maxTotalBytes 单次下载体积预算（0 = 不限；装不下的跳过、继续试后面的）
 * @param concurrency 同时下载数（1~4，默认 2）
 * @param minSizeBytes 最小体积（0 = 不限）
 * @param maxSizeBytes 最大体积（0 = 不限）
 * @param afterDays 只抓最近 N 天内上传的（0 = 不限；上传时间缺失时不过滤）
 * @param recursive 是否递归子文件夹
 * @param wildcard 关键词通配符（v1.1.0）：开 = 带 `*` / `?` 的词按整名通配符匹配（`*` 任意多个字符、`?` 单个字符，
 *   不带通配符的词仍按包含匹配），对「自定义名称」和「排除词」都生效
 * @param keywordAll 关键词全部命中（v1.1.0）：开 = 多个关键词必须「全部」命中才通过（默认任意一个命中即可）；只作用于「自定义名称」
 * @param olderThanDays 只抓 N 天以前上传的旧文件（v1.1.0；0 = 不限；上传时间缺失时不过滤）
 * @param dirLayout 保存目录结构（v1.1.0，见 [DirLayout]；默认按类型分目录）
 * @param forceRedownload 强制重新下载（v1.1.0）：忽略「已下载自动跳过」，已存在/已下过的也重新下一遍
 * @param pruneKeywords 跳过这些目录（v1.2.0）：文件夹路径包含任意一个词就整棵子树不下探（不列文件、不入队）
 * @param skipEmpty 跳过 0 字节空文件（v1.2.0）：群文件里的占位空文件不算命中
 * @param onlyNew 只抓新文件（v1.2.0）：本地已经有的文件不算命中（只影响预览/统计/下载计划；和 forceRedownload 同时开时不生效）
 * @param autoRetry 下载失败自动重试轮数（v1.2.0，0~3）：每一轮只补下上一轮没下成的
 * @param speedLimitKbps 下载限速 KB/s（v1.2.0，0 = 不限速）
 * @param maxDepth 最多下探几层子文件夹（v1.3.0，0 = 不限）：根目录算第 0 层，直接子文件夹算第 1 层
 * @param maxScanSeconds 单个群扫描最长秒数（v1.3.0，0 = 不限）：到点后停止扫描该群并记一条提示
 * @param autoExportFailures 下载有失败项时自动把失败清单 CSV 写到保存根目录（v1.3.2，默认关）
 * @param filePrefix 保存文件名前缀（v1.3.2，空 = 不加；支持 `{群名}` 占位）
 * @param dirTemplate 自定义保存目录模板（v1.3.4；dirLayout = template 时生效，见 [Formats.relativeDirTemplate]）
 * @param perGroupLimit 每个群最多保留前 N 个命中（v1.3.4，0 = 不限；和全局 maxResults 同时设置时两个上限都生效）
 * @param verifyMd5 下载完成后校验 MD5（v1.3.4）：群文件条目带 MD5 时，下载到 .part 后核对，不一致删掉残片换下一个源/记失败
 * @param keywordMode 自定义名称 / 排除词的匹配方式（v1.3.4，见 [NameMatchMode]；wildcard 开启时按通配符）
 * @param dedupeKeep 去重保留策略（v1.3.4，见 [DedupeKeep]；dedupe = true 时生效）
 * @param afterDate 只抓该日期（YYYY-MM-DD）当天及以后上传的（v1.3.4，空 = 不限；格式不对按不限制）
 * @param beforeDate 只抓该日期（YYYY-MM-DD）当天及以前上传的（v1.3.4，空 = 不限；格式不对按不限制）
 * @param fileNameTemplate 保存文件名模板（v1.4.0；空 = 用原文件名；支持 {原名} {基名} {扩展名} {群名} {群号} {上传者} {日期} {序号}）
 * @param minDownloadTimes 只抓下载次数 >= N 的热门文件（v1.4.0；0 = 不限）
 * @param skipDead 跳过已失效文件（v1.4.0；群文件条目 deadTime > 0 时排除）
 * @param nfkc 全半角归一化（v1.4.0）：匹配文件名 / 路径 / 上传者 / 关键词前先做 NFKC（全角转半角）
 * @param perGroupMaxBytes 每个群下载体积上限（v1.4.0；0 = 不限；按下载顺序装，超出的跳过）
 * @param wifiOnly 仅 Wi-Fi 时下载（v1.4.0）：移动网络下拒绝开始下载
 * @param chargeOnly 仅充电时下载（v1.4.0）：未充电时拒绝开始下载
 * @param maxDownloadTimes 最多下载次数上限（v1.4.2）：只抓下载次数 <= N 的冷门文件（0 = 不限；可和 minDownloadTimes 叠加成区间）
 * @param recentHours 只抓最近 N 小时内上传的文件（v1.4.2；0 = 不限；上传时间缺失时不过滤）
 * @param minNameLen 文件名最短长度（v1.4.2；按文件名完整字符数，0 = 不限）
 * @param maxNameLen 文件名最长长度（v1.4.2；按文件名完整字符数，0 = 不限）
 * @param excludeNoExt 排除空白后缀（v1.4.2）：没有扩展名的文件一律不要，只要带扩展名的
 * @param dedupeByName 同名去重（v1.4.2）：去重时按文件名（忽略大小写）归组，不看 MD5/大小；dedupe = true 时生效
 * @param autoCleanParts 任务结束后自动清理残留 .part 临时文件（v1.4.2；下载/重试完成、取消后自动清）
 * @param onlyAdded 只抓较上次扫描新增的文件（v1.4.2；首次扫描没有对比基准不剔除；和只抓新文件可叠加）
 * @param duplicatesOnly 只抓重复文件（v1.4.4）：扫描后仅保留出现 ≥2 次的文件（默认按文件名忽略大小写归组，或按 MD5 归组）
 * @param duplicatesByMd5 只抓重复文件时按 MD5 判定（v1.4.4；空 MD5 不参与；需同时开启 duplicatesOnly）
 * @param requireMd5 只抓带 MD5 的群文件（v1.4.4）：md5 为空的条目直接不算命中
 * @param nameHasDigit 只抓文件名含数字的文件（v1.4.4；v1.4.7 起按去掉扩展名后的名字主体判断，mp3/mp4/7z 扩展名里的数字不算）
 * @param nameHasCjk 只抓文件名含中文（CJK 汉字）的文件（v1.4.4）
 * @param skipRootFiles 排除根目录文件，只抓子文件夹里的（v1.4.4；根目录文件夹路径为空）
 * @param skipUnknownTime 跳过上传时间未知的文件（v1.4.4）：uploadTimeSec <= 0 的直接不算命中
 * @param nameHasLetter 只抓文件名主体含英文字母的文件（v1.4.6）：去掉扩展名后的名字里 A-Z / a-z（含全角英文字母）至少一个才算命中
 * @param excludeNameCjk 排除文件名含中文（CJK 汉字）的文件（v1.4.6）
 * @param excludeNameDigit 排除文件名含数字的文件（v1.4.6；v1.4.7 起按去掉扩展名后的名字主体判断，mp3/mp4/7z 扩展名里的数字不算）
 * @param nameRegex 文件名正则表达式（v1.4.8，空 = 不用）：对完整文件名（含扩展名）做忽略大小写的包含匹配，如 `^第[0-9]+课.*\.pdf$`；语法不对时核心层按不命中处理（界面会先拦下）
 * @param keywordBaseNameOnly 关键词/排除词只匹配文件名主体（v1.4.8）：去掉扩展名后再匹配，避免搜 `pdf` 把全部 pdf 文件的扩展名都算命中
 * @param uploadHourStart 上传时段开始小时（v1.4.8，0~23，按北京时间 UTC+8；-1 = 不限）；只填开始 = 从该小时到 23:59
 * @param uploadHourEnd 上传时段结束小时（v1.4.8，0~23，按北京时间 UTC+8；-1 = 不限）；开始 > 结束表示跨夜（如 22 到 6）；只填结束 = 0 点到该小时；上传时间缺失不过滤
 * @param minFolderDepth 所在文件夹最少层数（v1.4.8，0 = 不限；根目录 = 0，/资料 = 1，/资料/子目录 = 2）
 * @param maxFolderDepth 所在文件夹最多层数（v1.4.8，0 = 不限；和 minFolderDepth 可单独/叠加使用）
 * @param excludeNameRegex 排除文件名正则（v1.4.9，空 = 不用）：完整文件名忽略大小写包含匹配，命中即排除；非法正则按不排除处理
 * @param uploadWeekdays 上传星期（v1.4.9，空 = 不限）：北京时间，1=周一…7=周日，支持 1,3,5 / 1-5 / 周一~周五；上传时间未知不过滤
 * @param pathRegex 路径正则（v1.5.0，空 = 不用）：对所在文件夹完整路径（不含文件名）做忽略大小写的包含匹配；语法不对按不命中处理（界面先拦下）
 * @param excludeUploaderRegex 排除上传者正则（v1.5.0，空 = 不用）：上传者名字忽略大小写包含匹配，命中即排除；语法不对按不排除处理
 * @param uploadYears 上传年份（v1.5.0，空 = 不限）：北京时间年份，支持 2024,2026 / 2024-2027（全角/区间符号也认）；上传时间未知不过滤
 * @param excludePathRegex 排除路径正则（v1.6.0，空 = 不用）：对所在文件夹完整路径（不含文件名）做忽略大小写的包含匹配，命中即排除；语法不对按不排除处理
 * @param uploaderRegex 上传者正则（v1.6.0，空 = 不用）：上传者名字忽略大小写包含匹配，不命中就排除；语法不对按不命中处理
 * @param uploadMonths 上传月份（v1.6.0，空 = 不限）：北京时间月份 1~12，支持 1,3,12 / 1-6（全角/区间符号也认）；上传时间未知不过滤
 * @param onlyUnknownTime 只抓上传时间未知的文件（v1.6.0）：uploadTimeSec <= 0 的才算命中；和 skipUnknownTime 同时开时没有文件能命中
 * @param autoExportSummary 任务结束后自动导出合并总清单 CSV（v1.6.0）：下载/重试完成且未取消、有命中时写 总清单_时间.csv 到保存根目录
 * @param excludeYears 排除上传年份（v1.7.0，空 = 不排除）：北京时间年份命中集合的不要，支持多选/区间/全角；上传时间未知不过滤
 * @param excludeMonths 排除上传月份（v1.7.0，空 = 不排除）：北京时间月份 1~12 命中集合的不要，支持多选/区间/全角；上传时间未知不过滤
 * @param excludeWeekdays 排除上传星期（v1.7.0，空 = 不排除）：北京时间星期（1=周一…7=周日）命中掩码的不要，支持 1,3,5 / 1-5 / 周一~周五；上传时间未知不过滤
 * @param excludeNameLetter 排除文件名含英文字母（v1.7.0）：去掉扩展名后的名字主体含 A-Z/a-z（含全角字母）就排除；和 nameHasLetter 互斥
 * @param autoExportHtmlReport 任务结束后自动导出 HTML 报告（v1.7.0）：下载/重试完成且未取消、有命中时写 扫描报告_时间.html 到保存根目录
 * @param strictExtMatch 后缀严格模式（v1.7.3）：开 = 自定义后缀 / 排除后缀只按「扩展名完全相等」匹配（不再匹配文件名结尾 / 基名结尾）；
 *   例如只填 pdf 时开启后只命中 xx.pdf，不会误命中 mypdf.txt / word文档
 * @param keywordCaseSensitive 关键词大小写敏感（v1.7.3）：开 = 自定义名称关键词和排除词区分大小写（包含/开头/结尾/精确/通配符都按原大小写）；
 *   默认关（忽略大小写，和旧版一致）
 * @param excludeKeywordAll 排除词全部命中才排除（v1.7.3）：开 = 多个排除词必须全部命中才排除（默认任意一个命中就排除）
 * @param nameHasSpace 只抓文件名含空格的（v1.7.7）：完整文件名去掉首尾空白后，中间含空格/全角空格/制表符才算命中；和 excludeNameSpace 互斥
 * @param excludeNameSpace 排除文件名含空格的（v1.7.7）：完整文件名去掉首尾空白后，中间含空白字符就排除；和 nameHasSpace 互斥
 * @param nameEndsWithDigit 只抓文件名主体以数字结尾的（v1.7.7）：去掉扩展名并去掉尾部空白后最后一个字符是数字；和 excludeNameDigit 互斥
 * @param excludeMinSizeBytes 排除大小区间下限（v1.7.7，0 = 不限；按字节含边界）
 * @param excludeMaxSizeBytes 排除大小区间上限（v1.7.7，0 = 不限；只填一边时另一边不限；落在区间内即排除）
 * @param nameContainsGroup 只抓文件名（含扩展名，忽略大小写；NFKC 跟随开关）包含所在群名的文件（v1.7.19）；群名为空时不命中
 * @param excludeNameContainsGroup 排除文件名（含扩展名，忽略大小写；NFKC 跟随开关）包含所在群名的文件（v1.7.19）；群名为空时不排除
 * @param requireUploader 只抓带上传者名字的文件（v1.7.19）：上传者为空/纯空白时跳过
 * @param minBaseNameLen 文件名主体（去掉扩展名后）最短长度（v1.7.19，按码点；0 = 不限）
 * @param maxBaseNameLen 文件名主体（去掉扩展名后）最长长度（v1.7.19，按码点；0 = 不限）
 * @param nameContainsGroupCode 只抓文件名（含扩展名）包含所在群号的文件（v1.7.21）；群号 <= 0 时不命中
 * @param excludeNameContainsGroupCode 排除文件名（含扩展名）包含所在群号的文件（v1.7.21）；群号 <= 0 时不排除
 * @param nameBaseAllDigits 只抓文件名主体（去掉扩展名、忽略首尾空白）全是数字的文件（v1.7.23）；空主体不算
 * @param excludeNameBaseAllDigits 排除文件名主体全是数字的文件（v1.7.23）；空主体不排除
 * @param nameBaseAllCjk 只抓文件名主体（去掉扩展名、忽略首尾空白）全是中文汉字的文件（v1.7.24）；空主体/含标点字母数字不算
 * @param excludeNameBaseAllCjk 排除文件名主体全是中文汉字的文件（v1.7.24）；空主体不排除
 * @param nameBaseAllLetter 只抓文件名主体（去掉扩展名、忽略首尾空白）全是英文字母（A-Z/a-z，全角字母也算）的文件（v1.7.24）；空主体不算
 * @param excludeNameBaseAllLetter 排除文件名主体全是英文字母的文件（v1.7.24）；空主体不排除
 */
data class ScanConfig(
    val groupCode: Long = 0,
    val groupName: String = "",
    val types: Set<FileCategory> = FileCategory.values().toSet(),
    val customExts: Set<String> = emptySet(),
    val noExt: Boolean = false,
    val excludeExts: Set<String> = emptySet(),
    val keyword: String = "",
    val excludeKeyword: String = "",
    val pathKeyword: String = "",
    val uploaderKeyword: String = "",
    val excludeUploaderKeyword: String = "",
    val excludePathKeyword: String = "",
    val maxResults: Int = 0,
    val sortMode: String = "",
    val dedupe: Boolean = false,
    val maxTotalBytes: Long = 0,
    val concurrency: Int = 2,
    val minSizeBytes: Long = 0,
    val maxSizeBytes: Long = 0,
    val afterDays: Int = 0,
    val recursive: Boolean = true,
    val wildcard: Boolean = false,
    val keywordAll: Boolean = false,
    val olderThanDays: Int = 0,
    val dirLayout: String = DirLayout.CATEGORY.key,
    val forceRedownload: Boolean = false,
    // ---- v1.2.0 新增 ----
    val pruneKeywords: String = "",
    val skipEmpty: Boolean = false,
    val onlyNew: Boolean = false,
    val autoRetry: Int = 0,
    val speedLimitKbps: Int = 0,
    // ---- v1.3.0 新增 ----
    val maxDepth: Int = 0,
    val maxScanSeconds: Int = 0,
    // ---- v1.3.2 新增 ----
    val autoExportFailures: Boolean = false,
    val filePrefix: String = "",
    // ---- v1.3.4 新增 ----
    val dirTemplate: String = "",
    val perGroupLimit: Int = 0,
    val verifyMd5: Boolean = false,
    val keywordMode: String = NameMatchMode.CONTAINS.key,
    val dedupeKeep: String = DedupeKeep.FIRST.key,
    val afterDate: String = "",
    val beforeDate: String = "",
    // ---- v1.4.0 新增 ----
    val fileNameTemplate: String = "",
    val minDownloadTimes: Int = 0,
    val skipDead: Boolean = false,
    val nfkc: Boolean = false,
    val perGroupMaxBytes: Long = 0,
    val wifiOnly: Boolean = false,
    val chargeOnly: Boolean = false,
    // ---- v1.4.2 新增 ----
    val maxDownloadTimes: Int = 0,
    val recentHours: Int = 0,
    val minNameLen: Int = 0,
    val maxNameLen: Int = 0,
    val excludeNoExt: Boolean = false,
    val dedupeByName: Boolean = false,
    val autoCleanParts: Boolean = false,
    val onlyAdded: Boolean = false,
    // ---- v1.4.4 新增 ----
    val duplicatesOnly: Boolean = false,
    val duplicatesByMd5: Boolean = false,
    val requireMd5: Boolean = false,
    val nameHasDigit: Boolean = false,
    val nameHasCjk: Boolean = false,
    val skipRootFiles: Boolean = false,
    val skipUnknownTime: Boolean = false,
    // ---- v1.4.6 新增 ----
    val nameHasLetter: Boolean = false,
    val excludeNameCjk: Boolean = false,
    val excludeNameDigit: Boolean = false,
    // ---- v1.4.8 新增 ----
    val nameRegex: String = "",
    val keywordBaseNameOnly: Boolean = false,
    val uploadHourStart: Int = -1,
    val uploadHourEnd: Int = -1,
    val minFolderDepth: Int = 0,
    val maxFolderDepth: Int = 0,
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
    /** 排除上传时段（北京时间 0~23；-1 = 未设置；start > end 表示跨夜）；上传时间未知不过滤。 */
    val excludeHourStart: Int = -1,
    val excludeHourEnd: Int = -1,
    /** 排除上传日期区间（本地时区含起止当天，YYYY-MM-DD；落在区间内的不要；可只填一边）；时间未知不过滤。 */
    val excludeAfterDate: String = "",
    val excludeBeforeDate: String = "",
    /** 排除文件名长度范围（按码点，含边界；只填一边时另一边不限；0/空 = 不排除）。 */
    val excludeMinNameLen: Int = 0,
    val excludeMaxNameLen: Int = 0,
    // ---- v1.7.3 新增 ----
    /** 后缀严格模式：自定义后缀 / 排除后缀只按扩展名完全相等匹配（不再匹配文件名结尾 / 基名结尾）。 */
    val strictExtMatch: Boolean = false,
    /** 关键词大小写敏感：自定义名称关键词和排除词都区分大小写（默认 false = 忽略大小写）。 */
    val keywordCaseSensitive: Boolean = false,
    /** 排除词全部命中才排除：true = 排除词 AND，false = 任意一个命中就排除。 */
    val excludeKeywordAll: Boolean = false,
    // ---- v1.7.5 新增 ----
    /** 只抓 0 字节空文件（和 skipEmpty 互斥：界面二选一；同时开则没有任何文件能命中）。 */
    val onlyEmpty: Boolean = false,
    /** 排除隐藏文件：文件名（去首尾空白）以 . 开头就跳过。 */
    val skipHidden: Boolean = false,
    /** 只抓文件名主体（去掉扩展名后）以数字开头的文件（NFKC 开启时全角数字先归一）。 */
    val nameStartsWithDigit: Boolean = false,
    /** 路径关键词与上传者关键词是否要求「全部词都命中」才保留（true = AND，false = 任意命中）。 */
    val pathUploaderAll: Boolean = false,
    // ---- v1.7.7 新增 ----
    /** 只抓文件名含空白字符（完整文件名 trim 后中间含空格/全角空格/制表符）。 */
    val nameHasSpace: Boolean = false,
    /** 排除文件名含空白字符（完整文件名 trim 后中间含空格/全角空格/制表符就排除）。 */
    val excludeNameSpace: Boolean = false,
    /** 只抓文件名主体（去掉扩展名）以数字结尾的文件（忽略主体尾部空白）。 */
    val nameEndsWithDigit: Boolean = false,
    /** 排除大小区间下限（字节，含边界；0 = 不限）。 */
    val excludeMinSizeBytes: Long = 0L,
    /** 排除大小区间上限（字节，含边界；0 = 不限；只填下限时排除 >= 下限，只填上限时排除 <= 上限）。 */
    val excludeMaxSizeBytes: Long = 0L,
    // ---- v1.7.8 新增 ----
    /** 只抓文件名主体（去掉扩展名）以英文字母结尾的文件（忽略主体尾部空白，A-Z/a-z/全角字母）。 */
    val nameEndsWithLetter: Boolean = false,
    /** 排除文件名主体以英文字母结尾的文件。 */
    val excludeNameEndsWithLetter: Boolean = false,
    /** 排除文件名主体以数字开头的文件（忽略主体开头空白）。 */
    val excludeNameStartsWithDigit: Boolean = false,
    /** 只抓文件名主体以中文（CJK 汉字）结尾的文件（忽略主体尾部空白）。 */
    val nameEndsWithCjk: Boolean = false,
    // ---- v1.7.10 新增 ----
    /** 只抓文件名主体（去掉扩展名）以英文字母开头的文件（忽略主体开头空白，A-Z/a-z/全角字母）。 */
    val nameStartsWithLetter: Boolean = false,
    /** 排除文件名主体以英文字母开头的文件（忽略主体开头空白）。 */
    val excludeNameStartsWithLetter: Boolean = false,
    /** 排除文件名主体以中文（CJK 汉字）结尾的文件（忽略主体尾部空白）。 */
    val excludeNameEndsWithCjk: Boolean = false,
    /** 排除文件名主体以数字结尾的文件（忽略主体尾部空白）。 */
    val excludeNameEndsWithDigit: Boolean = false,
    // ---- v1.7.12 新增 ----
    /** 关键词至少命中 N 个（按去重词条统计，0 = 按任意/全部规则；>0 时优先于 keywordAll；空关键词不限制）。 */
    val keywordMinHits: Int = 0,
    /** 排除词至少命中 N 个才排除（按去重词条统计，0 = 按任意/全部规则；>0 时优先于 excludeKeywordAll；空排除词不限制）。 */
    val excludeKeywordMinHits: Int = 0,
    /** 自定义后缀全部命中（v1.7.12）：开 = 每个自定义后缀词都要各自命中才抓（空后缀列表不限制）；默认关 = 任意一个命中。 */
    val extAll: Boolean = false,
    /** 排除所在文件夹深度下限（v1.7.12，根目录 0，0 = 不限；与上限同时满足即排除）。 */
    val excludeMinFolderDepth: Int = 0,
    /** 排除所在文件夹深度上限（v1.7.12，0 = 不限；只填一边时另一边不限）。 */
    val excludeMaxFolderDepth: Int = 0,
    // ---- v1.7.14 新增 ----
    /** 只抓文件名主体（去掉扩展名后）以中文（CJK 汉字）开头的文件（忽略主体开头空白，含扩展 B 生僻字）。 */
    val nameStartsWithCjk: Boolean = false,
    /** 排除文件名主体以中文（CJK 汉字）开头的文件（忽略主体开头空白）。 */
    val excludeNameStartsWithCjk: Boolean = false,
    /** 只抓群根目录文件（所在文件夹为空）；和 skipRootFiles 同时开时没有任何文件能命中。 */
    val onlyRootFiles: Boolean = false,
    // ---- v1.7.18 新增 ----
    /** 自定义后缀至少命中 N 个（按去重后缀词条统计，0 = 按任意/全部规则；>0 时优先于 extAll；空后缀列表不限制）。 */
    val extMinHits: Int = 0,
    /** 排除后缀至少命中 N 个才排除（按去重排除后缀词条统计，0 = 任意一个命中就排除；>0 时达阈值才排除）。 */
    val excludeExtMinHits: Int = 0,
    /** 只抓文件名（含扩展名，忽略大小写；NFKC 跟随开关）包含上传者名字（trim 后）的文件；上传者名字为空时不命中。 */
    val nameContainsUploader: Boolean = false,
    /** 排除文件名（含扩展名，忽略大小写；NFKC 跟随开关）包含上传者名字（trim 后）的文件；上传者名字为空时不排除。 */
    val excludeNameContainsUploader: Boolean = false,
    // ---- v1.7.19 新增 ----
    /** 只抓文件名（含扩展名，忽略大小写；NFKC 跟随开关）包含所在群名（trim 后）的文件；群名为空时不命中。 */
    val nameContainsGroup: Boolean = false,
    /** 排除文件名（含扩展名，忽略大小写；NFKC 跟随开关）包含所在群名（trim 后）的文件；群名为空时不排除。 */
    val excludeNameContainsGroup: Boolean = false,
    /** 只抓带上传者名字的文件：上传者为空/纯空白时跳过。 */
    val requireUploader: Boolean = false,
    /** 文件名主体（去掉扩展名后）最短长度（按码点，0 = 不限）。 */
    val minBaseNameLen: Int = 0,
    /** 文件名主体（去掉扩展名后）最长长度（按码点，0 = 不限）。 */
    val maxBaseNameLen: Int = 0,
    // ---- v1.7.21 新增 ----
    /** 只抓文件名（含扩展名）包含所在群号数字的文件；群号 <= 0 时不命中。 */
    val nameContainsGroupCode: Boolean = false,
    /** 排除文件名（含扩展名）包含所在群号数字的文件；群号 <= 0 时不排除。 */
    val excludeNameContainsGroupCode: Boolean = false,
    // ---- v1.7.23 新增 ----
    /** 只抓文件名主体（去掉扩展名后，忽略首尾空白）全是数字的文件；空主体不算命中。 */
    val nameBaseAllDigits: Boolean = false,
    /** 排除文件名主体全是数字的文件；空主体不排除。 */
    val excludeNameBaseAllDigits: Boolean = false,
    // ---- v1.7.24 新增 ----
    /** 只抓文件名主体（去掉扩展名后，忽略首尾空白）全是中文汉字（CJK 统一表意文字）的文件；空主体或含标点/字母/数字不算。 */
    val nameBaseAllCjk: Boolean = false,
    /** 排除文件名主体全是中文汉字的文件；空主体不排除。 */
    val excludeNameBaseAllCjk: Boolean = false,
    /** 只抓文件名主体（去掉扩展名后，忽略首尾空白）全是英文字母（A-Z/a-z，含全角字母）的文件；空主体不算。 */
    val nameBaseAllLetter: Boolean = false,
    /** 排除文件名主体全是英文字母的文件；空主体不排除。 */
    val excludeNameBaseAllLetter: Boolean = false,
    // ---- v1.7.25 新增 ----
    /** 只抓文件名主体（去掉扩展名后，忽略首尾空白）只由英文字母和数字组成的文件（可混合；含其他字符不算）。 */
    val nameBaseAllAlnum: Boolean = false,
    /** 排除文件名主体只由英文字母和数字组成的文件；空主体不排除。 */
    val excludeNameBaseAllAlnum: Boolean = false,
    /** 只抓文件名主体（去掉扩展名后，忽略首尾空白）只由中文汉字和英文字母组成的文件（可混合；含数字/标点/空格不算）。 */
    val nameBaseAllCjkLetter: Boolean = false,
    /** 排除文件名主体只由中文汉字和英文字母组成的文件；空主体不排除。 */
    val excludeNameBaseAllCjkLetter: Boolean = false,
    // ---- v1.7.27 新增 ----
    /** 扩展名最短长度（按码点，无后缀算 0；0 = 不限）。 */
    val minExtLen: Int = 0,
    /** 扩展名最长长度（按码点；0 = 不限）。 */
    val maxExtLen: Int = 0,
    /** 只抓文件名（完整文件名去掉首尾空白后）含全角字符的文件（全角 ASCII U+FF01..U+FF5E、全角空格 U+3000 等；NFKC 开启时全角先归一）。 */
    val nameHasFullwidth: Boolean = false,
    /** 排除文件名含全角字符的文件（和 nameHasFullwidth 互斥，排除优先）。 */
    val excludeNameHasFullwidth: Boolean = false,
) {
    private val matchMode: NameMatchMode by lazy { NameMatchMode.fromKey(keywordMode) }
    private val afterDateStartSec: Long? by lazy { Formats.dateStartSec(afterDate) }
    private val beforeDateEndSec: Long? by lazy { Formats.dateEndSec(beforeDate) }
    // v1.4.9 修复：正则只编译一次（之前每个文件都重新 Regex(...) 编译一次，大群扫描白白耗 CPU）；
    // 语法不对编译成 null，matches 里按「不命中」处理，不抛异常。
    private val nameRegexCompiled: Regex? by lazy {
        if (nameRegex.isBlank()) null
        else runCatching { Regex(nameRegex, RegexOption.IGNORE_CASE) }.getOrNull()
    }
    // v1.4.9：排除正则同样只编译一次；语法不对当作没填（不误排除任何文件）
    private val excludeNameRegexCompiled: Regex? by lazy {
        if (excludeNameRegex.isBlank()) null
        else runCatching { Regex(excludeNameRegex, RegexOption.IGNORE_CASE) }.getOrNull()
    }
    private val uploadWeekdayMask: Int by lazy { parseWeekdayMask(uploadWeekdays) }
    // v1.5.0：路径正则 / 排除上传者正则（只编译一次；路径正则语法不对按不命中，排除正则语法不对按不排除）
    private val pathRegexCompiled: Regex? by lazy {
        if (pathRegex.isBlank()) null
        else runCatching { Regex(pathRegex, RegexOption.IGNORE_CASE) }.getOrNull()
    }
    private val excludeUploaderRegexCompiled: Regex? by lazy {
        if (excludeUploaderRegex.isBlank()) null
        else runCatching { Regex(excludeUploaderRegex, RegexOption.IGNORE_CASE) }.getOrNull()
    }
    private val uploadYearSet: Set<Int> by lazy { parseYearSet(uploadYears) }
    // v1.6.0：排除路径正则 / 上传者正则（只编译一次；语法不对分别按不排除 / 不命中处理）；上传月份集合
    private val excludePathRegexCompiled: Regex? by lazy {
        if (excludePathRegex.isBlank()) null
        else runCatching { Regex(excludePathRegex, RegexOption.IGNORE_CASE) }.getOrNull()
    }
    private val uploaderRegexCompiled: Regex? by lazy {
        if (uploaderRegex.isBlank()) null
        else runCatching { Regex(uploaderRegex, RegexOption.IGNORE_CASE) }.getOrNull()
    }
    private val uploadMonthSet: Set<Int> by lazy { parseMonthSet(uploadMonths) }
    // v1.7.0：排除上传年份 / 月份 / 星期（和包含项同一套解析口径）
    private val excludeYearSet: Set<Int> by lazy { parseYearSet(excludeYears) }
    private val excludeMonthSet: Set<Int> by lazy { parseMonthSet(excludeMonths) }
    private val excludeWeekdayMask: Int by lazy { parseWeekdayMask(excludeWeekdays) }
    // v1.7.1：排除上传日期区间（本地时区含起止当天）；格式不对按没填处理
    private val excludeAfterDateStartSec: Long? by lazy { Formats.dateStartSec(excludeAfterDate) }
    private val excludeBeforeDateEndSec: Long? by lazy { Formats.dateEndSec(excludeBeforeDate) }

    /** 归一化（v1.4.0）：nfkc 开启时先全角转半角，再转小写；关闭时只转小写（行为和以前一致）。 */
    private fun norm(s: String): String {
        val u = if (nfkc) Normalizer.normalize(s, Normalizer.Form.NFKC) else s
        return u.lowercase(Locale.ROOT)
    }

    /** 自定义后缀词条归一化：nfkc 开启时把全角后缀写法（如 ＰＤＦ）也转成半角小写。 */
    private fun extToken(t: String): String = if (nfkc) Normalizer.normalize(t, Normalizer.Form.NFKC).lowercase(Locale.ROOT) else t

    /** 拆分关键词词条：nfkc 开启时先整串 NFKC 归一化再拆（全角逗号/空格也能正常分词）。 */
    private fun tokensOf(raw: String): List<String> =
        splitTokens(if (nfkc) Normalizer.normalize(raw, Normalizer.Form.NFKC) else raw)

    /** v1.7.3：拆分关键词词条但保留原大小写（关键词大小写敏感时用）；nfkc 开启时同样先整串 NFKC 归一化。 */
    private fun tokensOfRaw(raw: String): List<String> =
        splitTokensRaw(if (nfkc) Normalizer.normalize(raw, Normalizer.Form.NFKC) else raw)

    /** 跳过目录关键词拆分后的词列表（小写）。 */
    fun pruneTokens(): List<String> = tokensOf(pruneKeywords)

    /**
     * 文件夹路径是否命中「跳过这些目录」（v1.2.0）：路径包含任意一个词就整棵子树不下探。
     * 根目录传 ""，永远不命中（不能把整个群都剪没了）。
     */
    fun isPrunedFolder(folderPath: String): Boolean {
        if (folderPath.isEmpty()) return false
        val tk = pruneTokens()
        if (tk.isEmpty()) return false
        val p = norm(folderPath)
        return tk.any { p.contains(it) }
    }

    /**
     * 单个关键词是否命中：wildcard 开启时支持 * / ? 通配符（v1.1.0）；
     * 否则按 keywordMode 走 包含 / 开头 / 结尾 / 完全相等（v1.3.4），对自定义名称和排除词都生效。
     */
    private fun tokenHit(name: String, token: String, baseOnly: Boolean = false, caseSensitive: Boolean = false): Boolean {
        // v1.7.3：大小写敏感时按原大小写匹配（通配符也区分大小写）；默认忽略大小写保持旧行为
        if (wildcard) return Wildcard.matches(name, token, ignoreCase = !caseSensitive)
        if (caseSensitive) {
            return when (matchMode) {
                NameMatchMode.CONTAINS -> name.contains(token)
                NameMatchMode.PREFIX -> name.startsWith(token)
                NameMatchMode.SUFFIX -> name.endsWith(token) ||
                    (!baseOnly && baseForSuffix(name).endsWith(token))
                NameMatchMode.EXACT -> name == token
            }
        }
        return when (matchMode) {
            NameMatchMode.CONTAINS -> name.contains(token)
            NameMatchMode.PREFIX -> name.startsWith(token)
            // 结尾：整个文件名以它结尾，或去掉扩展名后的文件名以它结尾（如「答案」能命中「数学答案.pdf」）；
            // v1.4.8 勾了「只匹配文件名主体」时传进来的已经是去掉扩展名的主体，直接 endsWith
            NameMatchMode.SUFFIX -> name.endsWith(token) ||
                (!baseOnly && baseForSuffix(name).endsWith(token))
            NameMatchMode.EXACT -> name == token
        }
    }

    /**
     * 上传时段判断（v1.4.8）：按北京时间（UTC+8）把上传时间换算成 0~23 小时；
     * uploadTimeSec <= 0 视为时间未知，直接放行。开始/结束都可以单独设置，start > end 表示跨夜。
     */
    private fun inUploadHourRange(uploadTimeSec: Long): Boolean {
        if (uploadTimeSec <= 0L) return true
        val start = uploadHourStart
        val end = uploadHourEnd
        val hasStart = start in 0..23
        val hasEnd = end in 0..23
        if (!hasStart && !hasEnd) return true
        val hour = beijingHour(uploadTimeSec)
        return when {
            hasStart && hasEnd ->
                if (start <= end) hour in start..end else (hour >= start || hour <= end)
            hasStart -> hour >= start
            else -> hour <= end
        }
    }

    /** v1.7.1：排除上传时段——和 [inUploadHourRange] 同一套北京时间/跨夜规则；时间未知不过滤。 */
    private fun isExcludedUploadHour(uploadTimeSec: Long): Boolean {
        if (uploadTimeSec <= 0L) return false
        val start = excludeHourStart
        val end = excludeHourEnd
        val hasStart = start in 0..23
        val hasEnd = end in 0..23
        if (!hasStart && !hasEnd) return false
        val hour = beijingHour(uploadTimeSec)
        return when {
            hasStart && hasEnd ->
                if (start <= end) hour in start..end else (hour >= start || hour <= end)
            hasStart -> hour >= start
            else -> hour <= end
        }
    }

    /** v1.7.1：排除上传日期区间——落在区间（含起止当天）内的不要；只填开始 = 该天及以后都排除；只填结束 = 该天及以前都排除。 */
    private fun isExcludedUploadDate(uploadTimeSec: Long): Boolean {
        if (uploadTimeSec <= 0L) return false
        val start = excludeAfterDateStartSec
        val end = excludeBeforeDateEndSec
        if (start == null && end == null) return false
        val geStart = start == null || uploadTimeSec >= start
        val leEnd = end == null || uploadTimeSec <= end
        return geStart && leEnd
    }

    /** 自定义名称关键词拆分后的词列表（小写，已去空白/去重）。 */
    fun keywordTokens(): List<String> = tokensOf(keyword)

    /** 排除词拆分后的词列表（小写，已去空白/去重）。 */
    fun excludeTokens(): List<String> = tokensOf(excludeKeyword)

    /**
     * 单个文件是否命中筛选。
     * [folderPath] 是该文件所在文件夹的路径（根目录传 ""），用于「路径关键词」过滤。
     */
    fun matches(entry: FileEntry, nowSec: Long, folderPath: String = ""): Boolean {
        // v1.4.9：保留原始大小写给正则匹配用（正则自带 IGNORE_CASE；这样 (?-i:...) 这类大小写开关才有效），
        // 其余筛选仍然用全小写的 lower
        val rawNorm = if (nfkc) Normalizer.normalize(entry.name, Normalizer.Form.NFKC) else entry.name
        val lower = rawNorm.lowercase(Locale.ROOT)
        val ext = FileClassifier.extensionOf(lower)
        val category = FileClassifier.categoryOf(lower)

        // 1) 排除后缀：后缀 / 去掉扩展名后的名字结尾 / 扩展名命中任意一个 → 直接排除
        // v1.7.3：strictExtMatch 开启时只按扩展名完全相等匹配（排除空白后缀仍由 excludeNoExt 单独控制）
        if (excludeExts.isNotEmpty()) {
            // v1.7.18：排除后缀至少命中 N 个才排除（按去重词条计数；0 = 老规则任意一个命中就排除）
            val exExtTokens = excludeExts.map { extToken(it) }.filter { it.isNotEmpty() }.distinct()
            val exExtHits = exExtTokens.count { t ->
                if (strictExtMatch) ext.isNotEmpty() && ext == t else matchesSuffix(lower, ext, t)
            }
            val hit = if (excludeExtMinHits > 0) exExtHits >= excludeExtMinHits else exExtHits > 0
            if (hit) return false
        }
        // 1a) v1.4.2：排除空白后缀（只要带扩展名的文件）
        if (excludeNoExt && ext.isEmpty()) return false

        // 1b) 跳过 0 字节空文件（v1.2.0）
        if (skipEmpty && entry.size <= 0L) return false
        // v1.7.5：只抓 0 字节空文件；排除隐藏文件（文件名以 . 开头）
        if (onlyEmpty && entry.size != 0L) return false
        if (skipHidden && entry.name.trim().startsWith(".")) return false
        // 1c) 只抓热门文件 / 跳过已失效文件（v1.4.0）；最多下载次数上限（v1.4.2）
        if (minDownloadTimes > 0 && entry.downloadTimes < minDownloadTimes) return false
        if (maxDownloadTimes > 0 && entry.downloadTimes > maxDownloadTimes) return false
        if (skipDead && entry.deadTime > 0) return false
        // v1.4.4：只抓带 MD5 的文件 / 文件名内容（含数字 / 含中文）/ 排除根目录 / 跳过上传时间未知
        if (requireMd5 && entry.md5.isBlank()) return false
        // v1.4.7：文件名内容筛选统一用 norm 后的 lower（NFKC 开启时全角点/全角数字/上标数字都归一），
        // 数字按去掉扩展名后的名字主体判断——mp3 / mp4 / 7z 扩展名里的数字不算文件名的数字
        if (nameHasDigit && baseNameWithoutExt(lower).none { it.isDigit() }) return false
        // v1.7.5：只抓文件名主体以数字开头的（忽略主体开头空白；空主体不算）
        if (nameStartsWithDigit) {
            val head = baseNameWithoutExt(lower).trimStart()
            if (head.isEmpty() || !head[0].isDigit()) return false
        }
        // v1.7.7：只抓文件名主体以数字结尾的（忽略主体尾部空白；空主体不算）
        if (nameEndsWithDigit) {
            val tail = baseNameWithoutExt(lower).trimEnd().lastOrNull()
            if (tail == null || !tail.isDigit()) return false
        }
        // v1.7.7：文件名含空白字符 / 排除含空白字符（按完整文件名去掉首尾空白后判断；全角空格也算空白）
        val nameTrim = rawNorm.trim()
        if (nameHasSpace && nameTrim.none { it.isWhitespace() }) return false
        if (excludeNameSpace && nameTrim.any { it.isWhitespace() }) return false
        // v1.7.27：文件名含全角字符 / 排除含全角字符（完整文件名 trim 后判断；NFKC 开启时全角已先归一成半角）
        if (nameHasFullwidth && !containsFullwidth(nameTrim)) return false
        if (excludeNameHasFullwidth && containsFullwidth(nameTrim)) return false
        // v1.7.8：文件名主体结尾/开头字符筛选（去掉扩展名后，忽略首尾空白）
        if (nameEndsWithLetter) {
            val tail = baseNameWithoutExt(lower).trimEnd().lastOrNull()
            if (tail == null || !isLatinLetter(tail)) return false
        }
        if (excludeNameEndsWithLetter) {
            val tail = baseNameWithoutExt(lower).trimEnd().lastOrNull()
            if (tail != null && isLatinLetter(tail)) return false
        }
        if (excludeNameStartsWithDigit) {
            val head = baseNameWithoutExt(lower).trimStart()
            if (head.isNotEmpty() && head[0].isDigit()) return false
        }
        if (nameEndsWithCjk) {
            val body = baseNameWithoutExt(lower).trimEnd()
            if (body.isEmpty()) return false
            val cp = body.codePointBefore(body.length)
            if (!containsCjk(String(Character.toChars(cp)))) return false
        }
        // v1.7.10：反过来补齐 4 个：只抓/排除主体以字母开头、排除主体以中文结尾、排除主体以数字结尾
        if (nameStartsWithLetter) {
            val head = baseNameWithoutExt(lower).trimStart()
            if (head.isEmpty() || !isLatinLetter(head[0])) return false
        }
        if (excludeNameStartsWithLetter) {
            val head = baseNameWithoutExt(lower).trimStart()
            if (head.isNotEmpty() && isLatinLetter(head[0])) return false
        }
        // v1.7.14：只抓 / 排除「文件名主体以中文开头」（忽略开头空白，按码点识别，含扩展 B 生僻字）
        if (nameStartsWithCjk) {
            val head = baseNameWithoutExt(lower).trimStart()
            if (head.isEmpty()) return false
            val cp = head.codePointAt(0)
            if (!containsCjk(String(Character.toChars(cp)))) return false
        }
        if (excludeNameStartsWithCjk) {
            val head = baseNameWithoutExt(lower).trimStart()
            if (head.isNotEmpty()) {
                val cp = head.codePointAt(0)
                if (containsCjk(String(Character.toChars(cp)))) return false
            }
        }
        if (excludeNameEndsWithCjk) {
            val body = baseNameWithoutExt(lower).trimEnd()
            if (body.isNotEmpty()) {
                val cp = body.codePointBefore(body.length)
                if (containsCjk(String(Character.toChars(cp)))) return false
            }
        }
        if (excludeNameEndsWithDigit) {
            val tail = baseNameWithoutExt(lower).trimEnd().lastOrNull()
            if (tail != null && tail.isDigit()) return false
        }
        if (nameHasCjk && !containsCjk(lower)) return false
        // v1.4.6：文件名内容筛选扩展（只抓含英文字母 / 排除含中文 / 排除含数字）
        if (nameHasLetter && !containsLatinLetter(baseNameWithoutExt(lower))) return false
        // v1.7.0：排除文件名含英文字母（和 nameHasLetter 互斥；按去掉扩展名后的名字主体判断）
        if (excludeNameLetter && containsLatinLetter(baseNameWithoutExt(lower))) return false
        if (excludeNameCjk && containsCjk(lower)) return false
        if (excludeNameDigit && baseNameWithoutExt(lower).any { it.isDigit() }) return false
        if (skipRootFiles && folderPath.isBlank()) return false
        // v1.7.14：只抓群根目录文件（所在文件夹为空；和 skipRootFiles 同时开时全部不命中）
        if (onlyRootFiles && folderPath.isNotBlank()) return false
        if (skipUnknownTime && entry.uploadTimeSec <= 0L) return false
        // v1.6.0：只抓上传时间未知的文件（没有上传时间的才算命中；和 skipUnknownTime 互斥）
        if (onlyUnknownTime && entry.uploadTimeSec > 0L) return false
        // v1.4.8：文件名正则（对完整文件名，忽略大小写；非法正则按不命中，界面会先拦下）
        // v1.4.9：编译结果缓存到 nameRegexCompiled（只编译一次）；纯空白正则按没填处理；对保留大小写的文件名匹配
        if (nameRegex.isNotBlank()) {
            val re = nameRegexCompiled ?: return false
            if (!re.containsMatchIn(rawNorm)) return false
        }
        // v1.4.9：排除文件名正则（忽略大小写，对保留全半角/大小写的文件名匹配；命中就排除；语法不对视为未填）
        if (excludeNameRegex.isNotBlank()) {
            val re = excludeNameRegexCompiled
            if (re != null && re.containsMatchIn(rawNorm)) return false
        }
        // v1.5.0：路径正则（对所在文件夹完整路径匹配；根目录 "" 也算一条路径；语法不对按不命中，界面先拦下）
        if (pathRegex.isNotBlank()) {
            val re = pathRegexCompiled ?: return false
            val rawPath = if (nfkc) Normalizer.normalize(folderPath, Normalizer.Form.NFKC) else folderPath
            if (!re.containsMatchIn(rawPath)) return false
        }
        // v1.6.0：排除路径正则（对所在文件夹完整路径忽略大小写匹配；命中即排除；语法不对视为未填）
        if (excludePathRegex.isNotBlank()) {
            val re = excludePathRegexCompiled
            if (re != null) {
                val rawPath = if (nfkc) Normalizer.normalize(folderPath, Normalizer.Form.NFKC) else folderPath
                if (re.containsMatchIn(rawPath)) return false
            }
        }
        // v1.4.8：所在文件夹深度范围（根目录 0，/资料 1，/资料/子目录 2；0 = 不限）
        if (minFolderDepth > 0 || maxFolderDepth > 0) {
            val depth = folderDepth(folderPath)
            if (minFolderDepth > 0 && depth < minFolderDepth) return false
            if (maxFolderDepth > 0 && depth > maxFolderDepth) return false
        }
        // v1.7.12：排除所在文件夹深度范围（根目录 0，/资料 1，/资料/子目录 2；0 = 不限；落在区间内即排除）
        if (excludeMinFolderDepth > 0 || excludeMaxFolderDepth > 0) {
            val depth = folderDepth(folderPath)
            val geMin = excludeMinFolderDepth <= 0 || depth >= excludeMinFolderDepth
            val leMax = excludeMaxFolderDepth <= 0 || depth <= excludeMaxFolderDepth
            if (geMin && leMax) return false
        }
        // 1d) v1.4.2：文件名长度范围（按完整文件名的字符数，去首尾空白）
        // v1.4.3 修复：按码点数（emoji 等代理对算 1 个字），之前用 String.length 会把 emoji 算成 2 个字
        if (minNameLen > 0 || maxNameLen > 0) {
            val trimmed = entry.name.trim()
            val len = trimmed.codePointCount(0, trimmed.length)
            if (minNameLen > 0 && len < minNameLen) return false
            if (maxNameLen > 0 && len > maxNameLen) return false
        }
        // v1.7.1：排除文件名长度范围（按 trim 后码点数，和上面同口径；双侧含边界；落在范围内即排除）
        if (excludeMinNameLen > 0 || excludeMaxNameLen > 0) {
            val trimmed = entry.name.trim()
            val len = trimmed.codePointCount(0, trimmed.length)
            val geMin = excludeMinNameLen <= 0 || len >= excludeMinNameLen
            val leMax = excludeMaxNameLen <= 0 || len <= excludeMaxNameLen
            if (geMin && leMax) return false
        }
        // v1.7.19：文件名主体（去掉扩展名后）长度范围（按码点，首尾空白先去掉；0 = 不限）
        if (minBaseNameLen > 0 || maxBaseNameLen > 0) {
            val base = baseNameWithoutExt(lower).trim()
            val len = base.codePointCount(0, base.length)
            if (minBaseNameLen > 0 && len < minBaseNameLen) return false
            if (maxBaseNameLen > 0 && len > maxBaseNameLen) return false
        }
        // v1.7.27：扩展名长度范围（按码点，无后缀长度 0；复用上面的 ext，和自定义后缀/预览 ext: 同口径）
        if (minExtLen > 0 || maxExtLen > 0) {
            val extLen = ext.codePointCount(0, ext.length)
            if (minExtLen > 0 && extLen < minExtLen) return false
            if (maxExtLen > 0 && extLen > maxExtLen) return false
        }
        // v1.7.23：文件名主体纯数字（去掉扩展名并 trim 后全部是数字；空主体不算）
        // v1.7.24：扩展为文件名主体构成筛选（纯数字 / 纯中文汉字 / 纯英文字母）；同一套主体口径
        if (nameBaseAllDigits || excludeNameBaseAllDigits ||
            nameBaseAllCjk || excludeNameBaseAllCjk ||
            nameBaseAllLetter || excludeNameBaseAllLetter ||
            nameBaseAllAlnum || excludeNameBaseAllAlnum ||
            nameBaseAllCjkLetter || excludeNameBaseAllCjkLetter
        ) {
            // v1.7.23 修复：结尾是孤零零的点（如「123.」）按 FileClassifier 口径算无后缀，整个名字都是主体，
            // 不能把末尾的点当扩展名分隔符去掉、误判成「123」纯数字
            val trimmedName = lower.trim()
            val base = if (FileClassifier.extensionOf(trimmedName).isEmpty()) trimmedName
            else baseNameWithoutExt(trimmedName).trim()
            if (nameBaseAllDigits || excludeNameBaseAllDigits) {
                val allDigits = base.isNotEmpty() && base.all { it.isDigit() }
                if (nameBaseAllDigits && !allDigits) return false
                if (excludeNameBaseAllDigits && allDigits) return false
            }
            if (nameBaseAllCjk || excludeNameBaseAllCjk) {
                val allCjk = isAllCjk(base)
                if (nameBaseAllCjk && !allCjk) return false
                if (excludeNameBaseAllCjk && allCjk) return false
            }
            if (nameBaseAllLetter || excludeNameBaseAllLetter) {
                val allLetter = isAllLatinLetters(base)
                if (nameBaseAllLetter && !allLetter) return false
                if (excludeNameBaseAllLetter && allLetter) return false
            }
            if (nameBaseAllAlnum || excludeNameBaseAllAlnum) {
                val allAlnum = isAllAlnum(base)
                if (nameBaseAllAlnum && !allAlnum) return false
                if (excludeNameBaseAllAlnum && allAlnum) return false
            }
            if (nameBaseAllCjkLetter || excludeNameBaseAllCjkLetter) {
                val allCjkLetter = isAllCjkOrLatin(base)
                if (nameBaseAllCjkLetter && !allCjkLetter) return false
                if (excludeNameBaseAllCjkLetter && allCjkLetter) return false
            }
        }

        // 2) 类型：大类勾选 ∪ 自定义后缀 ∪ 空白后缀；三者都没填 = 不限类型（只靠名称/大小/时间过滤）
        val noTypeFilter = types.isEmpty() && customExts.isEmpty() && !noExt
        // v1.7.3：strictExtMatch 开启时自定义后缀也只按扩展名完全相等匹配（空白后缀按上面的 noExt 单独算）
        // v1.7.12：extAll 开启时每个自定义后缀词都要各自命中（空后缀列表不限制，仍走任意一个命中规则）
        // v1.7.18：自定义后缀至少命中 N 个（按去重词条计数；>0 时优先于 extAll；空后缀列表不限制）
        val extTokens = customExts.map { extToken(it) }.filter { it.isNotEmpty() }.distinct()
        val extHitCount = extTokens.count { t ->
            if (strictExtMatch) ext.isNotEmpty() && ext == t else matchesSuffix(lower, ext, t)
        }
        val extAllHit = customExts.isNotEmpty() && customExts.all { token ->
            val t = extToken(token)
            if (strictExtMatch) ext.isNotEmpty() && ext == t else matchesSuffix(lower, ext, t)
        }
        val suffixHit = (noExt && ext.isEmpty()) ||
            (if (extTokens.isEmpty()) false
            else if (extMinHits > 0) extHitCount >= extMinHits
            else if (extAll) extAllHit else extHitCount > 0)
        val typeOk = noTypeFilter || category in types || suffixHit
        if (!typeOk) return false

        // 3) 自定义名称：多个关键词，默认命中任意一个即可；keywordAll 开启时要求全部命中（v1.1.0）
        //    wildcard 开启时带 * / ? 的词按通配符匹配（v1.1.0）
        //    v1.4.8：keywordBaseNameOnly 勾上后，关键词和排除词都只匹配去掉扩展名后的名字主体
        //    v1.7.3：keywordCaseSensitive 开启时自定义名称和排除词都按原大小写匹配
        val kwCase = keywordCaseSensitive
        val kwName = if (kwCase) rawNorm else lower
        val kwTarget = if (keywordBaseNameOnly) baseNameWithoutExt(kwName) else kwName
        val kw = if (kwCase) tokensOfRaw(keyword) else keywordTokens()
        if (kw.isNotEmpty()) {
            // v1.7.12：keywordMinHits > 0 时要求至少命中 N 个去重词条（优先于 keywordAll；N 大于词条数则一个都抓不到）
            val ok = if (keywordMinHits > 0) {
                kw.count { tokenHit(kwTarget, it, keywordBaseNameOnly, kwCase) } >= keywordMinHits
            } else if (keywordAll) {
                kw.all { tokenHit(kwTarget, it, keywordBaseNameOnly, kwCase) }
            } else {
                kw.any { tokenHit(kwTarget, it, keywordBaseNameOnly, kwCase) }
            }
            if (!ok) return false
        }

        // 4) 排除词：默认命中任意一个就排除（wildcard 开启时同样支持 * / ?）
        //    v1.7.3：excludeKeywordAll 开启时要求全部排除词都命中才排除；大小写规则同自定义名称
        val ex = if (kwCase) tokensOfRaw(excludeKeyword) else excludeTokens()
        if (ex.isNotEmpty()) {
            // v1.7.12：excludeKeywordMinHits > 0 时命中至少 N 个去重排除词才排除（优先于 excludeKeywordAll）
            val exHit = if (excludeKeywordMinHits > 0) {
                ex.count { tokenHit(kwTarget, it, keywordBaseNameOnly, kwCase) } >= excludeKeywordMinHits
            } else if (excludeKeywordAll) {
                ex.all { tokenHit(kwTarget, it, keywordBaseNameOnly, kwCase) }
            } else {
                ex.any { tokenHit(kwTarget, it, keywordBaseNameOnly, kwCase) }
            }
            if (exHit) return false
        }

        // 5) 路径关键词：所在文件夹路径包含任意一个词（根目录 "" 不算命中）
        val pk = tokensOf(pathKeyword)
        if (pk.isNotEmpty()) {
            val p = norm(folderPath)
            if (p.isEmpty()) return false
            val hit = if (pathUploaderAll) pk.all { p.contains(it) } else pk.any { p.contains(it) }
            if (!hit) return false
        }

        // 5b) 排除路径：所在文件夹路径包含任意一个词 → 排除（根目录 "" 不会命中）
        val exp = tokensOf(excludePathKeyword)
        if (exp.isNotEmpty()) {
            val p = norm(folderPath)
            if (exp.any { p.contains(it) }) return false
        }

        // 6) 上传者关键词：上传人名字包含任意一个词
        // v1.7.19：只抓带上传者名字的文件（上传者为空/纯空白跳过）
        if (requireUploader && entry.uploader.isBlank()) return false
        val uk = tokensOf(uploaderKeyword)
        if (uk.isNotEmpty()) {
            val u = norm(entry.uploader)
            val hit = if (pathUploaderAll) uk.all { u.contains(it) } else uk.any { u.contains(it) }
            if (!hit) return false
        }

        // 6b) 排除上传者：上传人名字包含任意一个词 → 排除
        val exu = tokensOf(excludeUploaderKeyword)
        if (exu.isNotEmpty()) {
            val u = norm(entry.uploader)
            if (exu.any { u.contains(it) }) return false
        }
        // 6c) v1.6.0：上传者正则（对上传者名字忽略大小写匹配；不命中就排除；语法不对按不命中）
        if (uploaderRegex.isNotBlank()) {
            val re = uploaderRegexCompiled ?: return false
            val rawUploader = if (nfkc) Normalizer.normalize(entry.uploader, Normalizer.Form.NFKC) else entry.uploader
            if (!re.containsMatchIn(rawUploader)) return false
        }
        // 6d) v1.5.0：排除上传者正则（对上传者名字忽略大小写匹配；命中即排除；语法不对按不排除）
        if (excludeUploaderRegex.isNotBlank()) {
            val re = excludeUploaderRegexCompiled
            if (re != null) {
                val rawUploader = if (nfkc) Normalizer.normalize(entry.uploader, Normalizer.Form.NFKC) else entry.uploader
                if (re.containsMatchIn(rawUploader)) return false
            }
        }
        // 6e) v1.7.18：文件名包含上传者名字（只抓 / 排除）。上传者名先 trim；空上传者不参与匹配：
        // 只抓模式下空上传者不命中；排除模式下空上传者不排除。两侧都勾时必然无命中（界面互斥）。
        if (nameContainsUploader || excludeNameContainsUploader) {
            val up = norm(entry.uploader.trim())
            val hitName = up.isNotEmpty() && lower.contains(up)
            if (nameContainsUploader && !hitName) return false
            if (excludeNameContainsUploader && hitName) return false
        }
        // 6f) v1.7.19：文件名包含群名（只抓 / 排除）。群名先 trim；空群名不参与匹配：
        // 只抓模式下空群名不命中；排除模式下空群名不排除。两侧都勾时必然无命中（界面互斥）。
        if (nameContainsGroup || excludeNameContainsGroup) {
            val gn = norm(groupName.trim())
            val hitGroup = gn.isNotEmpty() && lower.contains(gn)
            if (nameContainsGroup && !hitGroup) return false
            if (excludeNameContainsGroup && hitGroup) return false
        }
        // 6g) v1.7.21：文件名包含群号（只抓 / 排除）。群号 <= 0 不参与匹配：
        // 只抓模式下不命中；排除模式下不排除。多群扫描按各自群号判断（GroupBatch 已逐群 copy groupCode）。
        if (nameContainsGroupCode || excludeNameContainsGroupCode) {
            val gc = if (groupCode > 0L) groupCode.toString() else ""
            val hitCode = gc.isNotEmpty() && lower.contains(gc)
            if (nameContainsGroupCode && !hitCode) return false
            if (excludeNameContainsGroupCode && hitCode) return false
        }

        if (minSizeBytes > 0 && entry.size < minSizeBytes) return false
        if (maxSizeBytes > 0 && entry.size > maxSizeBytes) return false
        // v1.7.7：排除大小区间（按字节含边界；只填一边时只卡一边；两边都 0 = 不排除）
        if (excludeMinSizeBytes > 0 || excludeMaxSizeBytes > 0) {
            val geMin = excludeMinSizeBytes <= 0 || entry.size >= excludeMinSizeBytes
            val leMax = excludeMaxSizeBytes <= 0 || entry.size <= excludeMaxSizeBytes
            if (geMin && leMax) return false
        }
        if (afterDays > 0 && entry.uploadTimeSec > 0) {
            val cutoff = nowSec - afterDays.toLong() * 86400L
            if (entry.uploadTimeSec < cutoff) return false
        }
        // 5e) 最近 N 小时（v1.4.2）：比天数更细，只看最近 N 小时上传的；上传时间缺失不过滤
        if (recentHours > 0 && entry.uploadTimeSec > 0) {
            val cutoff = nowSec - recentHours.toLong() * 3600L
            if (entry.uploadTimeSec < cutoff) return false
        }
        // 5c) 旧文件筛选（v1.1.0）：只抓 N 天以前上传的（上传时间缺失时不过滤）
        if (olderThanDays > 0 && entry.uploadTimeSec > 0) {
            val cutoff = nowSec - olderThanDays.toLong() * 86400L
            if (entry.uploadTimeSec >= cutoff) return false
        }
        // 5d) 上传日期区间（v1.3.4）：含起止当天；日期格式不对或留空 = 不限制；上传时间缺失时不过滤
        if (entry.uploadTimeSec > 0) {
            val a = afterDateStartSec
            if (a != null && entry.uploadTimeSec < a) return false
            val b = beforeDateEndSec
            if (b != null && entry.uploadTimeSec > b) return false
        }
        // 5f) 上传时段（v1.4.8）：按北京时间小时判断；支持单独开始/结束与跨夜
        if (!inUploadHourRange(entry.uploadTimeSec)) return false
        // v1.7.1：排除上传时段（北京时间 0~23，支持跨夜；上传时间未知不过滤）
        if (isExcludedUploadHour(entry.uploadTimeSec)) return false
        // v1.7.1：排除上传日期区间（本地时区含起止当天；上传时间未知不过滤）
        if (isExcludedUploadDate(entry.uploadTimeSec)) return false
        // 5g) 上传星期（v1.4.9）：按北京时间星期几过滤（周一=1 … 周日=7）；上传时间未知不过滤
        val wdMask = uploadWeekdayMask
        if (wdMask != 0 && entry.uploadTimeSec > 0L) {
            val wd = beijingWeekday(entry.uploadTimeSec)
            if ((wdMask and (1 shl (wd - 1))) == 0) return false
        }
        // v1.7.0：排除上传星期（命中排除掩码就排除；上传时间未知不过滤）
        val exWdMask = excludeWeekdayMask
        if (exWdMask != 0 && entry.uploadTimeSec > 0L) {
            val wd = beijingWeekday(entry.uploadTimeSec)
            if ((exWdMask and (1 shl (wd - 1))) != 0) return false
        }
        // 5h) v1.5.0 上传年份：按北京时间年份过滤（支持多选/区间）；上传时间未知不过滤
        val years = uploadYearSet
        if (years.isNotEmpty() && entry.uploadTimeSec > 0L) {
            if (beijingYear(entry.uploadTimeSec) !in years) return false
        }
        // v1.7.0：排除上传年份（命中排除年份就排除；上传时间未知不过滤）
        val exYears = excludeYearSet
        if (exYears.isNotEmpty() && entry.uploadTimeSec > 0L) {
            if (beijingYear(entry.uploadTimeSec) in exYears) return false
        }
        // 5i) v1.6.0 上传月份：按北京时间月份过滤（1~12，支持多选/区间）；上传时间未知不过滤
        val months = uploadMonthSet
        if (months.isNotEmpty() && entry.uploadTimeSec > 0L) {
            if (beijingMonth(entry.uploadTimeSec) !in months) return false
        }
        // v1.7.0：排除上传月份（命中排除月份就排除；上传时间未知不过滤）
        val exMonths = excludeMonthSet
        if (exMonths.isNotEmpty() && entry.uploadTimeSec > 0L) {
            if (beijingMonth(entry.uploadTimeSec) in exMonths) return false
        }
        return true
    }

    companion object {
        /** 「空白后缀」在自定义后缀框里可用的写法（大小写不敏感，全角括号也认）。 */
        private val NO_EXT_TOKENS = setOf("无后缀", "(空)", "（空）", "空后缀", "无扩展名", "(无后缀)", "（无后缀）")

        /** 自定义后缀输入里是否写了「无后缀」之类的词（等价于勾上「空白后缀」）。 */
        fun wantsNoExt(raw: String?): Boolean = splitTokens(raw).any { it in NO_EXT_TOKENS }

        /** 「后缀」匹配：文件名结尾 / 去掉扩展名后的名字结尾 / 扩展名完全相等，任意一个命中即可。 */
        fun matchesSuffix(lowerName: String, extLower: String, token: String): Boolean {
            if (token.isEmpty()) return false
            if (extLower.isNotEmpty() && extLower == token) return true
            if (lowerName.endsWith(token)) return true
            return baseForSuffix(lowerName).endsWith(token)
        }

        /**
         * 是否包含中文（CJK 统一表意文字：基本区 4E00-9FFF、扩展 A~I、兼容表意 F900-FAFF 及补充区 2F800-2FA1F；
         * v1.4.5 起按 Unicode 码点遍历，扩展 B 及以后（如「𠮷」U+20BB7）也能识别，不再漏判生僻字；
         * v1.7.26 补齐 Unicode 15 扩展 H（31350-323AF）、扩展 I（2EBF0-2EE5F）和兼容表意补充区（2F800-2FA1F））。
         */
        fun containsCjk(s: String): Boolean {
            var i = 0
            while (i < s.length) {
                val cp = Character.codePointAt(s, i)
                if (isCjkCodePoint(cp)) return true
                i += Character.charCount(cp)
            }
            return false
        }

        /**
         * v1.7.27：单个 Unicode 码点是否全角字符：全角 ASCII（U+FF01..U+FF5E，含全角字母/数字/标点）、
         * 全角空格 U+3000、全角符号区 U+FFE0..U+FFE6；中文汉字不算全角。
         */
        fun isFullwidthCodePoint(cp: Int): Boolean =
            cp == 0x3000 || cp in 0xFF01..0xFF5E || cp in 0xFFE0..0xFFE6

        /** v1.7.27：单个 Unicode 码点是否标点符号（连接/破折/起止/引号/其他标点，中英文标点、括号、下划线、连字符等；+ = 等数学符号不算）。 */
        fun isPunctuationCodePoint(cp: Int): Boolean = when (Character.getType(cp)) {
            Character.CONNECTOR_PUNCTUATION.toInt(),
            Character.DASH_PUNCTUATION.toInt(),
            Character.START_PUNCTUATION.toInt(),
            Character.END_PUNCTUATION.toInt(),
            Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
            Character.FINAL_QUOTE_PUNCTUATION.toInt(),
            Character.OTHER_PUNCTUATION.toInt(),
            -> true
            else -> false
        }

        /** v1.7.27：字符串里是否包含任意全角字符（和 isFullwidthCodePoint 同口径，按码点遍历）。 */
        fun containsFullwidth(s: String): Boolean {
            var i = 0
            while (i < s.length) {
                val cp = Character.codePointAt(s, i)
                if (isFullwidthCodePoint(cp)) return true
                i += Character.charCount(cp)
            }
            return false
        }

        /**
         * v1.7.24：单个 Unicode 码点是否中文汉字（CJK 统一表意文字，含扩展 A~I、兼容表意及其补充区；和 containsCjk 同口径）。
         * v1.7.26：补齐扩展 H（31350-323AF）、扩展 I（2EBF0-2EE5F）、兼容表意补充区（2F800-2FA1F）。
         */
        fun isCjkCodePoint(cp: Int): Boolean =
            cp in 0x4E00..0x9FFF || cp in 0x3400..0x4DBF || cp in 0xF900..0xFAFF ||
                cp in 0x2F800..0x2FA1F ||
                cp in 0x20000..0x2A6DF || cp in 0x2A700..0x2B73F || cp in 0x2B740..0x2B81F ||
                cp in 0x2B820..0x2CEAF || cp in 0x2CEB0..0x2EBEF || cp in 0x2EBF0..0x2EE5F ||
                cp in 0x30000..0x3134F || cp in 0x31350..0x323AF

        /** v1.7.24：字符串非空且每个码点都是中文汉字（不含标点、空格、字母、数字）。 */
        fun isAllCjk(s: String): Boolean {
            if (s.isEmpty()) return false
            var i = 0
            while (i < s.length) {
                val cp = Character.codePointAt(s, i)
                if (!isCjkCodePoint(cp)) return false
                i += Character.charCount(cp)
            }
            return true
        }

        /** v1.7.24：字符串非空且每个码点都是英文字母（A-Z/a-z 或全角 Ａ-Ｚ/ａ-ｚ；不含空格、数字、中文、标点）。 */
        fun isAllLatinLetters(s: String): Boolean {
            if (s.isEmpty()) return false
            var i = 0
            while (i < s.length) {
                val cp = Character.codePointAt(s, i)
                if (!isLatinLetterCodePoint(cp)) return false
                i += Character.charCount(cp)
            }
            return true
        }

        /** v1.7.25：单个码点是否英文字母（A-Z/a-z 或全角字母）。 */
        fun isLatinLetterCodePoint(cp: Int): Boolean =
            cp in 0x41..0x5A || cp in 0x61..0x7A || cp in 0xFF21..0xFF3A || cp in 0xFF41..0xFF5A

        /** v1.7.25：字符串非空且每个码点都是英文字母或数字（可混合；含空格/标点/中文不算）。 */
        fun isAllAlnum(s: String): Boolean {
            if (s.isEmpty()) return false
            var i = 0
            while (i < s.length) {
                val cp = Character.codePointAt(s, i)
                if (!(isLatinLetterCodePoint(cp) || Character.isDigit(cp))) return false
                i += Character.charCount(cp)
            }
            return true
        }

        /** v1.7.25：字符串非空且每个码点都是中文汉字或英文字母（可混合；含数字/标点/空格不算）。 */
        fun isAllCjkOrLatin(s: String): Boolean {
            if (s.isEmpty()) return false
            var i = 0
            while (i < s.length) {
                val cp = Character.codePointAt(s, i)
                if (!(isCjkCodePoint(cp) || isLatinLetterCodePoint(cp))) return false
                i += Character.charCount(cp)
            }
            return true
        }

        /**
         * 所在文件夹深度（v1.4.8）：根目录 "" = 0，"/资料" = 1，"/资料/子目录" = 2；
         * 忽略连续斜杠与首尾斜杠，'/' 和 '\' 都当分隔符。
         */
        fun folderDepth(folderPath: String): Int {
            val t = folderPath.trim()
            if (t.isEmpty()) return 0
            return t.split('/', '\\').count { it.isNotBlank() }
        }

        private const val BEIJING_SHIFT_SEC = 8L * 3600L

        /**
         * v1.7.36 修复：极端大的上传时间戳（接近 Long.MAX_VALUE）会让 (sec + 8h) 或再 ×1000 溢出 Long，
         * 之前的年份 / 月份 / 日 / 季度会静默算成 1970 附近的错误日期；超出毫秒可表示范围的直接当无效（null）。
         */
        private fun beijingDateOrNull(uploadTimeSec: Long): Date? {
            if (uploadTimeSec <= 0L) return null
            if (uploadTimeSec > Long.MAX_VALUE / 1000L - BEIJING_SHIFT_SEC) return null
            return Date((uploadTimeSec + BEIJING_SHIFT_SEC) * 1000L)
        }

        /**
         * 上传时间（秒）→ 北京时间星期几（v1.4.9）：周一=1，周二=2 … 周日=7。
         * 中国不实行夏令时，固定 UTC+8；<=0 时没有意义（调用方先判 <=0 放行）。
         * v1.7.36：改用 floorDiv/floorMod 分段算，避免 uploadTimeSec 接近 Long.MAX_VALUE 时 +8h 溢出。
         */
        fun beijingWeekday(uploadTimeSec: Long): Int {
            val baseDay = Math.floorDiv(uploadTimeSec, 86400L)
            val rem = Math.floorMod(uploadTimeSec, 86400L)
            val day = baseDay + if (rem >= 86400L - BEIJING_SHIFT_SEC) 1L else 0L
            val r = Math.floorMod(day + 3L, 7L) // 1970-01-01（day=0）是周四，故 +3 后 0 对应周一
            return r.toInt() + 1
        }

        /**
         * 上传时间（秒）→ 北京时间小时 0~23（v1.7.1）：固定 UTC+8；<=0 时间未知返回 0。
         * 供上传时段过滤与按小时统计共用，保证两处口径一致。
         * v1.7.36：用 floorMod 分段取日内秒，避免 +8h 溢出。
         */
        fun beijingHour(uploadTimeSec: Long): Int {
            if (uploadTimeSec <= 0L) return 0
            val daySec = (Math.floorMod(uploadTimeSec, 86400L) + BEIJING_SHIFT_SEC) % 86400L
            return (daySec / 3600L).toInt()
        }

        /** v1.7.23：上传时间（秒）→ 北京时间日（1~31）；<=0 或失败返回 0。供预览搜索 day: 用。 */
        fun beijingDay(uploadTimeSec: Long): Int {
            val d = beijingDateOrNull(uploadTimeSec) ?: return 0
            return runCatching {
                val fmt = SimpleDateFormat("dd", Locale.US)
                fmt.timeZone = TimeZone.getTimeZone("UTC")
                fmt.format(d).toInt()
            }.getOrDefault(0)
        }

        /** v1.7.23：上传时间（秒）→ 北京时间季度（1~4）；<=0 或失败返回 0。供预览搜索 quarter: 用。 */
        fun beijingQuarter(uploadTimeSec: Long): Int {
            val m = beijingMonth(uploadTimeSec)
            return if (m in 1..12) (m - 1) / 3 + 1 else 0
        }

        /**
         * 解析上传星期输入（v1.4.9）→ 7 位掩码（bit0=周一 … bit6=周日）；空/无有效内容返回 0（= 不限）。
         * 支持：1~7（周一=1 … 周日=7）、中文（周一/星期一/一/日/天 等）、逗号/顿号/空格分隔、区间 1-5 或 周一~周五。
         * 全角数字/符号先做 NFKC 归一；非法片段忽略；不抛异常。
         */
        fun parseWeekdayMask(raw: String?): Int {
            if (raw.isNullOrBlank()) return 0
            val norm = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase(Locale.ROOT).trim()
                // v1.7.1 修复：和 parseYearSet / parseMonthSet 一样先去掉区间符号两侧空白，
                // 否则「1 - 5」「周一 至 周五」会被空格拆成单个词，只剩周一和周五
                .replace(Regex("\\s*([-~—–至到])\\s*")) { it.groupValues[1] }
            var mask = 0
            for (tok in norm.split(' ', '\t', '\n', '\r', ',', '，', '、', ';', '；', '\u3000')) {
                val t = tok.trim()
                if (t.isEmpty()) continue
                // v1.7.21：支持「工作日」（周一~周五）和「周末 / 双休日」（周六、周日）别名
                if (t == "工作日" || t == "上班日") {
                    for (d in 1..5) mask = mask or (1 shl (d - 1))
                    continue
                }
                if (t == "周末" || t == "双休日" || t == "双休") {
                    for (d in 6..7) mask = mask or (1 shl (d - 1))
                    continue
                }
                val parts = t.split(Regex("[-~—–至到]"))
                if (parts.size == 2) {
                    val a = weekdayOfToken(parts[0])
                    val b = weekdayOfToken(parts[1])
                    if (a != null && b != null && a <= b) {
                        for (d in a..b) mask = mask or (1 shl (d - 1))
                    }
                } else if (parts.size == 1) {
                    val d = weekdayOfToken(parts[0])
                    if (d != null) mask = mask or (1 shl (d - 1))
                }
            }
            return mask
        }

        private fun weekdayOfToken(raw: String): Int? {
            var t = raw.trim().trim('(', ')', '[', ']', '（', '）')
            t = t.removePrefix("星期").removePrefix("礼拜").removePrefix("周")
            if (t == "日" || t == "天") return 7
            val n = when (t) {
                "一" -> 1; "二" -> 2; "三" -> 3; "四" -> 4; "五" -> 5; "六" -> 6; "七" -> 7
                else -> t.toIntOrNull()
            }
            return if (n != null && n in 1..7) n else null
        }

        /**
         * 上传时间（秒）→ 北京时间年份（v1.5.0）：固定 UTC+8；<=0 返回 0。
         */
        fun beijingYear(uploadTimeSec: Long): Int {
            val d = beijingDateOrNull(uploadTimeSec) ?: return 0
            return runCatching {
                val fmt = SimpleDateFormat("yyyy", Locale.US)
                fmt.timeZone = TimeZone.getTimeZone("UTC")
                fmt.format(d).toInt()
            }.getOrDefault(0)
        }

        /**
         * 解析上传年份输入（v1.5.0）→ 年份集合；空/无有效内容返回空集合（= 不限）。
         * 支持 2024,2026 / 2024-2027 / 2024~2027 / 2024 至 2027（全角数字和符号先 NFKC 归一）；
         * 年份范围限制在 1970..2100，非法片段忽略，不抛异常。
         */
        fun parseYearSet(raw: String?): Set<Int> {
            if (raw.isNullOrBlank()) return emptySet()
            val n = Normalizer.normalize(raw, Normalizer.Form.NFKC).trim()
                .replace(Regex("\\s*([-~—–至到])\\s*")) { it.groupValues[1] }
            val out = LinkedHashSet<Int>()
            for (tok in n.split(' ', '\t', '\n', '\r', ',', '，', '、', ';', '；', '\u3000')) {
                val t = tok.trim()
                if (t.isEmpty()) continue
                val parts = t.split(Regex("[-~—–至到]"))
                if (parts.size == 1) {
                    yearToken(parts[0])?.let { out.add(it) }
                } else if (parts.size == 2) {
                    val a = yearToken(parts[0])
                    val b = yearToken(parts[1])
                    if (a != null && b != null && a <= b) {
                        for (y in a..b) out.add(y)
                    }
                }
            }
            return out
        }

        private fun yearToken(raw: String): Int? {
            val t = raw.trim()
            if (!Regex("\\d{4}").matches(t)) return null
            val y = t.toIntOrNull() ?: return null
            return if (y in 1970..2100) y else null
        }

        /**
         * 上传时间（秒）→ 北京时间月份（v1.6.0）：1~12，固定 UTC+8；<=0 返回 0。
         */
        fun beijingMonth(uploadTimeSec: Long): Int {
            val d = beijingDateOrNull(uploadTimeSec) ?: return 0
            return runCatching {
                val fmt = SimpleDateFormat("MM", Locale.US)
                fmt.timeZone = TimeZone.getTimeZone("UTC")
                fmt.format(d).toInt()
            }.getOrDefault(0)
        }

        /**
         * 解析上传月份输入（v1.6.0）→ 月份集合；空/无有效内容返回空集合（= 不限）。
         * 支持 1,3,12 / 1-6 / 1~6 / 1 至 6（全角数字和符号先 NFKC 归一）；
         * 月份限制在 1..12，非法片段和倒序区间忽略，不抛异常。
         */
        fun parseMonthSet(raw: String?): Set<Int> {
            if (raw.isNullOrBlank()) return emptySet()
            val n = Normalizer.normalize(raw, Normalizer.Form.NFKC).trim()
                .replace(Regex("\\s*([-~—–至到])\\s*")) { it.groupValues[1] }
            val out = LinkedHashSet<Int>()
            for (tok in n.split(' ', '\t', '\n', '\r', ',', '，', '、', ';', '；', '\u3000')) {
                val t = tok.trim()
                if (t.isEmpty()) continue
                val parts = t.split(Regex("[-~—–至到]"))
                if (parts.size == 1) {
                    monthToken(parts[0])?.let { out.add(it) }
                } else if (parts.size == 2) {
                    val a = monthToken(parts[0])
                    val b = monthToken(parts[1])
                    if (a != null && b != null && a <= b) {
                        for (m in a..b) out.add(m)
                    }
                }
            }
            return out
        }

        private fun monthToken(raw: String): Int? {
            val t = raw.trim()
            if (!Regex("\\d{1,2}").matches(t)) return null
            val m = t.toIntOrNull() ?: return null
            return if (m in 1..12) m else null
        }

        /** 文件名主体（v1.4.6）：去掉最后一个点后面的扩展名；没有点或点在开头时原样返回（已去首尾空白）。 */
        /**
         * 取文件名主体（去掉最后一个扩展名并 trim）。
         * v1.7.26 修复：和 [FileClassifier.extensionOf] 同口径——结尾孤点（如「123.」「纪要.」）算无后缀，
         * 整个 trim 后的名字都是主体，不再把末尾孤点当扩展名分隔符；
         * 之前只有「主体构成」筛选单独按这个口径处理，主体长度 / 主体关键词 / 预览 base: 等处仍会把点去掉。
         */
        fun baseNameWithoutExt(name: String): String {
            val trimmed = name.trim()
            if (FileClassifier.extensionOf(trimmed).isEmpty()) return trimmed
            val dot = trimmed.lastIndexOf('.')
            return if (dot > 0) trimmed.substring(0, dot) else trimmed
        }

        /** 是否包含英文字母（v1.4.6）：A-Z / a-z，全角英文字母（Ａ-Ｚ / ａ-ｚ）也算。 */
        fun containsLatinLetter(s: String): Boolean {
            var i = 0
            while (i < s.length) {
                val cp = Character.codePointAt(s, i)
                if (cp in 0x41..0x5A || cp in 0x61..0x7A || cp in 0xFF21..0xFF3A || cp in 0xFF41..0xFF5A) return true
                i += Character.charCount(cp)
            }
            return false
        }

        /** v1.7.8：单个字符是否英文字母（A-Z / a-z / 全角字母）。 */
        fun isLatinLetter(c: Char): Boolean =
            c in 'A'..'Z' || c in 'a'..'z' || c in '\uFF21'..'\uFF3A' || c in '\uFF41'..'\uFF5A'

        /** 关键词拆分时的分隔符（和 v1.7.15 及以前一致；全角空格 U+3000 也算）。 */
        private fun isTokenSeparator(ch: Char): Boolean =
            ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r' || ch == ',' || ch == '，' ||
                ch == '、' || ch == ';' || ch == '；' || ch == '\u3000'

        /**
         * v1.7.16：引号感知拆分——英文双引号 `"..."` / 中文双引号 `“...”`（以及全角 ＂...＂）里的
         * 空格、逗号等不再当分隔符，整段（去掉外层引号）作为一个词；引号不写进词里。
         * 引号未闭合时把后面的内容整个当一个词；空引号 `""` 不产生词。
         */
        private fun splitTokensInternal(raw: String, lower: Boolean): List<String> {
            val src = if (lower) raw.lowercase(Locale.ROOT) else raw
            val out = ArrayList<String>()
            val cur = StringBuilder()
            var quoteEnd: Char? = null
            fun flush() {
                val t = cur.toString().trim()
                if (t.isNotEmpty()) out.add(t)
                cur.setLength(0)
            }
            for (ch in src) {
                val close = quoteEnd
                if (close != null) {
                    if (ch == close) quoteEnd = null else cur.append(ch)
                } else {
                    when {
                        ch == '"' -> quoteEnd = '"'
                        ch == '“' -> quoteEnd = '”'
                        ch == '＂' -> quoteEnd = '＂'
                        isTokenSeparator(ch) -> flush()
                        else -> cur.append(ch)
                    }
                }
            }
            flush()
            return out.distinct()
        }

        /** 把「数学, 答案 讲稿」这类输入拆成小写词列表：按空格/逗号/顿号/分号切分，去重；引号里的整段当一个词（v1.7.16）。 */
        fun splitTokens(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return splitTokensInternal(raw, lower = true)
        }

        /** v1.7.3：和 [splitTokens] 同样的分隔符/去空白/去重/引号规则，但保留原大小写（关键词大小写敏感用）。 */
        fun splitTokensRaw(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return splitTokensInternal(raw, lower = false)
        }

        /**
         * 解析「sai, blend, .PSD, _v2」这类后缀输入：去点、小写、去重、去空白；
         * 带路径非法字符的丢弃；「无后缀 / (空)」这类空白后缀词不当作后缀（由 [wantsNoExt] 识别为 noExt）。
         */
        fun parseCustomExts(raw: String?): Set<String> {
            if (raw.isNullOrBlank()) return emptySet()
            val illegal = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
            // v1.4.1 修复：补上全角空格 U+3000 分隔（之前「ＰＤＦ　ＴＸＴ」「PDF　无后缀」会粘成一个后缀词）
            return raw.split(',', '，', ';', '；', ' ', '\n', '\r', '\t', '、', '\u3000')
                .map { it.trim().trimStart('.') }
                .filter { it.isNotEmpty() && it.none { c -> c in illegal } }
                .map { it.lowercase(Locale.ROOT) }
                .filter { it !in NO_EXT_TOKENS }
                .toSet()
        }

        /**
         * v1.7.20 修复：后缀输入框校验用——(raw) 里至少有一个可生效的内容（普通后缀词条或「无后缀」别名）。
         * 只有分隔符（空格/逗号/顿号/分号等）或只有非法字符（如 * ? |）时返回 false，
         * 界面据此提示用户而不是静默忽略（之前自定义/排除后缀只填分隔符会被当成「没填」，
         * 类型全不选时甚至退化成不过滤、把全部文件都扫出来）。
         */
        fun hasUsableCustomExtInput(raw: String?): Boolean =
            parseCustomExts(raw).isNotEmpty() || wantsNoExt(raw)
    }
}
