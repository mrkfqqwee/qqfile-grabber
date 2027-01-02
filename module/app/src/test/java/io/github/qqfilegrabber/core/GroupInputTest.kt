package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupInputTest {

    @Test
    fun singleCode_isParsed() {
        assertEquals(listOf(1057540028L), GroupInput.parseCodes("1057540028"))
        assertEquals(listOf(12345L), GroupInput.parseCodes("  12345  "))
    }

    @Test
    fun multipleCodes_splitBySpaceCommaChineseCommaSemicolonNewline() {
        val raw = "1057540028, 1077074552 618179023、1131239659；123456\n654321"
        assertEquals(
            listOf(1057540028L, 1077074552L, 618179023L, 1131239659L, 123456L, 654321L),
            GroupInput.parseCodes(raw),
        )
    }

    @Test
    fun duplicates_areRemoved_preservingOrder() {
        assertEquals(listOf(123456L, 654321L), GroupInput.parseCodes("123456 654321 123456"))
    }

    @Test
    fun invalidOrShortNumbers_areIgnored() {
        assertEquals(emptyList<Long>(), GroupInput.parseCodes(null))
        assertEquals(emptyList<Long>(), GroupInput.parseCodes("   "))
        assertEquals(emptyList<Long>(), GroupInput.parseCodes("群号 abc 1234 0"))
        // 太长的数字（>12 位）不算群号
        assertEquals(emptyList<Long>(), GroupInput.parseCodes("1234567890123"))
    }

    @Test
    fun embeddedCodes_inTextAreFound() {
        assertEquals(listOf(1057540028L, 1077074552L), GroupInput.parseCodes("一群：1057540028\n二群 1077074552"))
    }

    @Test
    fun batch_isCappedAtMax() {
        val raw = (1..(GroupInput.MAX_BATCH + 50)).joinToString(" ") { (100000 + it).toString() }
        val out = GroupInput.parseCodes(raw)
        assertEquals(GroupInput.MAX_BATCH, out.size)
        assertTrue(out.first() == 100001L)
        assertEquals(200, GroupInput.MAX_BATCH)
    }

@Test
    fun v175_formatCodes_roundTripsAndFiltersInvalid() {
        // 去重保序、只保留 5~12 位合法群号，默认逗号分隔；粘回 parseCodes 能还原
        val codes = listOf(1057540028L, 12345L, 1057540028L, 0L, 1234L, 1234567890123L, 654321L)
        val text = GroupInput.formatCodes(codes)
        assertEquals("1057540028,12345,654321", text)
        assertEquals(listOf(1057540028L, 12345L, 654321L), GroupInput.parseCodes(text))
        // 空集合返回空串；自定义分隔符也生效
        assertEquals("", GroupInput.formatCodes(emptyList()))
        assertEquals("1057540028 654321", GroupInput.formatCodes(listOf(1057540028L, 654321L), " "))
        // 最多保留 MAX_BATCH 个
        val many = (1..(GroupInput.MAX_BATCH + 10)).map { 100000L + it }
        assertEquals(GroupInput.MAX_BATCH, GroupInput.formatCodes(many).split(',').size)
    }

    @Test
    fun v176_leadingZeroOrOutOfRangeCodes_rejectedConsistently() {
        // v1.7.6 修复：5 位但前导零导致数值 <10000（如 00001）之前会被当成 1 号群
        assertEquals(emptyList<Long>(), GroupInput.parseCodes("00001 00000 01234"))
        assertEquals(listOf(12345L), GroupInput.parseCodes("12345"))
        assertTrue(GroupInput.isValidCode(10000L))
        assertTrue(GroupInput.isValidCode(999999999999L))
        assertFalse(GroupInput.isValidCode(9999L))
        assertFalse(GroupInput.isValidCode(1000000000000L))
        // 和 formatCodes 同一口径：脏缓存/手输前导零不会出现「已勾选但复制不出来」
        assertEquals("", GroupInput.formatCodes(listOf(1L, 9999L, 1000000000000L)))
        assertEquals("12345", GroupInput.formatCodes(listOf(12345L)))
    }
}
