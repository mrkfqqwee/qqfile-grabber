package io.github.qqfilegrabber.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 把 App 本机的「最近抓取记录」拼成一段 CSV 文本（v1.2.0）。
 * 真正写盘在 QQ 进程侧（GrabController.exportHistory），这里只做纯字符串逻辑，方便单测。
 * 带 UTF-8 BOM，Excel / WPS 打开不乱码；字段里有逗号/引号/换行时按 CSV 规则用双引号包起来并转义引号。
 */
object JobHistoryCsv {
    val HEADER: List<String> = listOf("时间", "类型", "群数", "命中数", "命中体积(字节)", "完成", "跳过", "失败", "用时(毫秒)", "状态")

    /** CSV 单元格转义：包含逗号 / 双引号 / 回车 / 换行时加双引号，内部双引号写成两个。 */
    fun escape(v: String): String {
        val needQuote = v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needQuote) "\"" + v.replace("\"", "\"\"") + "\"" else v
    }

    fun build(records: List<JobRecord>, nowMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append("QQ群文件抓取器 抓取记录\n")
        sb.append("导出时间,").append(escape(fmt.format(Date(nowMs)))).append('\n')
        sb.append("记录条数,").append(records.size).append('\n')
        sb.append('\n')
        sb.append(HEADER.joinToString(",") { escape(it) }).append('\n')
        for (r in records) {
            val kindLabel = if (r.kind == JobHistory.KIND_SCAN) "只扫描" else "抓取"
            val stateLabel = when (r.state) {
                "cancelled" -> "已取消"
                "error" -> "出错"
                else -> if (r.kind == JobHistory.KIND_SCAN) "扫描完成" else "已完成"
            }
            val cells = listOf(
                fmt.format(Date(r.atSec * 1000L)),
                kindLabel,
                r.groups.toString(),
                r.matched.toString(),
                r.matchedBytes.toString(),
                r.done.toString(),
                r.skipped.toString(),
                r.failed.toString(),
                r.elapsedMs.toString(),
                stateLabel,
            )
            sb.append(cells.joinToString(",") { escape(it) }).append('\n')
        }
        return sb.toString()
    }
}
