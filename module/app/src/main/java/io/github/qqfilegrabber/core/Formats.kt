package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 小工具：大小/时间格式化、路径片段清洗。全部是纯 Kotlin，单元测试直接覆盖。 */
object Formats {
    private val ILLEGAL = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")
    private val TEMPLATE_TOKEN = Regex("\\{(群名|群号|分类|类型|扩展名|上传者|年月|日期|月日|年|月|日|时|时分|季度|周|大小|大小档|星期|下载次数|MD5前8|md5前8)\\}")

    /**
     * v1.7.36 修复：极端大的秒级时间戳（> Long.MAX_VALUE / 1000）乘 1000 会溢出 Long，
     * Date 会退回到 1970 附近；超出可表示范围返回 null，统一由调用方回退「未知时间」。
     */
    private fun safeDateOfSeconds(sec: Long): Date? {
        if (sec <= 0L || sec > Long.MAX_VALUE / 1000L) return null
        return Date(sec * 1000L)
    }

    /**
     * v1.4.9 修复：按长度截断时不要从中间劈开 emoji 等代理对（UTF-16 两个 char），
     * 否则会留下半个字符（落盘/MediaStore 显示成问号或乱码）。
     */
    private fun cutSafe(s: String, end: Int): String {
        if (end <= 0 || s.isEmpty()) return ""
        if (end >= s.length) return s
        var e = end
        if (Character.isHighSurrogate(s[e - 1]) && Character.isLowSurrogate(s[e])) e--
        return s.substring(0, e)
    }

    /** 人类可读大小：B / KB / MB / GB / TB（保留两位小数，整数不带小数）。 */
    fun size(bytes: Long): String {
        if (bytes < 0) return "0 B"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble() / 1024.0
        var idx = 0
        while (value >= 1024.0 && idx < units.size - 1) {
            value /= 1024.0
            idx++
        }
        return if (value >= 100) {
            String.format(Locale.US, "%.0f %s", value, units[idx])
        } else {
            String.format(Locale.US, "%.2f %s", value, units[idx])
        }
    }

    fun time(sec: Long): String {
        val d = safeDateOfSeconds(sec) ?: return "-"
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return fmt.format(d)
    }

    /**
     * 清洗成可用的路径片段：替换 Windows/Android 非法字符与首尾空白。
     * blank 或全被替换成下划线时用 fallback；过长截断（保留前 80 个字符）。
     */
    fun pathSegment(raw: String?, fallback: String): String {
        var s = (raw ?: "").trim()
        s = ILLEGAL.replace(s, "_")
        s = s.trim('.', ' ')
        if (s.isEmpty() || s.all { it == '_' }) s = fallback
        if (s.length > 80) s = cutSafe(s, 80).trimEnd()
        if (s.isEmpty()) s = fallback
        return s
    }

    /** 文件名清洗：保留扩展名（尽量），整体不超过 120 字符。 */
    fun fileName(raw: String?, fallback: String): String {
        var s = (raw ?: "").trim()
        s = ILLEGAL.replace(s, "_").trim('.', ' ')
        if (s.isEmpty()) s = fallback
        if (s.length > 120) {
            val ext = FileClassifier.extensionOf(s)
            if (ext.isNotEmpty() && ext.length <= 12) {
                val head = cutSafe(s, 120 - ext.length - 1).trimEnd()
                s = "$head.$ext"
            } else {
                s = cutSafe(s, 120).trimEnd()
            }
        }
        return s
    }

    /** 两段式群目录名：群名_群号，如「学习资料群_123456」。 */
    /** 时长：`95ms` → `0 秒`；`95300` → `1 分 35 秒`。 */
    fun duration(elapsedMs: Long): String {
        val sec = (elapsedMs.coerceAtLeast(0L)) / 1000L
        return if (sec < 60L) "$sec 秒" else "${sec / 60L} 分 ${sec % 60L} 秒"
    }

    fun groupDirName(groupName: String, groupCode: Long): String =
        pathSegment(groupName, "群") + "_" + groupCode

    /** 计算相对保存目录（默认按类型分目录）：<群名_群号>/<类型>。 */
    fun relativeDir(groupName: String, groupCode: Long, category: FileCategory): String =
        relativeDir(groupName, groupCode, category, DirLayout.CATEGORY, "", 0L)

    /**
     * 计算相对保存目录（v1.1.0 支持 4 种目录结构，v1.3.0 新增按扩展名，v1.3.2 新增按大小分档，见 [DirLayout]）：
     * - 按类型：<群名_群号>/<类型>
     * - 按上传者：<群名_群号>/<上传者>（空名字用「未知上传者」，非法字符清洗）
     * - 按上传年月：<群名_群号>/<yyyy-MM>（上传时间缺失用「未知时间」）
     * - 按上传年份（v1.7.7）：<群名_群号>/<yyyy>（上传时间缺失用「未知时间」）
     * - 按上传周（v1.4.2；v1.4.3 改用周纪年）：<群名_群号>/<YYYY-Www>（上传时间缺失用「未知时间」）
     * - 按上传星期（v1.7.1）：<群名_群号>/<周一~周日>（北京时间；上传时间缺失用「未知时间」）
     * - 按扩展名：<群名_群号>/<扩展名小写>（无后缀用「无后缀」；[fileName] 不传时按无后缀算）
     * - 按大小：<群名_群号>/<大小档位>（见 [sizeBucket]；[sizeBytes] 不传按 0 算「小于1MB」）
     * - 按类型+上传者（v1.5.0）：<群名_群号>/<类型>/<上传者>（空上传者用「未知上传者」）
     * - 按年月+类型（v1.6.0）：<群名_群号>/<yyyy-MM>/<类型>（上传时间缺失用「未知时间」）
     * - 按上传者+年月（v1.7.0）：<群名_群号>/<上传者>/<yyyy-MM>（空上传者用「未知上传者」，上传时间缺失用「未知时间」）
     * - 按上传者+年份（v1.7.12）：<群名_群号>/<上传者>/<yyyy>（空上传者用「未知上传者」，上传时间缺失用「未知时间」）
     * - 按上传者+扩展名（v1.7.14）：<群名_群号>/<上传者>/<扩展名小写或 无后缀>（空上传者用「未知上传者」）
     * - 按扩展名+年月（v1.7.3）：<群名_群号>/<扩展名小写或 无后缀>/<yyyy-MM>（上传时间缺失用「未知时间」）
     * - 按年月+扩展名（v1.7.16）：<群名_群号>/<yyyy-MM>/<扩展名小写或 无后缀>（上传时间缺失用「未知时间」）
     * - 按大小档+扩展名（v1.7.18）：<群名_群号>/<大小档位>/<扩展名小写或 无后缀>（见 [sizeBucket]）
     * - 按年份+扩展名（v1.7.19）：<群名_群号>/<yyyy>/<扩展名小写或 无后缀>（上传时间缺失用「未知时间」）
     * - 按类型+大小档（v1.7.24）：<群名_群号>/<类型>/<大小档>
     * - 按大小档+类型（v1.7.25）：<群名_群号>/<大小档>/<类型>
     * - 按年月+大小档（v1.7.27）：<群名_群号>/<yyyy-MM>/<大小档>（上传时间缺失用「未知时间」）
     * - 按扩展名+大小档（v1.7.35）：<群名_群号>/<扩展名小写或 无后缀>/<大小档>（NFKC 开启时全角点/全角字母先归一；负数按 0 算「小于1MB」）
     * - 按类型+星期（v1.7.37）：<群名_群号>/<类型>/<周一~周日|未知时间>（北京时间）
     * - 按扩展名+星期（v1.7.39）：<群名_群号>/<扩展名小写或 无后缀>/<周一~周日|未知时间>（NFKC 时全角点/全角字母先归一，北京时间）
     * - 不分目录：<群名_群号>
     * - 自定义目录（v1.3.4）：<群名_群号>/<按 [dirTemplate] 展开的各级目录>，空模板/展开为空时退回「按类型」
     */
    fun relativeDir(
        groupName: String,
        groupCode: Long,
        category: FileCategory,
        layout: DirLayout,
        uploader: String = "",
        uploadTimeSec: Long = 0L,
        fileName: String = "",
        sizeBytes: Long = 0L,
        dirTemplate: String = "",
        downloadTimes: Int = 0,
        md5: String = "",
        // v1.7.1：和扫描的「全角转半角（NFKC）」开关保持一致；开启时「按扩展名」目录和模板 {扩展名}
        // 才能把「报告．ＰＤＦ」里的全角点/全角字母识别成 pdf，不再错归「无后缀」
        nfkc: Boolean = false,
    ): String {
        val group = groupDirName(groupName, groupCode)
        val effName = if (nfkc) Normalizer.normalize(fileName, Normalizer.Form.NFKC) else fileName
        return when (layout) {
            DirLayout.CATEGORY -> "$group/${category.label}"
            DirLayout.UPLOADER -> "$group/${pathSegment(uploader.ifBlank { "未知上传者" }, "未知上传者")}"
            DirLayout.MONTH -> "$group/${monthOf(uploadTimeSec)}"
            DirLayout.YEAR -> "$group/${yearOf(uploadTimeSec)}"
            // v1.7.8：按年份 + 类型（<yyyy>/<类型>，上传时间缺失用「未知时间」）
            DirLayout.YEAR_TYPE -> "$group/${yearOf(uploadTimeSec)}/${pathSegment(category.label, "其他")}"
            DirLayout.WEEK -> "$group/${weekOf(uploadTimeSec)}"
            DirLayout.WEEKDAY -> "$group/${weekdayOf(uploadTimeSec)}"
            DirLayout.EXT -> {
                val ext = FileClassifier.extensionOf(effName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${pathSegment(ext, "无后缀")}"
            }
            DirLayout.SIZE -> "$group/${sizeBucket(sizeBytes)}"
            DirLayout.TYPE_UPLOADER ->
                "$group/${pathSegment(category.label, "其他")}/${pathSegment(uploader.ifBlank { "未知上传者" }, "未知上传者")}"
            DirLayout.MONTH_TYPE ->
                "$group/${monthOf(uploadTimeSec)}/${pathSegment(category.label, "其他")}"
            DirLayout.UPLOADER_MONTH ->
                "$group/${pathSegment(uploader.ifBlank { "未知上传者" }, "未知上传者")}/${monthOf(uploadTimeSec)}"
            DirLayout.EXT_MONTH -> {
                val ext = FileClassifier.extensionOf(effName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${pathSegment(ext, "无后缀")}/${monthOf(uploadTimeSec)}"
            }
            // v1.7.5：按类型 + 扩展名（<类型>/<扩展名小写或 无后缀>；NFKC 时全角点/全角字母先归一）
            DirLayout.TYPE_EXT -> {
                val ext = FileClassifier.extensionOf(effName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${pathSegment(category.label, "其他")}/${pathSegment(ext, "无后缀")}"
            }
            // v1.7.10：按上传者 + 类型（<上传者>/<类型>，空上传者用「未知上传者」）
            DirLayout.UPLOADER_TYPE ->
                "$group/${pathSegment(uploader.ifBlank { "未知上传者" }, "未知上传者")}/${pathSegment(category.label, "其他")}"
            // v1.7.12：按上传者 + 年份（<上传者>/<yyyy>，空上传者用「未知上传者」、时间缺失用「未知时间」）
            DirLayout.UPLOADER_YEAR ->
                "$group/${pathSegment(uploader.ifBlank { "未知上传者" }, "未知上传者")}/${yearOf(uploadTimeSec)}"
            // v1.7.14：按上传者 + 扩展名两级目录（扩展名小写；无后缀放「无后缀」；空上传者「未知上传者」）
            DirLayout.UPLOADER_EXT -> {
                val ext = FileClassifier.extensionOf(effName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${pathSegment(uploader.ifBlank { "未知上传者" }, "未知上传者")}/${pathSegment(ext, "无后缀")}"
            }
            // v1.7.16：按年月 + 扩展名两级目录（<yyyy-MM>/<扩展名小写或 无后缀>，上传时间缺失用「未知时间」）
            DirLayout.MONTH_EXT -> {
                val ext = FileClassifier.extensionOf(effName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${monthOf(uploadTimeSec)}/${pathSegment(ext, "无后缀")}"
            }
            // v1.7.18：按大小档 + 扩展名两级目录（<大小档>/<扩展名小写或 无后缀>；NFKC 时全角点/全角字母先归一）
            DirLayout.SIZE_EXT -> {
                val ext = FileClassifier.extensionOf(effName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${sizeBucket(sizeBytes)}/${pathSegment(ext, "无后缀")}"
            }
            // v1.7.19：按年份 + 扩展名两级目录（<yyyy>/<扩展名小写或 无后缀>；上传时间缺失用「未知时间」）
            DirLayout.YEAR_EXT -> {
                val ext = FileClassifier.extensionOf(effName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${yearOf(uploadTimeSec)}/${pathSegment(ext, "无后缀")}"
            }
            // v1.7.21：按年份 + 月份 + 扩展名三级目录（<yyyy>/<yyyy-MM>/<扩展名小写或 无后缀>；时间缺失用「未知时间」）
            DirLayout.YEAR_MONTH_EXT -> {
                val ext = FileClassifier.extensionOf(effName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${yearOf(uploadTimeSec)}/${monthOf(uploadTimeSec)}/${pathSegment(ext, "无后缀")}"
            }
            // v1.7.23：按类型 + 年月两级目录（<类型>/<yyyy-MM>；上传时间缺失用「未知时间」）
            DirLayout.TYPE_MONTH ->
                "$group/${pathSegment(category.label, "其他")}/${monthOf(uploadTimeSec)}"
            // v1.7.24：按类型 + 大小档两级目录（<类型>/<大小档>；档位同 sizeBucket，负数按 0 算「小于1MB」）
            DirLayout.TYPE_SIZE ->
                "$group/${pathSegment(category.label, "其他")}/${sizeBucket(sizeBytes)}"
            // v1.7.25：按大小档 + 类型两级目录（<大小档>/<类型>）
            DirLayout.SIZE_TYPE ->
                "$group/${sizeBucket(sizeBytes)}/${pathSegment(category.label, "其他")}"
            // v1.7.27：按年月 + 大小档两级目录（<yyyy-MM>/<大小档>；上传时间缺失用「未知时间」）
            DirLayout.MONTH_SIZE ->
                "$group/${monthOf(uploadTimeSec)}/${sizeBucket(sizeBytes)}"
            // v1.7.29：按上传星期 + 类型两级目录（<周一~周日|未知时间>/<类型>）
            DirLayout.WEEKDAY_TYPE ->
                "$group/${weekdayOf(uploadTimeSec)}/${pathSegment(category.label, "其他")}"
            // v1.7.31：按上传者 + 星期两级目录（<上传者|未知上传者>/<周一~周日|未知时间>）
            DirLayout.UPLOADER_WEEKDAY ->
                "$group/${pathSegment(uploader.ifBlank { "未知上传者" }, "未知上传者")}/${weekdayOf(uploadTimeSec)}"
            // v1.7.33：按大小档 + 星期两级目录（<大小档>/<周一~周日|未知时间>；负数按 0 算）
            DirLayout.SIZE_WEEKDAY ->
                "$group/${sizeBucket(sizeBytes)}/${weekdayOf(uploadTimeSec)}"
            // v1.7.35：按扩展名 + 大小档两级目录（<扩展名小写或 无后缀>/<大小档>；NFKC 时全角点/全角字母先归一）
            DirLayout.EXT_SIZE -> {
                val ext = FileClassifier.extensionOf(effName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${pathSegment(ext, "无后缀")}/${sizeBucket(sizeBytes)}"
            }
            // v1.7.37：按类型 + 上传星期两级目录（<类型>/<周一~周日|未知时间>，北京时间）
            DirLayout.TYPE_WEEKDAY ->
                "$group/${pathSegment(category.label, "其他")}/${weekdayOf(uploadTimeSec)}"
            // v1.7.39：按扩展名 + 上传星期两级目录（<扩展名小写或 无后缀>/<周一~周日|未知时间>；NFKC 时全角点/全角字母先归一，北京时间）
            DirLayout.EXT_WEEKDAY -> {
                val ext = FileClassifier.extensionOf(effName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
                "$group/${pathSegment(ext, "无后缀")}/${weekdayOf(uploadTimeSec)}"
            }
            DirLayout.FLAT -> group
            DirLayout.TEMPLATE -> relativeDirTemplate(
                groupName, groupCode, category, uploader, uploadTimeSec, effName, sizeBytes, dirTemplate,
                downloadTimes, md5,
            )
        }
    }

    /**
     * 自定义保存目录模板（v1.3.4）：群目录下的相对目录（不含「群名_群号」那一层）。
     * 支持的占位符（全角大括号 ｛｝ 也认）：{群名} {群号} {分类}（{类型} 同义）{扩展名} {上传者} {年月} {日期} {大小} {大小档}
     * （v1.5.0 起新增 {星期} {下载次数} {MD5前8}；v1.7.3 新增 {年} {月} {日} {时}，其中 {月} {日} {时} 为两位补零，
     * {时} 按北京时间 UTC+8 0~23 点；时间缺失统一为「未知时间」；v1.7.12 新增 {大小} = 格式化后的文件大小，如 1.50 MB）。
     * 模板可以用 / 或 \ 分成多级目录；每一级都会清洗非法字符并丢掉空段 / . / ..，防止跳出保存目录。
     * 模板为空、或清洗后一级目录都不剩时，退回按类型目录（和默认行为一致）。
     */
    fun relativeDirTemplate(
        groupName: String,
        groupCode: Long,
        category: FileCategory,
        uploader: String = "",
        uploadTimeSec: Long = 0L,
        fileName: String = "",
        sizeBytes: Long = 0L,
        template: String = "",
        downloadTimes: Int = 0,
        md5: String = "",
    ): String {
        val group = groupDirName(groupName, groupCode)
        val fallback = "$group/${category.label}"
        val tpl = (template ?: "").trim()
            .replace('｛', '{').replace('｝', '}')
        if (tpl.isEmpty()) return fallback
        val ext = FileClassifier.extensionOf(fileName).lowercase(Locale.ROOT).ifEmpty { "无后缀" }
        // 占位符先各自清洗成单个路径片段（把 / \ .. 这些可能注入多级目录的字符换掉），再拼进模板。
        // v1.3.5 修复：用一次正则替换，占位符的值里就算带 "{群号}" 之类的字样也不会被二次展开。
        val resolved = TEMPLATE_TOKEN.replace(tpl) { m ->
            when (m.groupValues[1]) {
                "群名" -> pathSegment(groupName, "群")
                "群号" -> groupCode.coerceAtLeast(0L).toString()
                "分类", "类型" -> pathSegment(category.label, "其他")
                "扩展名" -> pathSegment(ext, "无后缀")
                "上传者" -> pathSegment(uploader.ifBlank { "未知上传者" }, "未知上传者")
                "年月" -> pathSegment(monthOf(uploadTimeSec), "未知时间")
                "日期" -> pathSegment(dateOf(uploadTimeSec), "未知时间")
                "月日" -> pathSegment(monthDayOf(uploadTimeSec), "未知时间")
                // v1.7.3：时间拆分占位符（{月}/{日} 两位补零；{时} 北京时间两位补零）
                "年" -> pathSegment(yearOf(uploadTimeSec), "未知时间")
                "月" -> pathSegment(monthNumOf(uploadTimeSec), "未知时间")
                "日" -> pathSegment(dayOf(uploadTimeSec), "未知时间")
                "时" -> pathSegment(hourOf(uploadTimeSec), "未知时间")
                "时分" -> pathSegment(hourMinuteOf(uploadTimeSec), "未知时间")
                "季度" -> pathSegment(quarterOf(uploadTimeSec), "未知时间")
                "周" -> pathSegment(weekOf(uploadTimeSec), "未知时间")
                "大小" -> pathSegment(size(sizeBytes), "0 B")
                "大小档" -> pathSegment(sizeBucket(sizeBytes), "其他")
                "星期" -> pathSegment(weekdayOf(uploadTimeSec), "未知时间")
                "下载次数" -> downloadTimes.coerceAtLeast(0).toString()
                "MD5前8", "md5前8" -> pathSegment(md5Prefix(md5), "无MD5")
                else -> m.value
            }
        }
        val segments = ArrayList<String>()
        for (raw in resolved.split('/', '\\')) {
            var seg = ILLEGAL.replace(raw.trim(), "_").trim('.', ' ')
            if (seg.isEmpty() || seg.all { it == '_' }) continue
            if (seg == "." || seg == "..") continue
            if (seg.length > 80) seg = cutSafe(seg, 80).trimEnd('.', ' ')
            if (seg.isEmpty() || seg.all { it == '_' }) continue
            segments.add(seg)
        }
        if (segments.isEmpty()) return fallback
        return group + "/" + segments.joinToString("/")
    }

    /** 文件大小档位（v1.3.2「按大小」目录结构用）：<1MB / 1-10MB / 10-100MB / ≥100MB；负数按 0 算。 */
    fun sizeBucket(sizeBytes: Long): String {
        val b = sizeBytes.coerceAtLeast(0L)
        val mb = 1024L * 1024L
        return when {
            b < mb -> "小于1MB"
            b < 10 * mb -> "1-10MB"
            b < 100 * mb -> "10-100MB"
            else -> "100MB以上"
        }
    }

    /**
     * 生成不重名的安全文件名（v1.3.3）：先用 [fileName] 清洗；如果 [relDir] 下的同名文件已经用过
     * （[used] 里存 `目录/文件小写名`），自动在扩展名前加 `(2)`、`(3)`……
     * 加序号前先按 120 字上限截断基名（<=12 位的扩展名保留），避免「已到 120 字的文件名 + (2)」撑破上限；
     * 重名判断仍忽略大小写。
     */
    fun uniqueFileName(rawName: String?, fallback: String, relDir: String, used: MutableSet<String>): String {
        fun keyOf(n: String): String = relDir + "/" + n.lowercase(Locale.ROOT)
        val name = fileName(rawName, fallback)
        if (used.add(keyOf(name))) return name
        val ext = FileClassifier.extensionOf(name)
        val keepExt = ext.isNotEmpty() && ext.length <= 12
        val base = if (keepExt) name.dropLast(ext.length + 1) else name
        val extPart = if (keepExt) ".$ext" else ""
        var i = 2
        while (true) {
            val suffix = "($i)"
            val maxBase = (120 - suffix.length - extPart.length).coerceAtLeast(1)
            val cut = if (base.length > maxBase) cutSafe(base, maxBase).trimEnd('.', ' ') else base
            val head = cut.ifEmpty { "file" }
            val candidate = head + suffix + extPart
            if (used.add(keyOf(candidate))) return candidate
            i++
        }
    }

    /**
     * 保存文件名前缀（v1.3.2）：把前缀加在原文件名前面，支持 `{群名}` 占位（全角 `｛群名｝` 也认）。
     * 前缀为空（或只有空白）时原样返回；非法字符/长度由调用方随后交给 [fileName] 清洗。
     */
    fun prefixedFileName(prefix: String, groupName: String, fileName: String): String {
        val p = prefix.trim()
        if (p.isEmpty()) return fileName
        val g = groupName.trim()
        val resolved = p.replace("{群名}", g).replace("｛群名｝", g)
        return if (resolved.isEmpty()) fileName else resolved + fileName
    }

    /** v1.4.0 保存文件名模板不认识的原样保留；v1.4.9 起支持 {分类}/{年月}/{大小档} 等；v1.5.0 起新增 {星期} {下载次数} {MD5前8}；v1.7.12 新增 {大小}。 */
    // v1.7.14：补零序号 {序号2} / {序号3} / {序号4}（2/3/4 位补零，长的放前面避免被 {序号} 截胡）
    private val NAME_TEMPLATE_TOKEN = Regex("\\{(原名|基名|扩展名|群名|群号|上传者|日期|月日|年|月|日|时|时分|季度|周|序号2|序号3|序号4|序号|分类|类型|年月|大小|大小档|星期|下载次数|MD5前8|md5前8)\\}")

    /**
     * 保存文件名模板（v1.4.0）：按模板给保存的文件重新起名，一次正则替换（占位符替换出来的文字不会被二次展开）。
     * 支持 {原名}（完整原名，含扩展名）、{基名}（去掉扩展名）、{扩展名}（小写、不含点）、{群名}、{群号}、
     * {上传者}（空 = 未知上传者）、{日期}（上传日期 yyyy-MM-dd；缺失 = 未知时间）、{序号}（从 1 开始）。
     * 模板里没写 {原名} 也没写 {扩展名} 时，自动在末尾补上原扩展名（避免下出来的文件没后缀打不开）。
     * v1.4.9 新增 {分类}（{类型} 同义；不传按「其他」）、{年月}（上传月份 yyyy-MM，缺失 = 未知时间）、
     * {大小档}（同目录结构的 小于1MB / 1-10MB / 10-100MB / 100MB以上）、
     * v1.7.12 新增 {大小}（格式化后的文件大小，如 1.50 MB / 0 B）。
     * v1.5.0 新增 {星期}（北京时间 周一~周日；缺失 = 未知时间）、{下载次数}（不传按 0）、
     * {MD5前8}（前 8 位小写；没有 MD5 = 无MD5）。
     * v1.7.2 修复：新增 [nfkc] 开关（和扫描的「全角转半角（NFKC）」保持一致）；开启时
     * {基名}/{扩展名} 按 NFKC 归一化后的名字提取，全角点「报告．ＰＤＦ」也能正确认出基名「报告」和扩展名「pdf」。
     * v1.7.3 新增 {年} {月} {日} {时}（{月}/{日}/{时} 两位补零，{时} 北京时间 0~23 点；时间缺失为「未知时间」）。
     * 模板为空 / 替换后为空 → 原样返回 [originalName]；非法字符与长度由调用方随后交给 [fileName] 清洗。
     */
    fun fileNameFromTemplate(
        template: String,
        originalName: String,
        groupName: String = "",
        groupCode: Long = 0L,
        uploader: String = "",
        uploadTimeSec: Long = 0L,
        index: Int = 1,
        category: FileCategory? = null,
        sizeBytes: Long = 0L,
        downloadTimes: Int = 0,
        md5: String = "",
        nfkc: Boolean = false,
    ): String {
        val tpl = template.trim().replace('｛', '{').replace('｝', '}')
        if (tpl.isEmpty()) return originalName
        val effName = if (nfkc) Normalizer.normalize(originalName, Normalizer.Form.NFKC) else originalName
        val ext = FileClassifier.extensionOf(effName)
        val base = if (ext.isNotEmpty()) effName.dropLast(ext.length + 1) else effName
        val values = mapOf(
            "原名" to originalName,
            "基名" to base,
            "扩展名" to ext,
            "群名" to groupName.trim(),
            "群号" to groupCode.coerceAtLeast(0L).toString(),
            "上传者" to uploader.trim().ifEmpty { "未知上传者" },
            "日期" to dateOf(uploadTimeSec),
            // v1.7.8：月日占位符（MM-dd，两位补零）
            "月日" to monthDayOf(uploadTimeSec),
            // v1.7.3：时间拆分占位符
            "年" to yearOf(uploadTimeSec),
            "月" to monthNumOf(uploadTimeSec),
            "日" to dayOf(uploadTimeSec),
            "时" to hourOf(uploadTimeSec),
            // v1.7.10：时分占位符（HH-mm，北京时间两位补零）
            "时分" to hourMinuteOf(uploadTimeSec),
            "季度" to quarterOf(uploadTimeSec),
            "周" to weekOf(uploadTimeSec),
            "序号" to index.coerceAtLeast(1).toString(),
            // v1.7.14：补零序号（{序号2} = 01，{序号3} = 001，{序号4} = 0001；超过位数原样输出）
            "序号2" to String.format(Locale.US, "%02d", index.coerceAtLeast(1)),
            "序号3" to String.format(Locale.US, "%03d", index.coerceAtLeast(1)),
            "序号4" to String.format(Locale.US, "%04d", index.coerceAtLeast(1)),
            "分类" to (category?.label ?: "其他"),
            "类型" to (category?.label ?: "其他"),
            "年月" to monthOf(uploadTimeSec),
            "大小" to size(sizeBytes),
            "大小档" to sizeBucket(sizeBytes),
            "星期" to weekdayOf(uploadTimeSec),
            "下载次数" to downloadTimes.coerceAtLeast(0).toString(),
            "MD5前8" to md5Prefix(md5),
            "md5前8" to md5Prefix(md5),
        )
        val resolved = NAME_TEMPLATE_TOKEN.replace(tpl) { m -> values[m.groupValues[1]] ?: m.value }
        if (resolved.isBlank()) return originalName
        val hasExtToken = tpl.contains("{原名}") || tpl.contains("{扩展名}")
        // v1.4.1 修复：模板里手写了扩展名（如 {序号}_{基名}.pdf）时不再自动补一遍，避免变成 xxx.pdf.pdf
        val alreadyHasExt = ext.isNotEmpty() && resolved.trimEnd().endsWith(".$ext", ignoreCase = true)
        return if (!hasExtToken && ext.isNotEmpty() && !alreadyHasExt) "$resolved.$ext" else resolved
    }

    /** v1.7.38：从 dateOf 文本里按完整年份拆出 年 / 月 / 日；日期未知或格式异常返回 null。 */
    private val DATE_PREFIX = Regex("^(\\d+)-(\\d{2})-(\\d{2})")
    private fun datePartsOf(uploadTimeSec: Long): List<String>? {
        val m = DATE_PREFIX.find(dateOf(uploadTimeSec)) ?: return null
        return listOf(m.groupValues[1], m.groupValues[2], m.groupValues[3])
    }

    /** v1.7.3：上传时间 → 年份（正常 4 位 yyyy；v1.7.38：年份超过 4 位时保留完整年份，不再截成前 4 位）；缺失/失败返回「未知时间」。 */
    fun yearOf(uploadTimeSec: Long): String {
        return datePartsOf(uploadTimeSec)?.get(0) ?: "未知时间"
    }

    /**
     * v1.7.34：上传时间 → 北京时间（UTC+8）4 位年份；缺失/失败返回「未知时间」。
     * 供按年交叉统计 CSV 和 [ScanConfig.beijingYear] / 上传年份统计同口径，避免手机时区不是东八区时跨年归错年。
     */
    fun beijingYearOf(uploadTimeSec: Long): String {
        if (uploadTimeSec <= 0L) return "未知时间"
        val y = ScanConfig.beijingYear(uploadTimeSec)
        return if (y > 0) y.toString() else "未知时间"
    }

    /**
     * v1.7.37：上传时间 → 北京时间（UTC+8）年月 yyyy-MM；缺失 / 超出可表示范围返回「未知时间」。
     * 供大小档 × 月份交叉统计 CSV 使用，和 year:/month: 筛选、上传月份统计的北京时间口径一致。
     */
    fun beijingMonthOf(uploadTimeSec: Long): String {
        if (uploadTimeSec <= 0L) return "未知时间"
        val y = ScanConfig.beijingYear(uploadTimeSec)
        val m = ScanConfig.beijingMonth(uploadTimeSec)
        return if (y > 0 && m in 1..12) String.format(Locale.US, "%04d-%02d", y, m) else "未知时间"
    }

    /** v1.7.3：上传时间 → 两位月份（01~12）；v1.7.38：按完整年份后解析，不再固定截下标 5..7；缺失/失败返回「未知时间」。 */
    fun monthNumOf(uploadTimeSec: Long): String {
        return datePartsOf(uploadTimeSec)?.get(1) ?: "未知时间"
    }

    /** v1.7.5：上传时间 → 季度 Q1~Q4（按本地时区上传月份，和 {月} 同一口径）；v1.7.38：按完整年份后的月份解析；缺失/失败返回「未知时间」。 */
    fun quarterOf(uploadTimeSec: Long): String {
        val month = datePartsOf(uploadTimeSec)?.get(1)?.toIntOrNull() ?: return "未知时间"
        if (month !in 1..12) return "未知时间"
        return "Q${(month - 1) / 3 + 1}"
    }

    /**
     * v1.7.34：上传时间 → 北京时间（UTC+8）季度 Q1~Q4；缺失/失败返回「未知时间」。
     * 供按季度交叉统计 CSV 和 [ScanConfig.beijingQuarter] / 上传季度统计 / 预览 `quarter:` 同口径，
     * 避免手机时区不是东八区时跨季度凌晨归错季度。
     */
    fun beijingQuarterOf(uploadTimeSec: Long): String {
        if (uploadTimeSec <= 0L) return "未知时间"
        val q = ScanConfig.beijingQuarter(uploadTimeSec)
        return if (q in 1..4) "Q$q" else "未知时间"
    }

    /** v1.7.3：上传时间 → 两位日期（01~31）；v1.7.38：按完整年份后解析，不再固定截下标 8..10；缺失/失败返回「未知时间」。 */
    fun dayOf(uploadTimeSec: Long): String {
        return datePartsOf(uploadTimeSec)?.get(2) ?: "未知时间"
    }

    /** v1.7.3：上传时间 → 两位小时（00~23，按北京时间 UTC+8）；缺失/失败返回「未知时间」。 */
    fun hourOf(uploadTimeSec: Long): String {
        if (uploadTimeSec <= 0L) return "未知时间"
        return runCatching { String.format(Locale.US, "%02d", ScanConfig.beijingHour(uploadTimeSec)) }.getOrDefault("未知时间")
    }

    /** 上传时间（秒）→ yyyy-MM；<=0 或无法格式化返回「未知时间」。 */
    fun monthOf(uploadTimeSec: Long): String {
        val d = safeDateOfSeconds(uploadTimeSec) ?: return "未知时间"
        return runCatching {
            SimpleDateFormat("yyyy-MM", Locale.US).format(d)
        }.getOrDefault("未知时间")
    }

    /**
     * 上传时间（秒）→ YYYY-Www（按上传周归档用，v1.4.2；v1.4.3 修复：年份用周纪年 YYYY 而不是日历年 yyyy）。
     * 之前用 yyyy + ww：跨年那一周（如 2026-12-31 与 2027-01-01）会分别落进 2026-W01 和 2027-W01，
     * 还会和当年 1 月初的 2026-W01 撞到同一个目录；改用 YYYY 后同一周始终归到同一个周纪年目录。
     * <=0 或无法格式化返回「未知时间」。
     */
    fun weekOf(uploadTimeSec: Long): String {
        val d = safeDateOfSeconds(uploadTimeSec) ?: return "未知时间"
        return runCatching {
            SimpleDateFormat("YYYY-'W'ww", Locale.US).format(d)
        }.getOrDefault("未知时间")
    }

    /** 上传时间（秒）→ 北京时间星期（周一~周日）；<=0 或无法计算返回「未知时间」（v1.5.0）。 */
    fun weekdayOf(uploadTimeSec: Long): String {
        if (uploadTimeSec <= 0L) return "未知时间"
        val wd = runCatching { ScanConfig.beijingWeekday(uploadTimeSec) }.getOrDefault(0)
        return if (wd in 1..7) arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[wd - 1] else "未知时间"
    }

    /** MD5 → 前 8 位小写；空 / 全是空白返回「无MD5」（v1.5.0）。 */
    fun md5Prefix(md5: String): String {
        val s = md5.trim().lowercase(Locale.ROOT)
        return if (s.isEmpty()) "无MD5" else s.take(8)
    }

    /** 上传时间（秒）→ yyyy-MM-dd；<=0 或无法格式化返回「未知时间」。 */
    fun dateOf(uploadTimeSec: Long): String {
        val d = safeDateOfSeconds(uploadTimeSec) ?: return "未知时间"
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d)
        }.getOrDefault("未知时间")
    }

    /** v1.7.8：上传时间（秒）→ 月日 MM-dd（两位补零，如 01-07）；v1.7.38：按完整年份后解析，不再固定截下标 5..10；缺失/失败返回「未知时间」。 */
    fun monthDayOf(uploadTimeSec: Long): String {
        val p = datePartsOf(uploadTimeSec) ?: return "未知时间"
        return p[1] + "-" + p[2]
    }

    /** v1.7.10：上传时间（秒）→ 时分 HH-mm（按北京时间 UTC+8，两位补零，如 09-05）；缺失/失败返回「未知时间」。 */
    fun hourMinuteOf(uploadTimeSec: Long): String {
        if (uploadTimeSec <= 0L) return "未知时间"
        return runCatching {
            // v1.7.36：用 floorMod 分段取日内秒，避免 +8h 溢出导致时间戳极大时算出错误时分
            val sec = (Math.floorMod(uploadTimeSec, 86400L) + 8L * 3600L) % 86400L
            String.format(Locale.US, "%02d-%02d", sec / 3600L, (sec % 3600L) / 60L)
        }.getOrDefault("未知时间")
    }

    /**
     * 解析日期字符串（严格 YYYY-MM-DD）→ 当天本地 00:00:00 的秒数；格式不对 / 空返回 null。
     * v1.3.4 上传日期区间过滤用。
     */
    fun dateStartSec(raw: String?): Long? {
        val s = (raw ?: "").trim()
        if (s.isEmpty()) return null
        if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(s)) return null
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val d = fmt.parse(s) ?: return null
            if (fmt.format(d) != s) return null
            d.time / 1000L
        }.getOrNull()
    }

    /** v1.3.5：把用户/接口传的日期整串校验后归一化；合法返回去空格后的 YYYY-MM-DD，不合法回空串（= 不限制）。 */
    fun strictDateOrEmpty(raw: String?): String {
        val s = raw?.trim().orEmpty()
        return if (s.isNotEmpty() && dateStartSec(s) != null) s else ""
    }

    /** 解析日期字符串 → 当天 23:59:59（本地）的秒数；格式不对 / 空返回 null。 */
    fun dateEndSec(raw: String?): Long? {
        val start = dateStartSec(raw) ?: return null
        return runCatching {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = start * 1000L
            cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
            cal.timeInMillis / 1000L - 1L
        }.getOrNull()
    }

    /**
     * v1.4.3：拼 MediaStore 的 RELATIVE_PATH（`Download/QQ群文件抓取器/<relDir>/`）。
     * Android 要求 RELATIVE_PATH 必须以 `/` 结尾；之前直接拼 `.../QQ群文件抓取器/<relDir>`，
     * 群目录/报告目录这类多级路径没有结尾斜杠（顶层文件反而因为 substringBeforeLast 恰好带斜杠），
     * 部分系统版本可能拒绝或放错目录。这里统一去掉多余斜杠并保证以 `/` 结尾。
     */
    fun mediaStoreRelativePath(relDir: String): String {
        val base = "Download/QQ群文件抓取器"
        val clean = relDir.trim().trim('/', '\\')
        return if (clean.isEmpty()) "$base/" else "$base/$clean/"
    }

    /**
     * 文本类文件（清单 CSV / 运行日志 TXT / HTML 报告）写到 MediaStore 时用的 MIME（v1.1.1 修复，v1.4.2 补 HTML）：
     * `.csv`（不分大小写）→ `text/csv`，`.html` / `.htm` → `text/html`，其余（`.txt` 日志等）→ `text/plain`。
     * 之前 writeText 的 MediaStore 分支固定写死 `text/csv`，导出的日志文件也被标成 CSV。
     */
    fun textMimeOf(fileName: String): String = when {
        fileName.endsWith(".csv", ignoreCase = true) -> "text/csv"
        fileName.endsWith(".html", ignoreCase = true) || fileName.endsWith(".htm", ignoreCase = true) -> "text/html"
        else -> "text/plain"
    }
}
