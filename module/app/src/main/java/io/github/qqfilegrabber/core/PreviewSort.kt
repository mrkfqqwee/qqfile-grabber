package io.github.qqfilegrabber.core

import java.text.Normalizer
import java.util.Locale

/**
 * 命中预览排序（v1.5.0；v1.6.0 新增自然顺序；v1.7.0 新增按上传者 / 下载最多；
 * v1.7.1 新增旧到新 / 冷门优先；v1.7.3 新增按扩展名 / 按文件夹 / 按群聊；
 * v1.7.5 新增名字短→长；v1.7.7 新增名字长→短 / 按类型；v1.7.18 新增按上传者→新到旧；v1.7.19 新增按扩展名→新到旧；v1.7.23 新增按类型→新到旧；v1.7.24 新增按大小→新到旧；v1.7.25 新增按大小→旧到新；v1.7.27 新增按上传者→旧到新；v1.7.29 新增按类型→旧到新；v1.7.31 新增按星期→旧到新；v1.7.33 新增按星期→类型；v1.7.35 新增按类型→大到小；v1.7.37 新增按类型→小到大）：
 * 只改「命中文件预览」列表的展示顺序，不改扫描结果和下载顺序。
 * 空 / 不认识的 key 一律按默认（扫描原顺序）。
 */
object PreviewSort {
    const val DEFAULT = "default"
    const val SIZE_DESC = "size_desc"
    const val SIZE_ASC = "size_asc"
    const val TIME_DESC = "time_desc"
    const val NAME_ASC = "name_asc"
    const val NATURAL_ASC = "natural_asc"
    const val UPLOADER_ASC = "uploader_asc"
    const val DOWNLOADS_DESC = "downloads_desc"
    const val TIME_ASC = "time_asc"
    const val DOWNLOADS_ASC = "downloads_asc"
    const val EXT_ASC = "ext_asc"
    const val PATH_ASC = "path_asc"
    const val GROUP_ASC = "group_asc"
    const val NAME_LEN_ASC = "name_len_asc"
    // v1.7.7
    const val NAME_LEN_DESC = "name_len_desc"
    const val CATEGORY_ASC = "category_asc"
    // v1.7.8
    const val GROUP_TIME_DESC = "group_time_desc"
    // v1.7.10
    const val NAME_DESC = "name_desc"
    // v1.7.12
    const val GROUP_TIME_ASC = "group_time_asc"
    // v1.7.18
    const val UPLOADER_TIME_DESC = "uploader_time_desc"
    // v1.7.19
    const val EXT_TIME_DESC = "ext_time_desc"
    // v1.7.21
    const val EXT_TIME_ASC = "ext_time_asc"
    // v1.7.23
    const val TYPE_TIME_DESC = "type_time_desc"
    // v1.7.24
    const val SIZE_TIME_DESC = "size_time_desc"
    // v1.7.25
    const val SIZE_TIME_ASC = "size_time_asc"
    // v1.7.27
    const val UPLOADER_TIME_ASC = "uploader_time_asc"
    // v1.7.29
    const val TYPE_TIME_ASC = "type_time_asc"
    // v1.7.31
    const val WEEKDAY_TIME_ASC = "weekday_time_asc"
    // v1.7.33
    const val WEEKDAY_TYPE_ASC = "weekday_type_asc"
    // v1.7.35
    const val TYPE_SIZE_DESC = "type_size_desc"
    // v1.7.37
    const val TYPE_SIZE_ASC = "type_size_asc"
    // v1.7.39
    const val EXT_SIZE_DESC = "ext_size_desc"

    data class Option(val key: String, val label: String)

    val OPTIONS: List<Option> = listOf(
        Option(DEFAULT, "默认顺序"),
        Option(SIZE_DESC, "大到小"),
        Option(SIZE_ASC, "小到大"),
        Option(TIME_DESC, "新到旧"),
        Option(NAME_ASC, "按名字"),
        Option(NATURAL_ASC, "自然顺序"),
        Option(UPLOADER_ASC, "按上传者"),
        Option(DOWNLOADS_DESC, "下载最多"),
        // v1.7.1
        Option(TIME_ASC, "旧到新"),
        Option(DOWNLOADS_ASC, "冷门优先"),
        // v1.7.3
        Option(EXT_ASC, "按扩展名"),
        Option(PATH_ASC, "按文件夹"),
        Option(GROUP_ASC, "按群聊"),
        // v1.7.5
        Option(NAME_LEN_ASC, "名字短→长"),
        // v1.7.7
        Option(NAME_LEN_DESC, "名字长→短"),
        Option(CATEGORY_ASC, "按类型"),
        // v1.7.8
        Option(GROUP_TIME_DESC, "按群聊→新到旧"),
        // v1.7.10
        Option(NAME_DESC, "按名字倒序"),
        // v1.7.12
        Option(GROUP_TIME_ASC, "按群聊→旧到新"),
        // v1.7.18
        Option(UPLOADER_TIME_DESC, "按上传者→新到旧"),
        // v1.7.19
        Option(EXT_TIME_DESC, "按扩展名→新到旧"),
        // v1.7.21
        Option(EXT_TIME_ASC, "按扩展名→旧到新"),
        // v1.7.23
        Option(TYPE_TIME_DESC, "按类型→新到旧"),
        // v1.7.24
        Option(SIZE_TIME_DESC, "按大小→新到旧"),
        // v1.7.25
        Option(SIZE_TIME_ASC, "按大小→旧到新"),
        // v1.7.27
        Option(UPLOADER_TIME_ASC, "按上传者→旧到新"),
        // v1.7.29
        Option(TYPE_TIME_ASC, "按类型→旧到新"),
        // v1.7.31
        Option(WEEKDAY_TIME_ASC, "按星期→旧到新"),
        // v1.7.33
        Option(WEEKDAY_TYPE_ASC, "按星期→类型"),
        // v1.7.35
        Option(TYPE_SIZE_DESC, "按类型→大到小"),
        // v1.7.37
        Option(TYPE_SIZE_ASC, "按类型→小到大"),
        // v1.7.39
        Option(EXT_SIZE_DESC, "按扩展名→大到小"),
    )

    fun fromKey(raw: String?): Option {
        val k = raw?.trim()?.lowercase(Locale.ROOT) ?: ""
        return OPTIONS.firstOrNull { it.key == k } ?: OPTIONS[0]
    }

    fun keyOf(raw: String?): String = fromKey(raw).key

    /**
     * v1.7.4 修复：新增 [nfkc] 开关（和扫描的「全角转半角（NFKC）」保持一致）；
     * 开启时「按扩展名」先把文件名做 NFKC 归一化再取扩展名，全角点「报告．ＰＤＦ」也能按 pdf 参与排序，
     * 不再被当成无后缀排到最后（和 v1.7.1 的目录/统计口径一致）。
     */
    fun sort(matches: List<MatchEntry>, key: String?, nfkc: Boolean = false): List<MatchEntry> {
        return when (fromKey(key).key) {
            SIZE_DESC -> matches.sortedWith(
                compareByDescending<MatchEntry> { it.size }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
            SIZE_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.size }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
            TIME_DESC -> matches.sortedWith(
                compareByDescending<MatchEntry> { it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
            NAME_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.10：按名字倒序（忽略大小写降序；同名按大小升序）
            NAME_DESC -> matches.sortedWith(
                compareByDescending<MatchEntry> { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.6.0：自然顺序（第2课排在 第10课 前；数字段按数值比较，忽略大小写；同名按大小）
            NATURAL_ASC -> matches.sortedWith(Comparator { a, b ->
                val c = JobPlanner.naturalCompare(a.name, b.name)
                if (c != 0) c else a.size.compareTo(b.size)
            })
            // v1.7.0：按上传者（忽略大小写升序；空上传者排最后，同上传者按名字忽略大小写、再按大小）
            // v1.7.1 修复：上传者先 trim 再比较，和下载排序 SortMode.UPLOADER / 上传者统计口径一致；
            // 之前「 张三」和「张三」会被当成两个不同上传者，带空格的还排到前面
            UPLOADER_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.uploader.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.18：按上传者→新到旧（上传者忽略大小写升序、空上传者最后；同一上传者内上传时间降序、未知时间最后；
            // 同时间按名字忽略大小写、再按大小）
            UPLOADER_TIME_DESC -> matches.sortedWith(
                compareBy<MatchEntry> { it.uploader.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                    .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.27：按上传者→旧到新（上传者忽略大小写升序、空上传者最后；同一上传者内上传时间升序、未知时间最后；
            // 同时间按名字忽略大小写、再按大小）
            UPLOADER_TIME_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.uploader.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                    .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.0：下载最多（群文件条目下载次数从多到少；同次数按名字忽略大小写、再按大小）
            DOWNLOADS_DESC -> matches.sortedWith(
                compareByDescending<MatchEntry> { it.downloadTimes }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.1：旧到新（上传时间升序；未知时间排最后，同一时间按名字忽略大小写、再按大小）
            TIME_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.1：冷门优先（下载次数少到多；同次数按名字忽略大小写、再按大小）
            DOWNLOADS_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.downloadTimes }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.3：按扩展名（小写升序，无后缀排最后；同扩展名按名字忽略大小写、再按大小）
            EXT_ASC -> matches.sortedWith(
                compareBy<MatchEntry> {
                    val n = if (nfkc) Normalizer.normalize(it.name, Normalizer.Form.NFKC) else it.name
                    FileClassifier.extensionOf(n).lowercase(Locale.ROOT).ifEmpty { "\uFFFF" }
                }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.19：按扩展名→新到旧（扩展名小写升序、无后缀最后；同扩展名内上传时间降序、未知时间最后；
            // 同时间按名字忽略大小写、再按大小；NFKC 开关对扩展名和 EXT_ASC 同口径）
            EXT_TIME_DESC -> matches.sortedWith(
                compareBy<MatchEntry> {
                    val n = if (nfkc) Normalizer.normalize(it.name, Normalizer.Form.NFKC) else it.name
                    FileClassifier.extensionOf(n).lowercase(Locale.ROOT).ifEmpty { "\uFFFF" }
                }
                    .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.21：按扩展名→旧到新（扩展名小写升序、无后缀最后；同扩展名内上传时间升序、未知时间最后；
            // 同时间按名字忽略大小写、再按大小；NFKC 开关对扩展名和 EXT_ASC 同口径）
            EXT_TIME_ASC -> matches.sortedWith(
                compareBy<MatchEntry> {
                    val n = if (nfkc) Normalizer.normalize(it.name, Normalizer.Form.NFKC) else it.name
                    FileClassifier.extensionOf(n).lowercase(Locale.ROOT).ifEmpty { "\uFFFF" }
                }
                    .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.3：按文件夹（所在文件夹路径忽略大小写升序，根目录 "" 排最前；同目录按名字、再按大小）
            PATH_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.folderPath.trim().lowercase(Locale.ROOT) }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.3：按群聊（群名忽略大小写升序，空群名排最后；同群按群号、再按名字、大小）
            GROUP_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.groupName.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                    .thenBy { it.groupCode }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.5：名字短→长（按文件名的码点数升序，去首尾空白；同长度按去空白后的名字忽略大小写、再按大小）
            // v1.7.6 修复：同长度比较也用 trim 后的名字，和长度口径一致（之前会按原始前导空格排）
            NAME_LEN_ASC -> matches.sortedWith(
                compareBy<MatchEntry> {
                    val n = it.name.trim()
                    n.codePointCount(0, n.length)
                }
                    .thenBy { it.name.trim().lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.7：名字长→短（按文件名的码点数降序，去首尾空白；同长度按去空白后的名字忽略大小写、再按大小）
            NAME_LEN_DESC -> matches.sortedWith(
                compareByDescending<MatchEntry> {
                    val n = it.name.trim()
                    n.codePointCount(0, n.length)
                }
                    .thenBy { it.name.trim().lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.7：按类型（按类型标签升序；同类型按名字忽略大小写、再按大小）
            CATEGORY_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.category.label.lowercase(Locale.ROOT) }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.23：按类型→新到旧（类型顺序同下载排序：文档→图片→视频→音频→压缩包→安装包→其他；
            // 同类型内上传时间降序、未知时间最后；同时间按名字忽略大小写、再按大小）
            TYPE_TIME_DESC -> matches.sortedWith(
                compareBy<MatchEntry> { it.category.ordinal }
                    .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.29：按类型→旧到新（类型顺序同下载排序：文档→图片→视频→音频→压缩包→安装包→其他；
            // 同类型内上传时间升序、未知时间最后；同时间按名字忽略大小写、再按大小）
            TYPE_TIME_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.category.ordinal }
                    .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.31：按星期→旧到新（北京时间周一→周日、未知时间最后；同星期内上传时间升序、未知时间最后；
            // 同时间按名字忽略大小写、再按大小）
            WEEKDAY_TIME_ASC -> matches.sortedWith(
                compareBy<MatchEntry> {
                    if (it.uploadTimeSec <= 0L) 8 else ScanConfig.beijingWeekday(it.uploadTimeSec).coerceIn(1, 7)
                }
                    .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.33：按星期→类型（北京时间周一→周日、未知时间最后；同星期内按类型枚举顺序；
            // 同类型按名字忽略大小写、再按大小）
            WEEKDAY_TYPE_ASC -> matches.sortedWith(
                compareBy<MatchEntry> {
                    if (it.uploadTimeSec <= 0L) 8 else ScanConfig.beijingWeekday(it.uploadTimeSec).coerceIn(1, 7)
                }
                    .thenBy { it.category.ordinal }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.35：按类型→大到小（类型枚举顺序 文档→图片→视频→音频→压缩包→安装包→其他；
            // 同类型内大小降序；同大小内上传时间降序、未知时间最后；再按名字忽略大小写、大小）
            TYPE_SIZE_DESC -> matches.sortedWith(
                compareBy<MatchEntry> { it.category.ordinal }
                    .thenByDescending { it.size }
                    .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.37：按类型→小到大（类型枚举顺序 文档→图片→视频→音频→压缩包→安装包→其他；
            // 同类型内大小升序；同大小内上传时间降序、未知时间最后；再按名字忽略大小写、大小）
            TYPE_SIZE_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.category.ordinal }
                    .thenBy { it.size }
                    .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.39：按扩展名→大到小（扩展名小写升序、无后缀最后；同扩展名内大小降序；
            // 同大小内上传时间降序、未知时间最后；再按名字忽略大小写、大小；NFKC 对扩展名和 EXT_ASC 同口径）
            EXT_SIZE_DESC -> matches.sortedWith(
                compareBy<MatchEntry> {
                    val n = if (nfkc) Normalizer.normalize(it.name, Normalizer.Form.NFKC) else it.name
                    FileClassifier.extensionOf(n).lowercase(Locale.ROOT).ifEmpty { "\uFFFF" }
                }
                    .thenByDescending { it.size }
                    .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.24：按大小→新到旧（大小降序；同大小内上传时间降序未知最后；再按名字忽略大小写、大小）
            SIZE_TIME_DESC -> matches.sortedWith(
                compareByDescending<MatchEntry> { it.size }
                    .thenByDescending { if (it.uploadTimeSec <= 0L) Long.MIN_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.25：按大小→旧到新（大小降序；同大小内上传时间升序未知最后；再按名字忽略大小写、大小）
            SIZE_TIME_ASC -> matches.sortedWith(
                compareByDescending<MatchEntry> { it.size }
                    .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.8：按群聊→新到旧（群名空排最后、按群号，再按上传时间降序；同时间按名字、再按大小）
            GROUP_TIME_DESC -> matches.sortedWith(
                compareBy<MatchEntry> { it.groupName.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                    .thenBy { it.groupCode }
                    .thenByDescending { it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            // v1.7.12：按群聊→旧到新（群名空排最后、按群号，再按上传时间升序、未知时间排最后；同时间按名字、再按大小）
            GROUP_TIME_ASC -> matches.sortedWith(
                compareBy<MatchEntry> { it.groupName.trim().lowercase(Locale.ROOT).ifEmpty { "\uFFFF" } }
                    .thenBy { it.groupCode }
                    .thenBy { if (it.uploadTimeSec <= 0L) Long.MAX_VALUE else it.uploadTimeSec }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.size },
            )
            else -> matches
        }
    }
}
