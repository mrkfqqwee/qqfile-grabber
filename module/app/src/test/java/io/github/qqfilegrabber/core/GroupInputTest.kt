package io.github.qqfilegrabber.core

import org.junit.Assert.assertEquals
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
}
