package io.github.qqfilegrabber.core

/**
 * 筛选快捷档位（v1.3.2）：把常用的大小区间 / 最近天数存成固定档位，界面点一下直接填进输入框。
 * 纯数据逻辑，方便单测；空串表示「不限」。
 */
object QuickFilters {
    data class SizePreset(val key: String, val label: String, val minMb: String, val maxMb: String)
    data class DayPreset(val key: String, val label: String, val days: String)

    /** 大小快捷档位：对应「最小 MB / 最大 MB」两个输入框（边界含等号，由 ScanConfig 判断）。 */
    val SIZE_PRESETS: List<SizePreset> = listOf(
        SizePreset("all", "不限", "", ""),
        SizePreset("small", "小于1MB", "", "1"),
        SizePreset("medium", "1~10MB", "1", "10"),
        SizePreset("large", "10~100MB", "10", "100"),
        SizePreset("huge", "100MB以上", "100", ""),
    )

    /** 最近 N 天快捷档位：对应「最近 N 天」输入框。 */
    val DAY_PRESETS: List<DayPreset> = listOf(
        DayPreset("all", "不限", ""),
        DayPreset("7", "最近7天", "7"),
        DayPreset("30", "最近30天", "30"),
        DayPreset("90", "最近90天", "90"),
        DayPreset("365", "最近365天", "365"),
    )

    fun sizePreset(key: String): SizePreset? = SIZE_PRESETS.firstOrNull { it.key == key }

    fun dayPreset(key: String): DayPreset? = DAY_PRESETS.firstOrNull { it.key == key }
}
