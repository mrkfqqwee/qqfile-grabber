package io.github.qqfilegrabber.core

/**
 * v1.7.5：把当前这次扫描/抓取实际使用的筛选条件整理成可读的纯文本报告（导出 筛选条件_时间.txt 用）。
 * 只列出真正生效的条件；没有任何附加筛选时明确写「无附加筛选条件」，避免空白报告让人看不懂。
 * 纯逻辑、不依赖 Android，方便 JVM 单测。
 */
object FilterReport {

    /**
     * @param targets 本次任务实际扫描/抓取的群列表（v1.7.6 修复：多选群聊时报告只显示第一个群的问题）
     * @param version 当前模块版本号（由调用方传 GrabServer.VERSION，避免报告里把版本号写死变旧）
     */
    fun build(cfg: ScanConfig, targets: List<GroupTarget> = emptyList(), version: String = ""): String {
        val lines = ArrayList<String>()
        lines.add("QQ群文件抓取器 · 筛选条件报告")
        lines.add("")
        lines.add("【扫描范围】")
        val scope = when {
            cfg.groupCode > 0L && cfg.groupName.isNotBlank() -> "群号 ${cfg.groupCode}（${cfg.groupName.trim()}）"
            cfg.groupCode > 0L -> "群号 ${cfg.groupCode}"
            cfg.groupName.isNotBlank() -> "群名 ${cfg.groupName.trim()}"
            else -> "未指定（由任务按所选群聊执行）"
        }
        val validTargets = targets.filter { it.code > 0L || it.name.isNotBlank() }
        if (validTargets.size == 1) {
            lines.add("目标：" + targetText(validTargets[0]))
        } else if (validTargets.size > 1) {
            lines.add("目标：${validTargets.size} 个群聊")
            for (t in validTargets) lines.add("  · " + targetText(t))
        } else {
            lines.add("目标：" + scope)
        }
        lines.add("递归子文件夹：" + if (cfg.recursive) "是" else "否（只扫群根目录当前文件夹）")
        val allTypes = FileCategory.values().toSet()
        val hasExtraType = cfg.customExts.isNotEmpty() || cfg.noExt
        val typeText = when {
            cfg.types.isNotEmpty() && cfg.types == allTypes -> "全部类型"
            cfg.types.isNotEmpty() -> {
                val base = cfg.types.joinToString("、") { it.label }
                if (hasExtraType) "$base（并额外包含自定义后缀 / 空白后缀）" else base
            }
            hasExtraType -> "未勾选大类，仅按自定义后缀 / 空白后缀筛选"
            else -> "不限（不按文件类型过滤）"
        }
        lines.add("文件类型：" + typeText)
        lines.add("")

        val conds = ArrayList<String>()
        addIf(conds, cfg.customExts.isNotEmpty(), "自定义后缀：" + cfg.customExts.joinToString(", "))
        addIf(conds, cfg.noExt, "空白后缀（无扩展名）：是")
        addIf(conds, cfg.excludeExts.isNotEmpty(), "排除后缀：" + cfg.excludeExts.joinToString(", "))
        addIf(conds, cfg.excludeNoExt, "排除空白后缀（只要带扩展名的文件）：是")
        addIf(conds, cfg.strictExtMatch && (cfg.customExts.isNotEmpty() || cfg.excludeExts.isNotEmpty()), "后缀严格模式：是（只按扩展名完全相等匹配）")
        // v1.7.19 修复：extMinHits > 0 时核心层按「至少命中 N 个」优先，不再同时报告「全部命中」
        addIf(conds, cfg.extAll && cfg.extMinHits <= 0 && cfg.customExts.isNotEmpty(), "自定义后缀全部命中：是（列出的每个后缀都要各自命中；严格模式 + 多个不同后缀会一个都抓不到）")
        addIf(conds, cfg.extMinHits > 0 && cfg.customExts.isNotEmpty(), "自定义后缀至少命中 ${cfg.extMinHits} 个：是（按去重后缀词条计数，优先于「全部命中 / 任意一个」）")
        addIf(conds, cfg.excludeExtMinHits > 0 && cfg.excludeExts.isNotEmpty(), "排除后缀至少命中 ${cfg.excludeExtMinHits} 个才排除：是（按去重排除后缀词条计数，优先于任意一个命中就排除）")

        if (cfg.keyword.isNotBlank()) {
            val mode = NameMatchMode.labelOf(cfg.keywordMode)
            val parts = ArrayList<String>()
            parts.add("匹配方式：" + mode)
            if (cfg.keywordMinHits > 0) parts.add("至少命中 ${cfg.keywordMinHits} 个词（优先于「全部命中 / 任意一个」）")
            else parts.add(if (cfg.keywordAll) "全部词都命中" else "任意一个词命中")
            if (cfg.wildcard) parts.add("通配符 * / ?：开")
            if (cfg.keywordCaseSensitive) parts.add("区分大小写")
            if (cfg.keywordBaseNameOnly) parts.add("只匹配去掉扩展名的名字主体")
            conds.add("自定义名称关键词：${cfg.keyword.trim()}（${parts.joinToString("；")}）")
        }
        if (cfg.excludeKeyword.isNotBlank()) {
            val parts = ArrayList<String>()
            if (cfg.excludeKeywordMinHits > 0) parts.add("至少命中 ${cfg.excludeKeywordMinHits} 个排除词才排除（优先于「全部命中 / 任意一个」）")
            else if (cfg.excludeKeywordAll) parts.add("全部排除词都命中才排除") else parts.add("任意一个排除词命中就排除")
            if (cfg.wildcard) parts.add("通配符 * / ?：开")
            if (cfg.keywordCaseSensitive) parts.add("区分大小写")
            if (cfg.keywordBaseNameOnly) parts.add("只匹配去掉扩展名的名字主体")
            conds.add("排除词：${cfg.excludeKeyword.trim()}（${parts.joinToString("；")}）")
        }
        addIf(conds, cfg.nameRegex.isNotBlank(), "文件名正则：${cfg.nameRegex.trim()}")
        addIf(conds, cfg.excludeNameRegex.isNotBlank(), "排除文件名正则：${cfg.excludeNameRegex.trim()}")

        if (cfg.pathKeyword.isNotBlank()) {
            conds.add("路径关键词：${cfg.pathKeyword.trim()}（" + (if (cfg.pathUploaderAll) "全部词都命中" else "任意一个词命中") + "）")
        }
        addIf(conds, cfg.excludePathKeyword.isNotBlank(), "排除路径关键词：${cfg.excludePathKeyword.trim()}")
        addIf(conds, cfg.pathRegex.isNotBlank(), "路径正则：${cfg.pathRegex.trim()}")
        addIf(conds, cfg.excludePathRegex.isNotBlank(), "排除路径正则：${cfg.excludePathRegex.trim()}")

        if (cfg.uploaderKeyword.isNotBlank()) {
            conds.add("上传者关键词：${cfg.uploaderKeyword.trim()}（" + (if (cfg.pathUploaderAll) "全部词都命中" else "任意一个词命中") + "）")
        }
        addIf(conds, cfg.excludeUploaderKeyword.isNotBlank(), "排除上传者关键词：${cfg.excludeUploaderKeyword.trim()}")
        addIf(conds, cfg.uploaderRegex.isNotBlank(), "上传者正则：${cfg.uploaderRegex.trim()}")
        addIf(conds, cfg.excludeUploaderRegex.isNotBlank(), "排除上传者正则：${cfg.excludeUploaderRegex.trim()}")
        addIf(conds, cfg.requireUploader, "只抓带上传者名字的文件：是（上传者为空/纯空白跳过）")
        addIf(conds, cfg.nameContainsUploader, "只抓文件名包含上传者名字：是（文件名含扩展名，忽略大小写；上传者为空时不命中）")
        addIf(conds, cfg.excludeNameContainsUploader, "排除文件名包含上传者名字：是（文件名含扩展名，忽略大小写；上传者为空时不排除）")
        // v1.7.19：文件名包含群名（只抓 / 排除）
        addIf(conds, cfg.nameContainsGroup, "只抓文件名包含群名：是（文件名含扩展名，忽略大小写；群名为空时不命中）")
        addIf(conds, cfg.excludeNameContainsGroup, "排除文件名包含群名：是（文件名含扩展名，忽略大小写；群名为空时不排除）")
        addIf(conds, cfg.nameContainsGroupCode, "只抓文件名包含群号：是（文件名含扩展名；群号 <= 0 时不命中）")
        addIf(conds, cfg.excludeNameContainsGroupCode, "排除文件名包含群号：是（文件名含扩展名；群号 <= 0 时不排除）")
        // v1.7.23：文件名主体纯数字（只抓 / 排除）
        addIf(conds, cfg.nameBaseAllDigits, "只抓文件名主体为纯数字：是（去掉扩展名并忽略首尾空白后全部是数字；空主体不算命中）")
        addIf(conds, cfg.excludeNameBaseAllDigits, "排除文件名主体为纯数字：是（去掉扩展名并忽略首尾空白后全部是数字；空主体不排除）")
        // v1.7.24：文件名主体纯中文汉字 / 纯英文字母（只抓 / 排除）
        addIf(conds, cfg.nameBaseAllCjk, "只抓文件名主体为纯中文汉字：是（去掉扩展名并忽略首尾空白后每个字都是中文汉字；含标点/字母/数字或空主体不算命中）")
        addIf(conds, cfg.excludeNameBaseAllCjk, "排除文件名主体为纯中文汉字：是（去掉扩展名并忽略首尾空白后每个字都是中文汉字；空主体不排除）")
        addIf(conds, cfg.nameBaseAllLetter, "只抓文件名主体为纯英文字母：是（去掉扩展名并忽略首尾空白后全部是 A-Z/a-z 或全角字母；空主体不算命中）")
        addIf(conds, cfg.excludeNameBaseAllLetter, "排除文件名主体为纯英文字母：是（去掉扩展名并忽略首尾空白后全部是 A-Z/a-z 或全角字母；空主体不排除）")
        // v1.7.25：文件名主体纯英文字母数字 / 纯中文汉字或英文字母（只抓 / 排除）
        addIf(conds, cfg.nameBaseAllAlnum, "只抓文件名主体为纯英文字母数字：是（去掉扩展名并忽略首尾空白后只含英文字母和数字，可混合；含空格/标点/中文或空主体不算命中）")
        addIf(conds, cfg.excludeNameBaseAllAlnum, "排除文件名主体为纯英文字母数字：是（去掉扩展名并忽略首尾空白后只含英文字母和数字，可混合；空主体不排除）")
        addIf(conds, cfg.nameBaseAllCjkLetter, "只抓文件名主体为纯中文汉字或英文字母：是（去掉扩展名并忽略首尾空白后只含中文汉字和英文字母，可混合；含数字/标点/空格或空主体不算命中）")
        addIf(conds, cfg.excludeNameBaseAllCjkLetter, "排除文件名主体为纯中文汉字或英文字母：是（去掉扩展名并忽略首尾空白后只含中文汉字和英文字母，可混合；空主体不排除）")

        addIf(conds, cfg.skipHidden, "排除隐藏文件：是（文件名以 . 开头的不要）")
        addIf(conds, cfg.skipEmpty, "跳过 0 字节空文件：是")
        addIf(conds, cfg.onlyEmpty, "只抓 0 字节空文件：是")
        addIf(conds, cfg.skipDead, "跳过已失效文件：是")
        addIf(conds, cfg.requireMd5, "只抓带 MD5 的文件：是")
        addIf(conds, cfg.nameHasDigit, "只抓文件名含数字：是")
        addIf(conds, cfg.nameStartsWithDigit, "只抓文件名主体以数字开头：是")
        addIf(conds, cfg.nameEndsWithDigit, "只抓文件名主体以数字结尾：是")
        addIf(conds, cfg.nameEndsWithLetter, "只抓文件名主体以英文字母结尾：是")
        addIf(conds, cfg.excludeNameEndsWithLetter, "排除文件名主体以英文字母结尾：是")
        addIf(conds, cfg.excludeNameStartsWithDigit, "排除文件名主体以数字开头：是")
        addIf(conds, cfg.nameEndsWithCjk, "只抓文件名主体以中文结尾：是")
        addIf(conds, cfg.nameStartsWithLetter, "只抓文件名主体以英文字母开头：是")
        addIf(conds, cfg.excludeNameStartsWithLetter, "排除文件名主体以英文字母开头：是")
        // v1.7.14：主体以中文开头（只抓 / 排除）与只抓根目录文件
        addIf(conds, cfg.nameStartsWithCjk, "只抓文件名主体以中文开头：是")
        addIf(conds, cfg.excludeNameStartsWithCjk, "排除文件名主体以中文开头：是")
        addIf(conds, cfg.excludeNameEndsWithCjk, "排除文件名主体以中文结尾：是")
        addIf(conds, cfg.excludeNameEndsWithDigit, "排除文件名主体以数字结尾：是")
        addIf(conds, cfg.nameHasSpace, "只抓文件名含空格：是")
        addIf(conds, cfg.excludeNameSpace, "排除文件名含空格：是")
        // v1.7.27：文件名含全角字符（只抓 / 排除）
        addIf(conds, cfg.nameHasFullwidth, "只抓文件名含全角字符：是（完整文件名去掉首尾空白后含全角字母/数字/标点/全角空格；NFKC 开启时全角先归一）")
        addIf(conds, cfg.excludeNameHasFullwidth, "排除文件名含全角字符：是（完整文件名去掉首尾空白后含全角字符就排除；NFKC 开启时不排除）")
        addIf(conds, cfg.nameHasCjk, "只抓文件名含中文：是")
        addIf(conds, cfg.nameHasLetter, "只抓文件名主体含英文字母：是")
        addIf(conds, cfg.excludeNameCjk, "排除文件名含中文：是")
        addIf(conds, cfg.excludeNameDigit, "排除文件名含数字：是")
        addIf(conds, cfg.excludeNameLetter, "排除文件名含英文字母：是")
        addIf(conds, cfg.skipRootFiles, "排除群根目录文件：是（只抓子文件夹里的）")
        addIf(conds, cfg.onlyRootFiles, "只抓群根目录文件：是（只抓群根目录散落的文件，子文件夹里的不算）")
        addIf(conds, cfg.skipUnknownTime, "跳过上传时间未知的文件：是")
        addIf(conds, cfg.onlyUnknownTime, "只抓上传时间未知的文件：是")

        addIf(conds, cfg.minSizeBytes > 0L, "最小体积：${cfg.minSizeBytes} 字节")
        addIf(conds, cfg.maxSizeBytes > 0L, "最大体积：${cfg.maxSizeBytes} 字节")
        if (cfg.excludeMinSizeBytes > 0L || cfg.excludeMaxSizeBytes > 0L) {
            val a = if (cfg.excludeMinSizeBytes > 0L) ">= ${cfg.excludeMinSizeBytes}" else ""
            val b = if (cfg.excludeMaxSizeBytes > 0L) "<= ${cfg.excludeMaxSizeBytes}" else ""
            conds.add("排除体积区间：" + listOf(a, b).filter { it.isNotEmpty() }.joinToString(" 且 ") + " 字节的文件")
        }
        addIf(conds, cfg.maxTotalBytes > 0L, "单次下载总体积预算：${cfg.maxTotalBytes} 字节")
        addIf(conds, cfg.perGroupMaxBytes > 0L, "每群体积预算：${cfg.perGroupMaxBytes} 字节")
        addIf(conds, cfg.minDownloadTimes > 0, "最少下载次数：${cfg.minDownloadTimes}")
        addIf(conds, cfg.maxDownloadTimes > 0, "最多下载次数：${cfg.maxDownloadTimes}")
        addIf(conds, cfg.minNameLen > 0, "文件名最短长度：${cfg.minNameLen} 字")
        addIf(conds, cfg.maxNameLen > 0, "文件名最长长度：${cfg.maxNameLen} 字")
        if (cfg.minBaseNameLen > 0 || cfg.maxBaseNameLen > 0) {
            val a = if (cfg.minBaseNameLen > 0) ">= ${cfg.minBaseNameLen}" else ""
            val b = if (cfg.maxBaseNameLen > 0) "<= ${cfg.maxBaseNameLen}" else ""
            conds.add("文件名主体长度（不含扩展名）：" + listOf(a, b).filter { it.isNotEmpty() }.joinToString(" 且 ") + " 字")
        }
        // v1.7.27：扩展名长度范围（无后缀长度 0）
        if (cfg.minExtLen > 0 || cfg.maxExtLen > 0) {
            val a = if (cfg.minExtLen > 0) ">= ${cfg.minExtLen}" else ""
            val b = if (cfg.maxExtLen > 0) "<= ${cfg.maxExtLen}" else ""
            conds.add("扩展名长度（无后缀算 0）：" + listOf(a, b).filter { it.isNotEmpty() }.joinToString(" 且 ") + " 字")
        }
        if (cfg.excludeMinNameLen > 0 || cfg.excludeMaxNameLen > 0) {
            val a = if (cfg.excludeMinNameLen > 0) ">= ${cfg.excludeMinNameLen}" else ""
            val b = if (cfg.excludeMaxNameLen > 0) "<= ${cfg.excludeMaxNameLen}" else ""
            conds.add("排除文件名长度：" + listOf(a, b).filter { it.isNotEmpty() }.joinToString(" 且 ") + " 字的文件")
        }
        addIf(conds, cfg.minFolderDepth > 0, "所在文件夹最少层数：${cfg.minFolderDepth}")
        addIf(conds, cfg.maxFolderDepth > 0, "所在文件夹最多层数：${cfg.maxFolderDepth}")
        if (cfg.excludeMinFolderDepth > 0 || cfg.excludeMaxFolderDepth > 0) {
            val a = if (cfg.excludeMinFolderDepth > 0) ">= ${cfg.excludeMinFolderDepth}" else ""
            val b = if (cfg.excludeMaxFolderDepth > 0) "<= ${cfg.excludeMaxFolderDepth}" else ""
            conds.add("排除所在文件夹深度：" + listOf(a, b).filter { it.isNotEmpty() }.joinToString(" 且 ") + " 层的文件")
        }

        addIf(conds, cfg.afterDays > 0, "只抓最近 ${cfg.afterDays} 天内上传的")
        addIf(conds, cfg.olderThanDays > 0, "只抓 ${cfg.olderThanDays} 天以前上传的")
        addIf(conds, cfg.recentHours > 0, "只抓最近 ${cfg.recentHours} 小时内上传的")
        addIf(conds, cfg.afterDate.isNotBlank(), "上传日期起：${cfg.afterDate.trim()}")
        addIf(conds, cfg.beforeDate.isNotBlank(), "上传日期止：${cfg.beforeDate.trim()}")
        addIf(conds, cfg.excludeAfterDate.isNotBlank(), "排除上传日期起：${cfg.excludeAfterDate.trim()}")
        addIf(conds, cfg.excludeBeforeDate.isNotBlank(), "排除上传日期止：${cfg.excludeBeforeDate.trim()}")
        if (cfg.uploadHourStart >= 0 || cfg.uploadHourEnd >= 0) {
            conds.add("上传时段（北京时间）：${hourText(cfg.uploadHourStart, 0)} ~ ${hourText(cfg.uploadHourEnd, 23)}")
        }
        if (cfg.excludeHourStart >= 0 || cfg.excludeHourEnd >= 0) {
            conds.add("排除上传时段（北京时间）：${hourText(cfg.excludeHourStart, 0)} ~ ${hourText(cfg.excludeHourEnd, 23)}")
        }
        addIf(conds, cfg.uploadWeekdays.isNotBlank(), "上传星期：${cfg.uploadWeekdays.trim()}")
        addIf(conds, cfg.excludeWeekdays.isNotBlank(), "排除上传星期：${cfg.excludeWeekdays.trim()}")
        addIf(conds, cfg.uploadYears.isNotBlank(), "上传年份：${cfg.uploadYears.trim()}")
        addIf(conds, cfg.excludeYears.isNotBlank(), "排除上传年份：${cfg.excludeYears.trim()}")
        addIf(conds, cfg.uploadMonths.isNotBlank(), "上传月份：${cfg.uploadMonths.trim()}")
        addIf(conds, cfg.excludeMonths.isNotBlank(), "排除上传月份：${cfg.excludeMonths.trim()}")

        addIf(conds, cfg.pruneKeywords.isNotBlank(), "跳过这些文件夹（整棵子树不下探）：${cfg.pruneKeywords.trim()}")
        addIf(conds, cfg.duplicatesOnly, "只抓重复文件：是（" + (if (cfg.duplicatesByMd5) "按 MD5 归组" else "按文件名归组") + "）")
        addIf(conds, cfg.onlyAdded, "只抓较上次扫描新增的文件：是")

        if (conds.isEmpty()) {
            lines.add("没有附加筛选条件：当前会匹配所选群聊里的全部文件。")
        } else {
            lines.add("已启用筛选条件（共 ${conds.size} 项）：")
            for (c in conds) lines.add("· " + c)
        }

        val opts = ArrayList<String>()
        addIf(opts, cfg.maxResults > 0, "最多抓取文件数：${cfg.maxResults}")
        addIf(opts, cfg.perGroupLimit > 0, "每群最多抓取：${cfg.perGroupLimit}")
        addIf(opts, cfg.sortMode.isNotBlank(), "下载顺序：${SortMode.labelOf(cfg.sortMode)}")
        if (cfg.dedupe) {
            val extra = ArrayList<String>()
            if (cfg.dedupeByName) extra.add("同名去重")
            if (cfg.dedupeKeep != DedupeKeep.FIRST.key) extra.add("保留策略：" + DedupeKeep.labelOf(cfg.dedupeKeep))
            opts.add("去重：开" + if (extra.isEmpty()) "" else "（${extra.joinToString("；")}）")
        }
        addIf(opts, cfg.onlyNew, "只抓新文件（本地已有的跳过）：是")
        addIf(opts, cfg.forceRedownload, "强制重新下载：是")
        addIf(opts, cfg.nfkc, "全半角归一化（NFKC）：开")
        addIf(opts, cfg.dirLayout != DirLayout.CATEGORY.key, "保存目录结构：${DirLayout.labelOf(cfg.dirLayout)}")
        addIf(opts, cfg.filePrefix.isNotBlank(), "保存文件名前缀：${cfg.filePrefix.trim()}")
        addIf(opts, cfg.fileNameTemplate.isNotBlank(), "保存文件名模板：${cfg.fileNameTemplate.trim()}")
        addIf(opts, cfg.dirTemplate.isNotBlank() && cfg.dirLayout == DirLayout.TEMPLATE.key, "自定义目录模板：${cfg.dirTemplate.trim()}")
        addIf(opts, cfg.maxDepth > 0, "最多下探子文件夹层数：${cfg.maxDepth}")
        addIf(opts, cfg.maxScanSeconds > 0, "单群扫描最长秒数：${cfg.maxScanSeconds}")
        addIf(opts, cfg.speedLimitKbps > 0, "下载限速：${cfg.speedLimitKbps} KB/s")
        if (cfg.concurrency != 2) opts.add("同时下载数：${cfg.concurrency}（默认 2）")
        addIf(opts, cfg.wifiOnly, "仅 Wi-Fi 时下载：是")
        addIf(opts, cfg.chargeOnly, "仅充电时下载：是")
        addIf(opts, cfg.verifyMd5, "下载后校验 MD5：是")
        if (cfg.autoRetry > 0) opts.add("失败自动重试轮数：${cfg.autoRetry}")
        addIf(opts, cfg.autoCleanParts, "任务结束自动清理残留 .part：是")
        addIf(opts, cfg.autoExportFailures, "有失败项时自动导出失败清单：是")
        addIf(opts, cfg.autoExportSummary, "任务结束自动导出合并总清单：是")
        addIf(opts, cfg.autoExportHtmlReport, "任务结束自动导出 HTML 报告：是")

        if (opts.isNotEmpty()) {
            lines.add("")
            lines.add("【下载与保存设置】")
            for (o in opts) lines.add("· " + o)
        }
        lines.add("")
        lines.add(
            if (version.isNotBlank()) {
                "（报告由 qqfile-grabber v${version.trim()} 生成，仅记录本次扫描/抓取使用的条件）"
            } else {
                "（报告由 qqfile-grabber 生成，仅记录本次扫描/抓取使用的条件）"
            },
        )
        return lines.joinToString("\n") + "\n"
    }

    private fun targetText(t: GroupTarget): String {
        val name = t.name.trim()
        return when {
            t.code > 0L && name.isNotBlank() -> "群号 ${t.code}（$name）"
            t.code > 0L -> "群号 ${t.code}"
            name.isNotBlank() -> "群名 $name"
            else -> "未指定"
        }
    }

    private fun addIf(list: MutableList<String>, cond: Boolean, text: String) {
        if (cond) list.add(text)
    }

    private fun hourText(h: Int, fallback: Int): String {
        val v = if (h in 0..23) h else fallback
        return String.format(java.util.Locale.US, "%02d:00", v)
    }
}
