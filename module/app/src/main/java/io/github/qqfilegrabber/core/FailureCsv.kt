package io.github.qqfilegrabber.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 把下载失败明细（下载状态里的 errors 字符串）拼成 CSV 文本（v1.3.0）。
 * 下载队列的原始格式固定是「文件名: 错误原因」（英文冒号+空格，见 DownloadQueue.markFailed），
 * 也兼容旧的手写「文件名：错误原因」（中文冒号）。纯字符串逻辑，方便单测；
 * 真正写盘在 QQ 进程侧（GrabController.exportFailures）。
 * 带 UTF-8 BOM，Excel / WPS 打开不乱码；字段里有逗号/引号/换行时按 CSV 规则转义。
 */
object FailureCsv {
    val HEADER: List<String> = listOf("序号", "文件名", "错误原因")

    fun escape(v: String): String {
        val needQuote = v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needQuote) "\"" + v.replace("\"", "\"\"") + "\"" else v
    }

    /**
     * 把一条失败明细拆成「文件名 / 错误原因」（v1.3.1 修复）：
     * 先找下载队列实际使用的英文冒号分隔符「: 」，没有再找中文冒号「：」兜底；
     * 都没有则整条当文件名、原因留空。
     * 不能先找「：」：中文文件名里带全角冒号很常见（如「通知：周末活动.pdf: HTTP 404」），
     * 先按全角冒号切会把文件名和原因拆错位。
     */
    fun splitError(raw: String): Pair<String, String> {
        val s = raw.trim()
        val en = s.indexOf(": ")
        if (en > 0) return s.substring(0, en).trim() to s.substring(en + 2).trim()
        val cn = s.indexOf('：')
        if (cn > 0) return s.substring(0, cn).trim() to s.substring(cn + 1).trim()
        return s to ""
    }

    fun build(errors: List<String>, nowMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val rows = errors.map { it.trim() }.filter { it.isNotEmpty() }
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append("QQ群文件抓取器 下载失败清单\n")
        sb.append("导出时间,").append(escape(fmt.format(Date(nowMs)))).append('\n')
        sb.append("失败条数,").append(rows.size).append('\n')
        sb.append('\n')
        sb.append(HEADER.joinToString(",") { escape(it) }).append('\n')
        for ((i, raw) in rows.withIndex()) {
            val (name, reason) = splitError(raw)
            val cells = listOf((i + 1).toString(), name, reason)
            sb.append(cells.joinToString(",") { escape(it) }).append('\n')
        }
        return sb.toString()
    }
}
