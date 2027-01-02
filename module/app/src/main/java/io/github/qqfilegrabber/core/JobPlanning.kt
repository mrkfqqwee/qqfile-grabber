package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/**
 * 下载顺序（v1.0.8；v1.3.0 新增按类型 / 按上传者；v1.3.2 新增按扩展名 / 按文件夹；
 * v1.3.4 新增文件名升序 / 降序 / 按群聊；v1.4.0 新增按下载次数 / 旧到新；v1.4.2 新增文件名自然序；
 * v1.4.6 新增按文件名长度升序 / 降序；v1.4.8 新增冷门优先（下载少优先）/ 文件名自然倒序；
 * v1.7.14 新增按群聊→旧到新；v1.7.16 新增按群聊→新到旧；v1.7.18 新增按上传者→新到旧；
 * v1.7.21 新增按扩展名→旧到新；v1.7.22 修复扩展名排序未跟随 NFKC 开关；v1.7.27 新增按上传者→旧到新；
 * v1.7.29 新增按类型→旧到新；v1.7.35 新增按类型→大到小；v1.7.37 新增按类型→小到大）。
 */
enum class SortMode(val key: String, val label: String) {
    DEFAULT("", "默认顺序"),
    SIZE_DESC("size_desc", "大到小"),
    SIZE_ASC("size_asc", "小到大"),
    TIME_DESC("time_desc", "新到旧"),
    TYPE("type", "按类型"),
    UPLOADER("uploader", "按上传者"),
    EXT("ext", "按扩展名"),
    PATH("path", "按文件夹"),
    NAME_ASC("name_asc", "文件名升序"),
    NAME_DESC("name_desc", "文件名降序"),
    GROUP("group", "按群聊"),
    DOWNLOAD_DESC("downloads_desc", "按下载次数"),
    TIME_ASC("time_asc", "旧到新"),
    NAME_NATURAL("name_natural", "自然排序"),
    NAME_LEN_ASC("name_len_asc", "名字短到长"),
    NAME_LEN_DESC("name_len_desc", "名字长到短"),
    // ---- v1.4.8 新增 ----
    DOWNLOAD_ASC("downloads_asc", "冷门优先"),
    NAME_NATURAL_DESC("name_natural_desc", "自然倒序"),
    // ---- v1.7.14 新增 ----
    GROUP_TIME_ASC("group_time_asc", "按群聊→旧到新"),
    // ---- v1.7.16 新增 ----
    GROUP_TIME_DESC("group_time_desc", "按群聊→新到旧"),
    // ---- v1.7.18 新增 ----
    UPLOADER_TIME_DESC("uploader_time_desc", "按上传者→新到旧"),
    // ---- v1.7.19 新增 ----
    EXT_TIME_DESC("ext_time_desc", "按扩展名→新到旧"),
    // ---- v1.7.21 新增 ----
    EXT_TIME_ASC("ext_time_asc", "按扩展名→旧到新"),
    // ---- v1.7.23 新增 ----
    TYPE_TIME_DESC("type_time_desc", "按类型→新到旧"),
    // ---- v1.7.24 新增 ----
    SIZE_TIME_DESC("size_time_desc", "按大小→新到旧"),
    // ---- v1.7.25 新增 ----
    SIZE_TIME_ASC("size_time_asc", "按大小→旧到新"),
    // ---- v1.7.27 新增 ----
    UPLOADER_TIME_ASC("uploader_time_asc", "按上传者→旧到新"),
    // ---- v1.7.29 新增 ----
    TYPE_TIME_ASC("type_time_asc", "按类型→旧到新"),
    // ---- v1.7.31 新增 ----
    WEEKDAY_TIME_ASC("weekday_time_asc", "按星期→旧到新"),
    // ---- v1.7.33 新增 ----
    WEEKDAY_TYPE_ASC("weekday_type_asc", "按星期→类型"),
    // ---- v1.7.35 新增 ----
    TYPE_SIZE_DESC("type_size_desc", "按类型→大到小"),
    // ---- v1.7.37 新增 ----
    TYPE_SIZE_ASC("type_size_asc", "按类型→小到大"),
    // ---- v1.7.39 新增 ----
    EXT_SIZE_DESC("ext_size_desc", "按扩展名→大到小");

    companion object {
        val KEYS: List<String> = values().map { it.key }

        fun fromKey(key: String?): SortMode = values().firstOrNull { it.key == key?.trim() } ?: DEFAULT

        fun labelOf(key: String?): String = fromKey(key).label
    }
}

/** 重复文件去重时的保留策略（v1.3.4）。 */
enum class DedupeKeep(val key: String, val label: String) {
    FIRST("first", "留第一个"),
    LARGEST("largest", "留最大的"),
    SMALLEST("smallest", "留最小的"),
    NEWEST("newest", "留最新的");

    companion object {
        val KEYS: List<String> = values().map { it.key }

        fun fromKey(key: String?): DedupeKeep = values().firstOrNull { it.key == key?.trim() } ?: FIRST

        fun labelOf(key: String?): String = fromKey(key).label
    }
}

/**
 * 下载计划（v1.0.8 新增）：命中列表 → 去重 → 排序 → 体积预算，纯逻辑可单测。
 */
object JobPlanner {

    /**
     * v1.7.22 修复：扩展名排序系列统一按 [nfkc] 开关取扩展名（开启时先全角转半角），
     * 和扫描筛选、目录结构、预览排序口径一致；空 / 无扩展名仍映射成 "\uFFFF" 排最后。
     */
    private fun sortExt(name: String, nfkc: Boolean): String {
        val n = if (nfkc) Normalizer.normalize(name, Normalizer.Form.NFKC) else name
        return FileClassifier.extensionOf(n).lowercase(Locale.ROOT).ifEmpty { "\uFFFF" }
    }

    /** 按选择的方式排序（不改原列表；并列时按文件名）。v1.7.22 新增 [nfkc]：扩展名排序跟随全半角归一化。 */
    fun sort(matches: List<MatchEntry>, mode: String, nfkc: Boolean = false): List<MatchEntry> = when (SortMode.fromKey(mode)) {
        SortMode.SIZE_DESC -> matches.sortedWith(compareByDescending<MatchEntry> { it.size }.thenBy { it.name })
        SortMode.SIZE_ASC -> matches.sortedWith(compareBy<MatchEntry> { it.size }.thenBy { it.name })
        SortMode.TIME_DESC -> matches.sortedWith(compareByDescending<MatchEntry> { it.uploadTimeSec }.thenBy { it.name })
        SortMode.TYPE -> matches.sortedWith(compareBy<MatchEntry> { it.category.ordinal }.thenBy { it.name })
        // 按上传者：名字忽略大小写升序，没上传者的排最后；同一上传者再按文件名
        SortMode.UPLOADER -> matches.sortedWith(
            compareBy<MatchEntry> { it.uploader.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                .thenBy { it.name },
        )
        // v1.3.2 按扩展名：扩展名升序（无后缀排最后），同后缀再按文件名
        SortMode.EXT -> matches.sortedWith(
            compareBy<MatchEntry> { sortExt(it.name, nfkc) }
                .thenBy { it.name },
        )
        // v1.3.2 按文件夹：所在目录路径忽略大小写升序（根目录 "" 排最前），同目录再按文件名
        SortMode.PATH -> matches.sortedWith(
            compareBy<MatchEntry> { it.folderPath.trim().lowercase(Locale.ROOT) }
                .thenBy { it.name },
        )
        // v1.3.4 文件名升序：忽略大小写，并列再按原名（稳定）
        SortMode.NAME_ASC -> matches.sortedWith(
            compareBy<MatchEntry> { it.name.lowercase(Locale.ROOT) }.thenBy { it.name },
        )
        // v1.3.4 文件名降序：忽略大小写
        SortMode.NAME_DESC -> matches.sortedWith(
            compareByDescending<MatchEntry> { it.name.lowercase(Locale.ROOT) }.thenBy { it.name },
        )
        // v1.3.4 按群聊：群名忽略大小写升序（没群名的排最后），同群按群号，再按文件名
        SortMode.GROUP -> matches.sortedWith(
            compareBy<MatchEntry> { it.groupName.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                .thenBy { it.groupCode }
                .thenBy { it.name },
        )
        // v1.4.0 按下载次数：下载次数多的排前面，并列按文件名
        SortMode.DOWNLOAD_DESC -> matches.sortedWith(
            compareByDescending<MatchEntry> { it.downloadTimes }.thenBy { it.name },
        )
        // v1.4.0 旧到新：上传时间升序，时间缺失（<=0）排最后；并列按文件名
        SortMode.TIME_ASC -> matches.sortedWith(
            compareBy<MatchEntry> { if (it.uploadTimeSec > 0L) it.uploadTimeSec else Long.MAX_VALUE }
                .thenBy { it.name },
        )
        // v1.4.2 文件名自然序：忽略大小写，连续数字按数值比较（2 < 10，第2课排在 第10课 前），并列按原名稳定
        SortMode.NAME_NATURAL -> matches.sortedWith { a, b ->
            val c = naturalCompare(a.name, b.name)
            if (c != 0) c else a.name.compareTo(b.name)
        }
        // v1.4.6 按文件名长度：按完整字符数（去首尾空白、码点计数，emoji 算 1 个字），同长度按文件名升序
        // v1.4.7 修复：同长度并列按文件名升序时忽略大小写（和 NAME_ASC 一致，B.pdf 不再排到 a.pdf 前面）
        SortMode.NAME_LEN_ASC -> matches.sortedWith(
            compareBy<MatchEntry> { nameLen(it) }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.name },
        )
        SortMode.NAME_LEN_DESC -> matches.sortedWith(
            compareByDescending<MatchEntry> { nameLen(it) }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.name },
        )
        // v1.4.8 冷门优先：下载次数少的排前面，并列按文件名
        SortMode.DOWNLOAD_ASC -> matches.sortedWith(
            compareBy<MatchEntry> { it.downloadTimes }.thenBy { it.name },
        )
        // v1.4.8 文件名自然倒序：自然序（2 < 10 → 倒序 第10课排在 第2课 前），并列按原名降序
        SortMode.NAME_NATURAL_DESC -> matches.sortedWith { a, b ->
            val c = naturalCompare(b.name, a.name)
            if (c != 0) c else b.name.compareTo(a.name)
        }
        // v1.7.14 按群聊→旧到新：群名忽略大小写升序（空群名最后）、同群按群号；群内上传时间升序（未知时间最后）；
        // 同时间按文件名忽略大小写，再按大小
        SortMode.GROUP_TIME_ASC -> matches.sortedWith(
            compareBy<MatchEntry> { it.groupName.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                .thenBy { it.groupCode }
                .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.16 按群聊→新到旧：群名忽略大小写升序（空群名最后）、同群按群号；群内上传时间降序（未知时间排最后）；
        // 同时间按文件名忽略大小写，再按大小
        SortMode.GROUP_TIME_DESC -> matches.sortedWith(
            compareBy<MatchEntry> { it.groupName.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                .thenBy { it.groupCode }
                .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.18 按上传者→新到旧：上传者忽略大小写升序（空上传者最后）；同一上传者内上传时间降序（未知时间最后）；
        // 同时间按文件名忽略大小写，再按大小
        SortMode.UPLOADER_TIME_DESC -> matches.sortedWith(
            compareBy<MatchEntry> { it.uploader.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.27 按上传者→旧到新：上传者忽略大小写升序（空上传者最后）；同一上传者内上传时间升序（未知时间最后）；
        // 同时间按文件名忽略大小写，再按大小
        SortMode.UPLOADER_TIME_ASC -> matches.sortedWith(
            compareBy<MatchEntry> { it.uploader.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.19 按扩展名→新到旧：扩展名忽略大小写升序（无后缀最后）；同扩展名内上传时间降序（未知时间最后）；
        // 同时间按文件名忽略大小写，再按大小
        SortMode.EXT_TIME_DESC -> matches.sortedWith(
            compareBy<MatchEntry> { sortExt(it.name, nfkc) }
                .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.21 按扩展名→旧到新：扩展名忽略大小写升序（无后缀最后）；同扩展名内上传时间升序（未知时间最后）；
        // 同时间按文件名忽略大小写，再按大小
        SortMode.EXT_TIME_ASC -> matches.sortedWith(
            compareBy<MatchEntry> { sortExt(it.name, nfkc) }
                .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.23 按类型→新到旧：类型顺序（文档→图片→视频→音频→压缩包→安装包→其他）；
        // 同类型内上传时间降序（未知时间最后）；同时间按文件名忽略大小写，再按大小
        SortMode.TYPE_TIME_DESC -> matches.sortedWith(
            compareBy<MatchEntry> { it.category.ordinal }
                .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.29 按类型→旧到新：类型顺序（文档→图片→视频→音频→压缩包→安装包→其他）；
        // 同类型内上传时间升序（未知时间最后）；同时间按文件名忽略大小写，再按大小
        SortMode.TYPE_TIME_ASC -> matches.sortedWith(
            compareBy<MatchEntry> { it.category.ordinal }
                .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.24 按大小→新到旧：文件大小降序（大的在前）；同大小内上传时间降序（未知时间最后）；
        // 同时间按文件名忽略大小写，再按大小（稳定收尾）
        SortMode.SIZE_TIME_DESC -> matches.sortedWith(
            compareByDescending<MatchEntry> { it.size }
                .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.25 按大小→旧到新：文件大小降序（大的在前）；同大小内上传时间升序（未知时间最后）；
        // 同时间按文件名忽略大小写，再按大小（稳定收尾）
        SortMode.SIZE_TIME_ASC -> matches.sortedWith(
            compareByDescending<MatchEntry> { it.size }
                .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.31 按星期→旧到新：北京时间周一→周日（未知时间最后）；同星期内上传时间升序（未知时间最后）；
        // 同时间按文件名忽略大小写，再按大小
        SortMode.WEEKDAY_TIME_ASC -> matches.sortedWith(
            compareBy<MatchEntry> {
                if (it.uploadTimeSec <= 0L) 8 else ScanConfig.beijingWeekday(it.uploadTimeSec).coerceIn(1, 7)
            }
                .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.33 按星期→类型：北京时间周一→周日（未知时间最后）；同星期内按类型枚举顺序；
        // 同类型按文件名忽略大小写，再按大小
        SortMode.WEEKDAY_TYPE_ASC -> matches.sortedWith(
            compareBy<MatchEntry> {
                if (it.uploadTimeSec <= 0L) 8 else ScanConfig.beijingWeekday(it.uploadTimeSec).coerceIn(1, 7)
            }
                .thenBy { it.category.ordinal }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.35 按类型→大到小：类型顺序（文档→图片→视频→音频→压缩包→安装包→其他）；
        // 同类型内大小降序；同大小内上传时间降序（未知时间最后）；再按文件名忽略大小写，再按大小
        SortMode.TYPE_SIZE_DESC -> matches.sortedWith(
            compareBy<MatchEntry> { it.category.ordinal }
                .thenByDescending { it.size }
                .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.37 按类型→小到大：类型顺序（文档→图片→视频→音频→压缩包→安装包→其他）；
        // 同类型内大小升序；同大小内上传时间降序（未知时间最后）；再按文件名忽略大小写，再按大小
        SortMode.TYPE_SIZE_ASC -> matches.sortedWith(
            compareBy<MatchEntry> { it.category.ordinal }
                .thenBy { it.size }
                .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        // v1.7.39 按扩展名→大到小：扩展名忽略大小写升序（无后缀排最后，NFKC 跟随开关）；
        // 同扩展名内大小降序；同大小内上传时间降序（未知时间最后）；再按文件名忽略大小写，再按大小
        SortMode.EXT_SIZE_DESC -> matches.sortedWith(
            compareBy<MatchEntry> { sortExt(it.name, nfkc) }
                .thenByDescending { it.size }
                .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.size },
        )
        SortMode.DEFAULT -> matches
    }

    /** 文件名完整字符数（v1.4.6）：去首尾空白后按码点计数，emoji 等代理对只算 1 个字。 */
    internal fun nameLen(m: MatchEntry): Int {
        val s = m.name.trim()
        return s.codePointCount(0, s.length)
    }

    /**
     * 自然序比较（v1.4.2）：忽略大小写；连续数字段按数值比较（去前导零后先比位数再比字典序），
     * 其它字符逐字符比较；数值相同（如 2 和 02）时位数少的排前，再按原字符比较。
     * 纯函数，供 [SortMode.NAME_NATURAL] 使用。
     */
    internal fun naturalCompare(a: String, b: String): Int {
        val x = a.lowercase(Locale.ROOT)
        val y = b.lowercase(Locale.ROOT)
        var i = 0
        var j = 0
        // v1.6.1 修复：数字段数值相等但前导零个数不同（如 2 vs 02）时，先记下差别继续比后面的字符，
        // 不能立刻返回，否则「第02a课」会被排到「第2z课」后面（a < z 被前导零长度盖掉）。
        // 只有整串其余部分都相等时，才用这个前导零数作为最后的并列裁决。
        var zeroPadDiff = 0
        while (i < x.length && j < y.length) {
            val cx = x[i]
            val cy = y[j]
            val dx = cx in '0'..'9'
            val dy = cy in '0'..'9'
            if (dx && dy) {
                var i2 = i
                while (i2 < x.length && x[i2] in '0'..'9') i2++
                var j2 = j
                while (j2 < y.length && y[j2] in '0'..'9') j2++
                val nx = x.substring(i, i2).trimStart('0')
                val ny = y.substring(j, j2).trimStart('0')
                if (nx.length != ny.length) return nx.length - ny.length
                if (nx != ny) return nx.compareTo(ny)
                val pad = (i2 - i) - (j2 - j)
                if (pad != 0 && zeroPadDiff == 0) zeroPadDiff = pad
                i = i2
                j = j2
            } else {
                if (cx != cy) return cx.compareTo(cy)
                i++
                j++
            }
        }
        if (i < x.length || j < y.length) return (x.length - i) - (y.length - j)
        return zeroPadDiff
    }

    /**
     * 只抓重复文件（v1.4.4）：仅保留「重复出现 ≥2 次」的条目，保持原顺序。
     * [byMd5] = false 按文件名（去首尾空白、忽略大小写）归组；= true 按 MD5（去首尾空白、忽略大小写）归组，
     * MD5 为空的条目不参与重复判定（不会因为一堆空 MD5 被当成重复）。
     */
    fun keepDuplicates(matches: List<MatchEntry>, byMd5: Boolean = false): List<MatchEntry> {
        if (matches.isEmpty()) return emptyList()
        fun keyOf(m: MatchEntry): String? = if (byMd5) {
            m.md5.trim().lowercase(Locale.ROOT).ifEmpty { null }
        } else {
            m.name.trim().lowercase(Locale.ROOT).ifEmpty { null }
        }
        val counts = HashMap<String, Int>()
        for (m in matches) {
            val k = keyOf(m) ?: continue
            counts[k] = (counts[k] ?: 0) + 1
        }
        return matches.filter { m ->
            val k = keyOf(m)
            k != null && (counts[k] ?: 0) >= 2
        }
    }

    /**
     * 按数量上限裁剪命中列表（v1.4.5）：用于「只抓重复文件」先过滤、再套「最多抓前 N 个 / 每群最多 N 个」。
     * [maxResults] 是所有群合计上限（<=0 不限）；[perGroupLimit] 是每个群各自上限（<=0 不限）；两个同时设都生效。
     * 保持原顺序；同一个群先按出现顺序数，超过每群上限的跳过，再继续看后面的群。
     */
    fun limitResults(matches: List<MatchEntry>, maxResults: Int, perGroupLimit: Int): List<MatchEntry> {
        val totalCap = maxResults.coerceAtLeast(0)
        val perCap = perGroupLimit.coerceAtLeast(0)
        if (totalCap == 0 && perCap == 0) return matches
        val counts = HashMap<Long, Int>()
        val out = ArrayList<MatchEntry>()
        for (m in matches) {
            if (totalCap > 0 && out.size >= totalCap) break
            if (perCap > 0) {
                val c = counts[m.groupCode] ?: 0
                if (c >= perCap) continue
                counts[m.groupCode] = c + 1
            }
            out.add(m)
        }
        return out
    }

    /**
     * 重复文件去重：有 MD5 按 MD5（忽略大小写）；没 MD5 按「文件名(忽略大小写)+大小」。
     * [keep] 决定同一组重复里保留哪一条（v1.3.4，见 [DedupeKeep]）：
     * - first（默认，老行为）：保留先出现的那一条；
     * - largest / smallest：保留体积最大 / 最小的（一样大保留先出现的）；
     * - newest：保留上传时间最新的（时间一样保留先出现的）。
     * v1.4.2 新增 [byNameOnly]：true 时按文件名（忽略大小写）归组，不看 MD5/大小，同名不同版本/大小也只留一条，
     * 保留哪条仍由 [keep] 决定；默认 false 保持老行为。
     * 输出位置固定按该重复组第一次出现的位置排，不受保留哪一条影响。
     */
    fun dedupe(matches: List<MatchEntry>, keep: String = DedupeKeep.FIRST.key, byNameOnly: Boolean = false): List<MatchEntry> {
        val mode = DedupeKeep.fromKey(keep)
        val order = ArrayList<String>(matches.size)
        val best = HashMap<String, MatchEntry>(matches.size)
        for (m in matches) {
            val key = if (byNameOnly) {
                "name:" + m.name.trim().lowercase(Locale.ROOT)
            } else if (m.md5.isNotBlank()) {
                "md5:" + m.md5.trim().lowercase(Locale.ROOT)
            } else {
                // v1.4.9 修复：无 MD5 按「文件名+大小」去重时也 trim 文件名，和按文件名去重 / 重复统计口径一致；
                // 否则「 report.pdf」和「report.pdf 」这种只差首尾空格的同名同大小文件会被当成两个文件
                "ns:" + m.name.trim().lowercase(Locale.ROOT) + "|" + m.size
            }
            val cur = best[key]
            if (cur == null) {
                best[key] = m
                order.add(key)
            } else if (betterBy(m, cur, mode)) {
                best[key] = m
            }
        }
        return order.map { best.getValue(it) }
    }

    private fun betterBy(candidate: MatchEntry, current: MatchEntry, mode: DedupeKeep): Boolean = when (mode) {
        DedupeKeep.FIRST -> false
        DedupeKeep.LARGEST -> candidate.size > current.size
        DedupeKeep.SMALLEST -> candidate.size < current.size
        DedupeKeep.NEWEST -> candidate.uploadTimeSec > current.uploadTimeSec
    }

    /**
     * 单次下载体积预算：按顺序累加，装不下的那一个跳过、继续试后面的（maxBytes <= 0 = 不限）。
     * 例：预算 100，顺序 [80, 30, 10] → 取 [80, 10]（30 装不下跳过）。
     *
     * [isAlready] 为 true 的任务（本地已有、下载时会被「跳过已下载」直接跳过）原样保留且**不占预算**
     * （v1.0.9 修复：之前已下载过的文件也被算进预算，会把真正要下的文件挤出预算）。
     */
    fun applyBudget(
        tasks: List<DownloadTask>,
        maxBytes: Long,
        isAlready: (DownloadTask) -> Boolean = { false },
    ): List<DownloadTask> {
        if (maxBytes <= 0L) return tasks
        var sum = 0L
        val out = ArrayList<DownloadTask>()
        for (t in tasks) {
            if (isAlready(t)) {
                out.add(t)
                continue
            }
            val sz = t.match.size.coerceAtLeast(0L)
            if (sum + sz > maxBytes) continue
            out.add(t)
            sum += sz
        }
        return out
    }

    /**
     * 每群体积上限（v1.4.0）：按下载顺序累加每个群自己的字节数，某群超过上限后装不下的跳过、继续试后面的；
     * [isAlready] 为 true 的任务（本地已有会直接跳过）原样保留且不占该群预算；maxBytesPerGroup <= 0 = 不限。
     */
    fun applyGroupBudget(
        tasks: List<DownloadTask>,
        maxBytesPerGroup: Long,
        isAlready: (DownloadTask) -> Boolean = { false },
    ): List<DownloadTask> {
        if (maxBytesPerGroup <= 0L) return tasks
        val used = HashMap<Long, Long>()
        val out = ArrayList<DownloadTask>(tasks.size)
        for (t in tasks) {
            if (isAlready(t)) {
                out.add(t)
                continue
            }
            val g = t.match.groupCode
            val sz = t.match.size.coerceAtLeast(0L)
            val cur = used[g] ?: 0L
            if (cur + sz > maxBytesPerGroup) continue
            used[g] = cur + sz
            out.add(t)
        }
        return out
    }

    /**
     * 真正需要写盘的字节数（v1.2.1）：下载前空间检查用。
     * [isAlready] 为 true 的任务（本地已有、下载队列会直接跳过）不占新空间，不能算进去；
     * 否则「已经下过大半再重抓一遍」时，会把跳过的部分也算成需要的空间，误报「存储空间不足」。
     */
    fun downloadBytes(tasks: List<DownloadTask>, isAlready: (DownloadTask) -> Boolean = { false }): Long {
        var sum = 0L
        for (t in tasks) {
            if (isAlready(t)) continue
            sum += t.match.size.coerceAtLeast(0L)
        }
        return sum
    }

    /**
     * 重试失败项（v1.1.0）：从上次下载任务里挑出「现在本地还没有」的任务（= 上次没下成功的：失败 / 取消没下完）。
     * [isDone] 为 true 表示文件已经在本地（已完成或被跳过）。保持原任务顺序。
     */
    fun retryPending(tasks: List<DownloadTask>, isDone: (DownloadTask) -> Boolean): List<DownloadTask> =
        tasks.filter { !isDone(it) }

    /**
     * 重试失败项（v1.3.3）：[failedIds] 是上一次下载快照里失败项的 fileId 集合。
     * 这些文件哪怕旧文件还在盘上（开了「强制重新下载」覆盖失败时很常见）也必须重试；
     * 其余任务按 [isDone] 判断是否已经在本地（已完成/跳过）。保持原任务顺序。
     */
    fun retryPending(
        tasks: List<DownloadTask>,
        failedIds: Set<String>,
        isDone: (DownloadTask) -> Boolean,
    ): List<DownloadTask> =
        tasks.filter { it.match.fileId in failedIds || !isDone(it) }

    /**
     * v1.7.2 修复：自动重试轮次只按本轮全量失败明细 [failures] 挑任务。
     * 之前用 sink.exists 判断：开「强制重新下载」时 sink 是 ForceRedownloadSink，exists 恒 false，
     * 会把本轮已经下载成功的任务也当成没下成，再下一遍（done / bytesDone 翻倍）。
     * 保持原任务顺序；失败明细为空返回空列表。
     */
    fun retryFailedInRound(tasks: List<DownloadTask>, failures: List<DownloadFailure>): List<DownloadTask> {
        if (failures.isEmpty()) return emptyList()
        val failedIds = failures.mapTo(HashSet()) { it.fileId }
        return tasks.filter { it.match.fileId in failedIds }
    }
}
