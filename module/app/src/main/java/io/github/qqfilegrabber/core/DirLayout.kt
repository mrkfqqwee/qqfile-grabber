package io.github.qqfilegrabber.core

/**
 * 保存目录结构（v1.1.0）：下载的文件在「群名_群号」目录下面怎么归档。
 * - [CATEGORY] 按类型（文档/图片/视频…），默认，和 v1.0.9 及之前一样
 * - [UPLOADER] 按上传者名字
 * - [MONTH] 按上传年月（yyyy-MM）
 * - [YEAR] 按上传年份（v1.7.7；yyyy，如 2027，上传时间缺失放「未知时间」）
 * - [YEAR_TYPE] 按年份 + 类型两级目录（v1.7.8；<yyyy>/<类型>，上传时间缺失用「未知时间」）
 * - [WEEK] 按上传周（v1.4.2；v1.4.3 改用周纪年 YYYY-Www，如 2027-W01，上传时间缺失放「未知时间」）
 * - [WEEKDAY] 按上传星期（v1.7.1；北京时间 周一~周日，上传时间缺失放「未知时间」）
 * - [EXT] 按扩展名（v1.3.0；小写，如 pdf / apk，无后缀放「无后缀」）
 * - [SIZE] 按大小分档（v1.3.2；小于1MB / 1-10MB / 10-100MB / 100MB以上）
 * - [TYPE_UPLOADER] 按类型 + 上传者两级目录（v1.5.0；<类型>/<上传者>）
 * - [MONTH_TYPE] 按年月 + 类型两级目录（v1.6.0；<yyyy-MM>/<类型>，上传时间缺失用「未知时间」）
 * - [UPLOADER_MONTH] 按上传者 + 年月两级目录（v1.7.0；<上传者>/<yyyy-MM>，空上传者用「未知上传者」、时间缺失用「未知时间」）
 * - [EXT_MONTH] 按扩展名 + 年月两级目录（v1.7.3；<扩展名小写或 无后缀>/<yyyy-MM>，时间缺失用「未知时间」）
 * - [TYPE_EXT] 按类型 + 扩展名两级目录（v1.7.5；<类型>/<扩展名小写或 无后缀>，NFKC 开启时全角点/全角字母先归一）
 * - [UPLOADER_TYPE] 按上传者 + 类型两级目录（v1.7.10；<上传者>/<类型>，空上传者用「未知上传者」）
 * - [UPLOADER_YEAR] 按上传者 + 年份两级目录（v1.7.12；<上传者>/<yyyy>，空上传者用「未知上传者」、时间缺失用「未知时间」）
 * - [UPLOADER_EXT] 按上传者 + 扩展名两级目录（v1.7.14；<上传者>/<扩展名小写或 无后缀>，空上传者用「未知上传者」）
 * - [MONTH_EXT] 按年月 + 扩展名两级目录（v1.7.16；<yyyy-MM>/<扩展名小写或 无后缀>，时间缺失用「未知时间」）
 * - [SIZE_EXT] 按大小档 + 扩展名两级目录（v1.7.18；<大小档>/<扩展名小写或 无后缀>）
 * - [YEAR_EXT] 按年份 + 扩展名两级目录（v1.7.19；<yyyy>/<扩展名小写或 无后缀>，时间缺失用「未知时间」）
 * - [TYPE_MONTH] 按类型 + 年月两级目录（v1.7.23；<类型>/<yyyy-MM>，上传时间缺失用「未知时间」）
 * - [TYPE_SIZE] 按类型 + 大小档两级目录（v1.7.24；<类型>/<小于1MB|1-10MB|10-100MB|100MB以上>）
 * - [SIZE_TYPE] 按大小档 + 类型两级目录（v1.7.25；<大小档>/<类型>）
 * - [MONTH_SIZE] 按年月 + 大小档两级目录（v1.7.27；<yyyy-MM>/<小于1MB|1-10MB|10-100MB|100MB以上>，上传时间缺失用「未知时间」）
 * - [WEEKDAY_TYPE] 按上传星期 + 类型两级目录（v1.7.29；<周一~周日|未知时间>/<类型>）
 * - [UPLOADER_WEEKDAY] 按上传者 + 上传星期两级目录（v1.7.31；<上传者|未知上传者>/<周一~周日|未知时间>）
 * - [SIZE_WEEKDAY] 按大小档 + 上传星期两级目录（v1.7.33；<小于1MB|1-10MB|10-100MB|100MB以上>/<周一~周日|未知时间>，负数大小按 0 算）
 * - [EXT_SIZE] 按扩展名 + 大小档两级目录（v1.7.35；<扩展名小写或 无后缀>/<小于1MB|1-10MB|10-100MB|100MB以上>，NFKC 开启时全角点/全角字母先归一，负数按 0 算）
 * - [TYPE_WEEKDAY] 按类型 + 上传星期两级目录（v1.7.37；<类型>/<周一~周日|未知时间>，北京时间）
 * - [EXT_WEEKDAY] 按扩展名 + 上传星期两级目录（v1.7.39；<扩展名小写或 无后缀>/<周一~周日|未知时间>，NFKC 开启时全角点/全角字母先归一，北京时间）
 * - [FLAT] 不分目录，全部直接放在群目录下
 * - [TEMPLATE] 自定义目录模板（v1.3.4；见 Formats.relativeDirTemplate，支持 {群名} {分类} {扩展名} {上传者} {年月} {日期} {大小档} 等占位符）
 */
enum class DirLayout(val key: String, val label: String) {
    CATEGORY("category", "按类型"),
    UPLOADER("uploader", "按上传者"),
    MONTH("month", "按年月"),
    YEAR("year", "按年份"),
    YEAR_TYPE("year_type", "按年份+类型"),
    WEEK("week", "按上传周"),
    WEEKDAY("weekday", "按上传星期"),
    EXT("ext", "按扩展名"),
    SIZE("size", "按大小"),
    TYPE_UPLOADER("type_uploader", "按类型+上传者"),
    MONTH_TYPE("month_type", "按年月+类型"),
    UPLOADER_MONTH("uploader_month", "按上传者+年月"),
    EXT_MONTH("ext_month", "按扩展名+年月"),
    TYPE_EXT("type_ext", "按类型+扩展名"),
    UPLOADER_TYPE("uploader_type", "按上传者+类型"),
    UPLOADER_YEAR("uploader_year", "按上传者+年份"),
    UPLOADER_EXT("uploader_ext", "按上传者+扩展名"),
    FLAT("flat", "不分目录"),
    TEMPLATE("template", "自定义目录"),
    MONTH_EXT("month_ext", "按年月+扩展名"),
    // ---- v1.7.18 新增 ----
    SIZE_EXT("size_ext", "按大小档+扩展名"),
    // ---- v1.7.19 新增 ----
    YEAR_EXT("year_ext", "按年份+扩展名"),
    // ---- v1.7.21 新增 ----
    YEAR_MONTH_EXT("year_month_ext", "按年份+月份+扩展名"),
    // ---- v1.7.23 新增 ----
    TYPE_MONTH("type_month", "按类型+年月"),
    // ---- v1.7.24 新增 ----
    TYPE_SIZE("type_size", "按类型+大小档"),
    // ---- v1.7.25 新增 ----
    SIZE_TYPE("size_type", "按大小档+类型"),
    // ---- v1.7.27 新增 ----
    MONTH_SIZE("month_size", "按年月+大小档"),
    // ---- v1.7.29 新增 ----
    WEEKDAY_TYPE("weekday_type", "按上传星期+类型"),
    // ---- v1.7.31 新增 ----
    UPLOADER_WEEKDAY("uploader_weekday", "按上传者+星期"),
    // ---- v1.7.33 新增 ----
    SIZE_WEEKDAY("size_weekday", "按大小档+星期"),
    // ---- v1.7.35 新增 ----
    EXT_SIZE("ext_size", "按扩展名+大小档"),
    // ---- v1.7.37 新增 ----
    TYPE_WEEKDAY("type_weekday", "按类型+星期"),
    // ---- v1.7.39 新增 ----
    EXT_WEEKDAY("ext_weekday", "按扩展名+星期");

    companion object {
        val KEYS: List<String> = values().map { it.key }

        fun fromKey(key: String?): DirLayout = values().firstOrNull { it.key == key?.trim() } ?: CATEGORY

        fun labelOf(key: String?): String = fromKey(key).label
    }
}
