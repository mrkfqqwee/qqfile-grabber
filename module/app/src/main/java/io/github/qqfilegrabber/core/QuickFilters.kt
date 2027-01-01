package io.github.qqfilegrabber.core

import java.time.LocalDate

/**
 * 筛选快捷档位（v1.3.2）：把常用的大小区间 / 最近天数存成固定档位，界面点一下直接填进输入框。
 * 纯数据逻辑，方便单测；空串表示「不限」。
 */
object QuickFilters {
    data class SizePreset(val key: String, val label: String, val minMb: String, val maxMb: String)
    data class DayPreset(val key: String, val label: String, val days: String)
    /** 上传日期快捷档位（v1.4.0）：点一下自动填「开始日期 / 结束日期」两个框。 */
    data class DatePreset(val key: String, val label: String)
    data class DateRange(val afterDate: String, val beforeDate: String)

    /**
     * 大小快捷档位：对应「最小 MB / 最大 MB」两个输入框。
     * 注意：输入框的上下限都含边界（ScanConfig 判断 `size < min` / `size > max` 才排除），
     * 所以 v1.3.3 起标签按「含边界」写（1MB及以下 / 100MB及以上），不会再把刚好 1MB 的文件说成「小于1MB」。
     * 相邻档位在边界值（1MB、10MB、100MB）上会同时满足，按输入框本身的含边界规则为准。
     */
    val SIZE_PRESETS: List<SizePreset> = listOf(
        SizePreset("all", "不限", "", ""),
        SizePreset("small", "1MB及以下", "", "1"),
        SizePreset("medium", "1~10MB", "1", "10"),
        SizePreset("large", "10~100MB", "10", "100"),
        SizePreset("huge", "100MB及以上", "100", ""),
    )

    /** 最近 N 天快捷档位：对应「最近 N 天」输入框。 */
    val DAY_PRESETS: List<DayPreset> = listOf(
        DayPreset("all", "不限", ""),
        DayPreset("7", "最近7天", "7"),
        DayPreset("30", "最近30天", "30"),
        DayPreset("90", "最近90天", "90"),
        DayPreset("365", "最近365天", "365"),
    )

    /** 上传日期快捷档位（v1.4.0）：对应「开始日期 / 结束日期」输入框（含起止当天）。 */
    val DATE_PRESETS: List<DatePreset> = listOf(
        DatePreset("all", "日期不限"),
        DatePreset("today", "今天"),
        DatePreset("last7", "近7天"),
        DatePreset("last30", "近30天"),
        DatePreset("thisMonth", "本月"),
        DatePreset("lastMonth", "上月"),
    )

    fun sizePreset(key: String): SizePreset? = SIZE_PRESETS.firstOrNull { it.key == key }

    fun dayPreset(key: String): DayPreset? = DAY_PRESETS.firstOrNull { it.key == key }

    fun datePreset(key: String): DatePreset? = DATE_PRESETS.firstOrNull { it.key == key }

    /**
     * 计算日期快捷档位对应的起止日期（YYYY-MM-DD，含两端）。
     * 未知 key 返回 null；"all" 返回两个空串；"last7" / "last30" 含今天在内（近7天 = 今天往前数 7 天）。
     */
    fun dateRange(key: String, today: LocalDate): DateRange? = when (key) {
        "all" -> DateRange("", "")
        "today" -> DateRange(today.toString(), today.toString())
        "last7" -> DateRange(today.minusDays(6).toString(), today.toString())
        "last30" -> DateRange(today.minusDays(29).toString(), today.toString())
        "thisMonth" -> DateRange(today.withDayOfMonth(1).toString(), today.toString())
        "lastMonth" -> {
            val lastPrev = today.withDayOfMonth(1).minusDays(1)
            DateRange(lastPrev.withDayOfMonth(1).toString(), lastPrev.toString())
        }
        else -> null
    }
}
