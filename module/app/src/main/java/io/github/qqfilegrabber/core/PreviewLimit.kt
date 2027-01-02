package io.github.qqfilegrabber.core

/**
 * 命中预览最多显示条数（v1.6.0）：
 * 只影响界面「命中文件预览」一次拉取/展示多少条，不影响扫描结果、统计和下载计划。
 * 可选 100 / 200 / 500 / 1000，默认 200；非法值统一回退默认。
 */
object PreviewLimit {
    const val DEFAULT = 200
    val OPTIONS: List<Int> = listOf(100, 200, 500, 1000)
    const val MAX: Int = 1000

    fun sanitize(raw: Int): Int = if (raw in OPTIONS) raw else DEFAULT

    /** 从 SharedPreferences / 字符串解析；空或非法回退 [DEFAULT]。 */
    fun parse(raw: String?): Int = sanitize(raw?.trim()?.toIntOrNull() ?: DEFAULT)

    fun labelOf(limit: Int): String = "${sanitize(limit)} 条"
}
