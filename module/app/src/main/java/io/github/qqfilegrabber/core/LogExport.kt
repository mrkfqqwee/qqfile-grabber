package io.github.qqfilegrabber.core

/**
 * 运行日志导出（v1.1.0）：把内存里的日志行拼成一份可直接保存的纯文本。
 * 纯逻辑，方便 JVM 单测。
 */
object LogExport {
    /**
     * 拼导出文本：标题 + 导出时间 + 行数 + 空行分隔的日志正文。
     * 空日志也输出合法文本（写明「（暂无日志）」）。
     */
    fun build(lines: List<String>, nowMs: Long): String {
        val stamp = Formats.time(nowMs / 1000L)
        val sb = StringBuilder()
        sb.append("QQ群文件抓取器 运行日志\n")
        sb.append("导出时间：").append(stamp).append('\n')
        sb.append("日志条数：").append(lines.size).append('\n')
        sb.append("----------------------------------------\n")
        if (lines.isEmpty()) {
            sb.append("（暂无日志）\n")
        } else {
            for (l in lines) sb.append(l).append('\n')
        }
        return sb.toString()
    }
}
