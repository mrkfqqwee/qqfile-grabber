package io.github.qqfilegrabber.core

/**
 * 纯文件名列表（v1.4.4）：把当前命中导出成 TXT，每行一个文件名（按当前命中顺序，不去重、不额外加表头/编号）。
 * 适合把一整批文件名发给别人或粘到搜索框/记事本里。
 */
object NameList {
    /**
     * 生成纯文本：每行一个文件名（去首尾空白，空名用「未命名」）；空列表返回空串。
     * 结尾带一个换行；不包含群名/路径/大小等额外字段。
     */
    fun build(matches: List<MatchEntry>): String {
        if (matches.isEmpty()) return ""
        return matches.joinToString("\n") {
            // v1.4.5：文件名里混进 \r / \n 时折成空格，否则一条文件名会被拆成多行，TXT 就没法一行一个了
            it.name.replace(Regex("[\\r\\n]+"), " ").trim().ifEmpty { "未命名" }
        } + "\n"
    }
}
