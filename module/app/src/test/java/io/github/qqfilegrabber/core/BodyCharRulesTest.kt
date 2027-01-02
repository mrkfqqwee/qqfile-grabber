package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyCharRulesTest {

    @Test
    fun v1711_startOnlyFiltersAreMutuallyExclusive() {
        // 都不选 = 不限
        assertEquals(BodyCharRules.StartKind.NONE, BodyCharRules.startKind(digit = false, letter = false))
        // 只选一个：各自保留
        assertEquals(BodyCharRules.StartKind.DIGIT, BodyCharRules.startKind(digit = true, letter = false))
        assertEquals(BodyCharRules.StartKind.LETTER, BodyCharRules.startKind(digit = false, letter = true))
        // 老草稿/旧预设同时带了数字开头 + 字母开头：数字优先，只保留数字（否则一个字符不可能同时是数字和字母，必然 0 命中）
        assertEquals(BodyCharRules.StartKind.DIGIT, BodyCharRules.startKind(digit = true, letter = true))
    }

    @Test
    fun v1711_endOnlyFiltersAreThreeWayExclusive() {
        // 都不选 = 不限
        assertEquals(BodyCharRules.EndKind.NONE, BodyCharRules.endKind(digit = false, letter = false, cjk = false))
        // 单选各自保留
        assertEquals(BodyCharRules.EndKind.DIGIT, BodyCharRules.endKind(digit = true, letter = false, cjk = false))
        assertEquals(BodyCharRules.EndKind.LETTER, BodyCharRules.endKind(digit = false, letter = true, cjk = false))
        assertEquals(BodyCharRules.EndKind.CJK, BodyCharRules.endKind(digit = false, letter = false, cjk = true))
        // 任意两个 / 三个同时出现：按 数字 > 英文字母 > 中文 只保留优先级最高的一个
        assertEquals(BodyCharRules.EndKind.DIGIT, BodyCharRules.endKind(digit = true, letter = true, cjk = false))
        assertEquals(BodyCharRules.EndKind.DIGIT, BodyCharRules.endKind(digit = true, letter = false, cjk = true))
        assertEquals(BodyCharRules.EndKind.DIGIT, BodyCharRules.endKind(digit = true, letter = true, cjk = true))
        assertEquals(BodyCharRules.EndKind.LETTER, BodyCharRules.endKind(digit = false, letter = true, cjk = true))
    }

    // ---------- v1.7.14：主体开头补「中文」三选一 ----------

    @Test
    fun v1714_startKind_nowThreeWayExclusive() {
        // 默认第 3 参 = false，兼容旧调用
        assertEquals(BodyCharRules.StartKind.NONE, BodyCharRules.startKind(digit = false, letter = false))
        assertEquals(BodyCharRules.StartKind.CJK, BodyCharRules.startKind(digit = false, letter = false, cjk = true))
        assertTrue(BodyCharRules.StartKind.CJK.label == "中文")
        // 任意两个 / 三个同时出现：按 数字 > 英文字母 > 中文 只保留优先级最高的一个
        assertEquals(BodyCharRules.StartKind.DIGIT, BodyCharRules.startKind(digit = true, letter = false, cjk = true))
        assertEquals(BodyCharRules.StartKind.DIGIT, BodyCharRules.startKind(digit = true, letter = true, cjk = false))
        assertEquals(BodyCharRules.StartKind.DIGIT, BodyCharRules.startKind(digit = true, letter = true, cjk = true))
        assertEquals(BodyCharRules.StartKind.LETTER, BodyCharRules.startKind(digit = false, letter = true, cjk = true))
    }

}
