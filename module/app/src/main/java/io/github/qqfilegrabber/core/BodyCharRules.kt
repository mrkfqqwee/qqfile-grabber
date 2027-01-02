package io.github.qqfilegrabber.core

/**
 * v1.7.11：文件名主体首尾字符「只抓」条件的互斥规则。
 *
 * 同一个位置只能有一种字符类别：
 * - 主体开头：数字 / 英文字母 / 中文 三选一（`nameStartsWithDigit`、`nameStartsWithLetter`、`nameStartsWithCjk`，v1.7.14 起补中文）；
 * - 主体结尾：数字 / 英文字母 / 中文 三选一（`nameEndsWithDigit`、`nameEndsWithLetter`、`nameEndsWithCjk`）。
 *
 * 两类条件同时开时不可能有文件名命中（一个字符不可能既是数字又是字母/汉字），
 * 老草稿 / 旧预设 / 筛选口令里若同时带了多个，按「数字 > 英文字母 > 中文」的固定顺序只保留一个。
 * 纯逻辑、不依赖 Android，方便 JVM 单测。
 */
object BodyCharRules {
    enum class StartKind(val label: String) {
        NONE("不限"),
        DIGIT("数字"),
        LETTER("英文字母"),
        CJK("中文"),
    }

    enum class EndKind(val label: String) {
        NONE("不限"),
        DIGIT("数字"),
        LETTER("英文字母"),
        CJK("中文"),
    }

    /** 主体开头「只抓」条件收口：数字 > 英文字母 > 中文（v1.7.14 补中文开头；默认 cjk=false 兼容旧调用）。 */
    fun startKind(digit: Boolean, letter: Boolean, cjk: Boolean = false): StartKind = when {
        digit -> StartKind.DIGIT
        letter -> StartKind.LETTER
        cjk -> StartKind.CJK
        else -> StartKind.NONE
    }

    /** 主体结尾「只抓」条件收口：数字 > 英文字母 > 中文。 */
    fun endKind(digit: Boolean, letter: Boolean, cjk: Boolean): EndKind = when {
        digit -> EndKind.DIGIT
        letter -> EndKind.LETTER
        cjk -> EndKind.CJK
        else -> EndKind.NONE
    }
}
